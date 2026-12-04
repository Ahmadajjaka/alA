package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.document.AiDocumentToolsService
import com.example.ai.document.AssistantProgress
import com.example.ai.document.DocumentAssistantTool
import com.example.ai.engine.EngineLoadState
import com.example.ai.engine.LocalAiEngineManager
import com.example.ai.models.DeviceCapabilities
import com.example.ai.models.DeviceCapabilityInspector
import com.example.ai.models.ModelCompatibilityReport
import com.example.ai.models.ModelDownloadManager
import com.example.ai.router.AiTaskComplexity
import com.example.ai.router.AiTaskRouter
import com.example.ai.router.RouterDecision
import com.example.data.local.database.entities.AiConversationEntity
import com.example.data.local.database.entities.AiMessageEntity
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.local.database.entities.ModelDownloadEntity
import com.example.data.repositories.AiRepository
import com.example.data.repositories.DocumentRepository
import com.example.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AiViewModel(
    private val context: Context,
    private val aiRepo: AiRepository,
    private val docRepo: DocumentRepository,
    private val capabilityInspector: DeviceCapabilityInspector,
    private val downloadManager: ModelDownloadManager,
    private val engineManager: LocalAiEngineManager,
    private val taskRouter: AiTaskRouter,
    private val docToolsService: AiDocumentToolsService
) : ViewModel() {

    val models: StateFlow<List<AiModelEntity>> = aiRepo.models
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<ModelDownloadEntity>> = aiRepo.downloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conversations: StateFlow<List<AiConversationEntity>> = aiRepo.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allDocuments: StateFlow<List<DocumentEntity>> = docRepo.allDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val engineLoadState: StateFlow<EngineLoadState> = engineManager.loadState

    private val _deviceCapabilities = MutableStateFlow(capabilityInspector.getCapabilities())
    val deviceCapabilities: StateFlow<DeviceCapabilities> = _deviceCapabilities.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<AiMessageEntity>> = _activeConversationId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else aiRepo.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _attachedDoc = MutableStateFlow<DocumentEntity?>(null)
    val attachedDoc: StateFlow<DocumentEntity?> = _attachedDoc.asStateFlow()

    private val _attachedOcrText = MutableStateFlow("")
    val attachedOcrText: StateFlow<String> = _attachedOcrText.asStateFlow()

    private val _manualModelOverrideId = MutableStateFlow<String?>(null)
    val manualModelOverrideId: StateFlow<String?> = _manualModelOverrideId.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _routerNotice = MutableStateFlow<String?>(null)
    val routerNotice: StateFlow<String?> = _routerNotice.asStateFlow()

    private val _assistantOutput = MutableStateFlow("")
    val assistantOutput: StateFlow<String> = _assistantOutput.asStateFlow()

    private val _chunkProgressText = MutableStateFlow<String?>(null)
    val chunkProgressText: StateFlow<String?> = _chunkProgressText.asStateFlow()

    private val _modelTestResult = MutableStateFlow<String?>(null)
    val modelTestResult: StateFlow<String?> = _modelTestResult.asStateFlow()

    private var generationJob: Job? = null

    fun refreshCapabilities() {
        _deviceCapabilities.value = capabilityInspector.getCapabilities()
    }

    fun evaluateModel(model: AiModelEntity): ModelCompatibilityReport =
        capabilityInspector.evaluateModel(model)

    fun observeModel(modelId: String) = aiRepo.observeModel(modelId)
    fun observeDownload(modelId: String) = aiRepo.observeDownload(modelId)

    fun startOrResumeDownload(model: AiModelEntity) {
        refreshCapabilities()
        downloadManager.startOrResumeDownload(model)
    }

    fun pauseDownload(modelId: String) = downloadManager.pauseDownload(modelId)

    fun deleteModel(model: AiModelEntity) = viewModelScope.launch {
        if (model.isActive) engineManager.unloadActiveModel()
        downloadManager.deleteModelFiles(model)
        refreshCapabilities()
    }

    fun loadModel(model: AiModelEntity) = viewModelScope.launch {
        engineManager.loadModel(model)
        refreshCapabilities()
    }

    fun unloadModel() = viewModelScope.launch {
        engineManager.unloadActiveModel()
        refreshCapabilities()
    }

    fun setDefaultModel(modelId: String) = viewModelScope.launch {
        aiRepo.setDefaultForTier(modelId)
    }

    fun testModel(model: AiModelEntity) = viewModelScope.launch {
        _modelTestResult.value = "Running test prompt..."
        val res = engineManager.testModel(model)
        _modelTestResult.value = res.fold(
            onSuccess = { "OK: $it" },
            onFailure = { "Error: ${it.localizedMessage}" }
        )
    }

    fun clearTestResult() { _modelTestResult.value = null }

    fun importLocalModel(uri: Uri, tier: String) = viewModelScope.launch {
        var displayName = "imported_model.litertlm"
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) displayName = c.getString(idx) ?: displayName
        }
        val res = downloadManager.importLocalModelFromSaf(uri, displayName, tier)
        _routerNotice.value = res.fold(
            onSuccess = { "Imported ${it.name} (${it.tier})" },
            onFailure = { it.localizedMessage ?: "Import failed" }
        )
    }

    fun importRegistryJson(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        if (raw.isNullOrBlank()) {
            _routerNotice.value = "Empty JSON registry file"
            return@launch
        }
        val res = aiRepo.importRegistryJson(raw)
        _routerNotice.value = res.fold(
            onSuccess = { "Updated registry with $it model entries" },
            onFailure = { "Invalid registry JSON: ${it.localizedMessage}" }
        )
    }

    fun selectManualModel(modelId: String?) {
        _manualModelOverrideId.value = modelId
    }

    fun attachDocument(docId: String?) = viewModelScope.launch {
        if (docId == null) {
            _attachedDoc.value = null
            _attachedOcrText.value = ""
            return@launch
        }
        val doc = docRepo.getDocument(docId)
        val ocr = docRepo.getExtractedTextSync(docId)
        _attachedDoc.value = doc
        _attachedOcrText.value = ocr
    }

    fun attachRawOcrText(title: String, text: String) {
        _attachedDoc.value = DocumentEntity(
            id = "ocr_inline",
            title = title,
            docType = "OCR",
            mimeType = "text/plain",
            categoryId = null,
            folderId = null,
            filePath = "",
            fileSizeBytes = text.length.toLong()
        )
        _attachedOcrText.value = text
    }

    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
    }

    fun startNewConversation() {
        _activeConversationId.value = null
        _streamingReply.value = ""
    }

    fun deleteConversation(conversationId: String) = viewModelScope.launch {
        aiRepo.deleteConversation(conversationId)
        if (_activeConversationId.value == conversationId) {
            _activeConversationId.value = null
        }
    }

    fun sendChatMessage(userText: String) {
        val prompt = userText.trim()
        if (prompt.isEmpty() || _isGenerating.value) return

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            _streamingReply.value = ""
            _routerNotice.value = null

            val complexity = if (prompt.length > 500 || _attachedOcrText.value.length > 3500) {
                AiTaskComplexity.COMPLEX_QA
            } else if (_attachedOcrText.value.isNotBlank()) {
                AiTaskComplexity.ANALYZE_DOCUMENT
            } else {
                AiTaskComplexity.SIMPLE_QA
            }

            when (val decision = taskRouter.routeTask(complexity, _manualModelOverrideId.value)) {
                is RouterDecision.NeedsDownload -> {
                    _routerNotice.value = decision.reason
                    _isGenerating.value = false
                    return@launch
                }
                is RouterDecision.Selected -> {
                    val model = decision.model
                    _routerNotice.value = buildString {
                        append(model.name)
                        if (decision.isFallback) append(" (Lighter Fallback)")
                        decision.memoryWarning?.let { append(" • $it") }
                    }

                    val convId = _activeConversationId.value ?: aiRepo.createConversation(
                        title = prompt.take(40),
                        attachedDocId = _attachedDoc.value?.id,
                        modelId = model.id
                    ).id.also { _activeConversationId.value = it }

                    aiRepo.addMessage(convId, "USER", prompt, modelUsed = model.name)

                    val contextDoc = _attachedOcrText.value
                    val fullPrompt = if (contextDoc.isNotBlank()) {
                        val safeSlice = contextDoc.take((model.contextLength * 2).coerceIn(1500, 8000))
                        val truncatedNote = if (contextDoc.length > safeSlice.length) {
                            "\n[Note: Document excerpt of ${safeSlice.length} / ${contextDoc.length} chars shown. Use Document Assistant for full multi-chunk processing.]\n"
                        } else ""
                        "Document (${_attachedDoc.value?.title ?: "Attached"}):$truncatedNote\n\"\"\"\n$safeSlice\n\"\"\"\n\nUser question: $prompt"
                    } else prompt

                    val sysPrompt = "You are MAMO Documents local AI assistant running offline. Reply helpfully in the user's language (Arabic or English)."
                    val acc = StringBuilder()
                    try {
                        engineManager.streamPrompt(model, sysPrompt, fullPrompt).collect { chunk ->
                            acc.append(chunk)
                            _streamingReply.value = acc.toString()
                        }
                        if (acc.isNotEmpty()) {
                            aiRepo.addMessage(convId, "ASSISTANT", acc.toString(), modelUsed = model.name)
                        }
                    } catch (e: Exception) {
                        val partial = acc.toString()
                        if (partial.isNotBlank()) {
                            aiRepo.addMessage(convId, "ASSISTANT", partial, modelUsed = model.name)
                        }
                        if (e !is kotlinx.coroutines.CancellationException) {
                            _routerNotice.value = e.localizedMessage
                        }
                    } finally {
                        _streamingReply.value = ""
                        _isGenerating.value = false
                    }
                }
            }
        }
    }

    fun runAssistantTool(
        tool: DocumentAssistantTool,
        primaryText: String,
        secondaryText: String,
        outputArabic: Boolean
    ) {
        if (primaryText.isBlank() || _isGenerating.value) return
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            _assistantOutput.value = ""
            _chunkProgressText.value = null
            _routerNotice.value = null

            val complexity = when (tool) {
                DocumentAssistantTool.SUMMARIZE,
                DocumentAssistantTool.EXPLAIN,
                DocumentAssistantTool.COMPARE_DOCUMENTS,
                DocumentAssistantTool.TRANSLATE_AR_EN,
                DocumentAssistantTool.CREATE_OFFICIAL_LETTER -> AiTaskComplexity.ANALYZE_DOCUMENT
                DocumentAssistantTool.GENERATE_REPORT -> AiTaskComplexity.DETAILED_REPORT
                else -> AiTaskComplexity.EXTRACT_ENTITIES
            }

            when (val decision = taskRouter.routeTask(complexity, _manualModelOverrideId.value)) {
                is RouterDecision.NeedsDownload -> {
                    _routerNotice.value = decision.reason
                    _isGenerating.value = false
                    return@launch
                }
                is RouterDecision.Selected -> {
                    val model = decision.model
                    _routerNotice.value = model.name
                    val acc = StringBuilder()
                    try {
                        docToolsService.runTool(model, tool, primaryText, secondaryText, outputArabic)
                            .collect { event ->
                                when (event) {
                                    is AssistantProgress.ChunkStatus -> {
                                        if (event.totalChunks > 1) {
                                            _chunkProgressText.value = "${event.currentChunk} / ${event.totalChunks}"
                                        }
                                    }
                                    is AssistantProgress.Token -> {
                                        acc.append(event.text)
                                        _assistantOutput.value = acc.toString()
                                    }
                                }
                            }
                    } catch (e: Exception) {
                        if (e !is kotlinx.coroutines.CancellationException) {
                            _routerNotice.value = e.localizedMessage
                        }
                    } finally {
                        _isGenerating.value = false
                    }
                }
            }
        }
    }

    fun stopGeneration() {
        engineManager.stopGeneration()
        generationJob?.cancel()
        _isGenerating.value = false
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AiViewModel(
                context = context.applicationContext,
                aiRepo = container.aiRepository,
                docRepo = container.documentRepository,
                capabilityInspector = container.capabilityInspector,
                downloadManager = container.modelDownloadManager,
                engineManager = container.localAiEngineManager,
                taskRouter = container.aiTaskRouter,
                docToolsService = container.aiDocumentToolsService
            ) as T
        }
    }
}
