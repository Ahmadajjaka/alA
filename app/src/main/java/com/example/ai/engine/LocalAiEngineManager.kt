package com.example.ai.engine

import android.content.Context
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.repositories.AiRepository
import com.example.ai.models.CompatibilityStatus
import com.example.ai.models.DeviceCapabilityInspector
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface EngineLoadState {
    data object Idle : EngineLoadState
    data class Loading(val modelName: String) : EngineLoadState
    data class Ready(val model: AiModelEntity, val backendLabel: String) : EngineLoadState
    data class Error(val message: String) : EngineLoadState
}

/**
 * Manages the active LiteRT-LM Engine lifecycle with strict single-model-in-RAM discipline,
 * pre-load memory checks, CPU fallback when GPU fails, and OutOfMemoryError protection.
 */
class LocalAiEngineManager(
    private val context: Context,
    private val aiRepository: AiRepository,
    private val capabilityInspector: DeviceCapabilityInspector
) {
    private val mutex = Mutex()
    private var activeEngine: Engine? = null
    private var activeConversation: Conversation? = null
    private var activeModel: AiModelEntity? = null

    private val _loadState = MutableStateFlow<EngineLoadState>(EngineLoadState.Idle)
    val loadState: StateFlow<EngineLoadState> = _loadState.asStateFlow()

    @Volatile
    private var cancelRequested = false

    suspend fun loadModel(model: AiModelEntity): Result<AiModelEntity> = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (activeModel?.id == model.id && activeEngine != null) {
                    return@runCatching model
                }

                val path = model.localPath ?: error("Model is not installed locally")
                val file = File(path)
                require(file.exists()) { "Model file missing on disk" }

                val report = capabilityInspector.evaluateModel(model)
                if (report.status == CompatibilityStatus.INCOMPATIBLE_RAM ||
                    report.status == CompatibilityStatus.INCOMPATIBLE_ABI ||
                    report.status == CompatibilityStatus.UNSUPPORTED_FORMAT
                ) {
                    _loadState.value = EngineLoadState.Error(report.reason)
                    error(report.reason)
                }

                // Close any previously loaded engine first to keep only 1 active model in RAM
                closeInternal()
                _loadState.value = EngineLoadState.Loading(model.name)

                val (engine, backendUsed) = try {
                    initializeWithFallback(file, model.supportsGpu)
                } catch (oom: OutOfMemoryError) {
                    closeInternal()
                    System.gc()
                    val msg = "Out of memory while loading ${model.name}. Try a Lite tier model."
                    _loadState.value = EngineLoadState.Error(msg)
                    error(msg)
                }

                activeEngine = engine
                activeModel = model
                aiRepository.setActiveModel(model.id)
                _loadState.value = EngineLoadState.Ready(model, backendUsed)
                model
            }.onFailure { err ->
                _loadState.value = EngineLoadState.Error(err.localizedMessage ?: "Failed to load model")
            }
        }
    }

    private fun initializeWithFallback(modelFile: File, tryGpu: Boolean): Pair<Engine, String> {
        if (tryGpu) {
            runCatching {
                val gpuConfig = EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.GPU()
                )
                val gpuEngine = Engine(gpuConfig)
                gpuEngine.initialize()
                return gpuEngine to "GPU"
            }
        }
        val cpuConfig = EngineConfig(
            modelPath = modelFile.absolutePath,
            backend = Backend.CPU()
        )
        val cpuEngine = Engine(cpuConfig)
        cpuEngine.initialize()
        return cpuEngine to "CPU"
    }

    fun streamPrompt(
        model: AiModelEntity,
        systemPrompt: String,
        userPrompt: String
    ): Flow<String> = flow {
        cancelRequested = false
        if (activeModel?.id != model.id || activeEngine == null) {
            loadModel(model).getOrThrow()
        }
        val engine = activeEngine ?: error("Engine unavailable")
        val convConfig = ConversationConfig(
            systemInstruction = Contents.of(systemPrompt),
            samplerConfig = SamplerConfig(topK = 24, topP = 0.92, temperature = 0.4)
        )

        runCatching { activeConversation?.close() }
        val conversation = engine.createConversation(convConfig)
        activeConversation = conversation

        try {
            conversation.sendMessageAsync(userPrompt).collect { chunk ->
                if (cancelRequested) {
                    throw kotlinx.coroutines.CancellationException("Stopped by user")
                }
                emit(chunk.toString())
            }
        } finally {
            runCatching { conversation.close() }
            if (activeConversation === conversation) {
                activeConversation = null
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun runSingleShot(
        model: AiModelEntity,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sb = StringBuilder()
            streamPrompt(model, systemPrompt, userPrompt).collect { token ->
                sb.append(token)
            }
            sb.toString().trim()
        }
    }

    suspend fun testModel(model: AiModelEntity): Result<String> {
        return runSingleShot(
            model = model,
            systemPrompt = "Respond concisely in one short sentence.",
            userPrompt = "Reply with: MAMO Local AI ready."
        )
    }

    fun stopGeneration() {
        cancelRequested = true
        runCatching { activeConversation?.close() }
        activeConversation = null
    }

    suspend fun unloadActiveModel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
            aiRepository.setActiveModel(null)
            _loadState.value = EngineLoadState.Idle
        }
    }

    private fun closeInternal() {
        runCatching { activeConversation?.close() }
        activeConversation = null
        runCatching { activeEngine?.close() }
        activeEngine = null
        activeModel = null
    }
}
