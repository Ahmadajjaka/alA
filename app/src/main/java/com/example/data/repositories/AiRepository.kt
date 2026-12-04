package com.example.data.repositories

import android.content.Context
import com.example.data.local.database.dao.AiDao
import com.example.data.local.database.entities.AiConversationEntity
import com.example.data.local.database.entities.AiMessageEntity
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.local.database.entities.ModelDownloadEntity
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RegistryManifestDto(
    val schemaVersion: Int = 1,
    val models: List<RegistryModelDto> = emptyList()
)

@Serializable
data class RegistryModelDto(
    val id: String,
    val name: String,
    val family: String,
    val developer: String,
    val tier: String,
    val format: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val minRamMb: Int,
    val contextLength: Int,
    val supportedLanguages: List<String> = emptyList(),
    val supportedTasks: List<String> = emptyList(),
    val supportedAbis: List<String> = emptyList(),
    val supportsGpu: Boolean = true,
    val licenseName: String = "",
    val licenseTerms: String = "",
    val sha256: String = ""
)

class AiRepository(
    private val context: Context,
    private val aiDao: AiDao
) {
    private val json = Json { ignoreUnknownKeys = true }

    val models: Flow<List<AiModelEntity>> = aiDao.observeModels()
    val downloads: Flow<List<ModelDownloadEntity>> = aiDao.observeAllDownloads()
    val conversations: Flow<List<AiConversationEntity>> = aiDao.observeConversations()

    fun observeModel(modelId: String): Flow<AiModelEntity?> = aiDao.observeModelById(modelId)
    fun observeDownload(modelId: String): Flow<ModelDownloadEntity?> = aiDao.observeDownload(modelId)
    fun observeMessages(conversationId: String): Flow<List<AiMessageEntity>> =
        aiDao.observeMessages(conversationId)

    suspend fun syncRegistryFromAssets() = withContext(Dispatchers.IO) {
        val raw = context.assets.open("ai_models_registry.json").bufferedReader().use { it.readText() }
        importRegistryJson(raw)
    }

    suspend fun importRegistryJson(rawJson: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val manifest = json.decodeFromString<RegistryManifestDto>(rawJson)
            val entities = manifest.models.map { dto ->
                val existing = aiDao.getModelById(dto.id)
                AiModelEntity(
                    id = dto.id,
                    name = dto.name,
                    family = dto.family,
                    developer = dto.developer,
                    tier = dto.tier.uppercase(),
                    format = dto.format.uppercase(),
                    fileName = dto.fileName,
                    downloadUrl = dto.downloadUrl,
                    sizeBytes = dto.sizeBytes,
                    minRamMb = dto.minRamMb,
                    contextLength = dto.contextLength,
                    supportedLanguages = dto.supportedLanguages.joinToString(", "),
                    supportedTasks = dto.supportedTasks.joinToString(", "),
                    supportedAbis = dto.supportedAbis.joinToString(", "),
                    supportsGpu = dto.supportsGpu,
                    licenseName = dto.licenseName,
                    licenseTerms = dto.licenseTerms,
                    sha256 = dto.sha256,
                    localPath = existing?.localPath,
                    isInstalled = existing?.isInstalled ?: false,
                    isDefault = existing?.isDefault ?: false,
                    isActive = existing?.isActive ?: false,
                    isUserImported = existing?.isUserImported ?: false
                )
            }
            entities.forEach { aiDao.upsertModel(it) }
            entities.size
        }
    }

    suspend fun registerUserImportedModel(
        name: String,
        tier: String,
        fileName: String,
        localPath: String,
        sizeBytes: Long,
        sha256: String
    ): AiModelEntity {
        val entity = AiModelEntity(
            id = "local_${UUID.randomUUID()}",
            name = name,
            family = "Local Custom",
            developer = "User Imported",
            tier = tier.uppercase(),
            format = "LITERTLM",
            fileName = fileName,
            downloadUrl = "",
            sizeBytes = sizeBytes,
            minRamMb = when (tier.uppercase()) {
                "STRONG" -> 6144
                "MEDIUM" -> 4096
                else -> 3072
            },
            contextLength = 4096,
            supportedLanguages = "Arabic, English",
            supportedTasks = "Local Offline Inference",
            supportedAbis = "arm64-v8a, x86_64",
            supportsGpu = true,
            licenseName = "User Supplied",
            licenseTerms = "Locally imported .litertlm model file.",
            sha256 = sha256,
            localPath = localPath,
            isInstalled = true,
            isDefault = false,
            isActive = false,
            isUserImported = true
        )
        aiDao.upsertModel(entity)
        return entity
    }

    suspend fun getAllModels(): List<AiModelEntity> = aiDao.getAllModels()
    suspend fun getModel(modelId: String): AiModelEntity? = aiDao.getModelById(modelId)

    suspend fun markInstalled(modelId: String, localPath: String, sizeBytes: Long) {
        val model = aiDao.getModelById(modelId) ?: return
        aiDao.upsertModel(
            model.copy(
                localPath = localPath,
                sizeBytes = sizeBytes,
                isInstalled = true
            )
        )
    }

    suspend fun markUninstalled(modelId: String) {
        val model = aiDao.getModelById(modelId) ?: return
        if (model.isUserImported) {
            aiDao.deleteImportedModelEntry(modelId)
        } else {
            aiDao.upsertModel(
                model.copy(
                    localPath = null,
                    isInstalled = false,
                    isActive = false
                )
            )
        }
        aiDao.upsertDownload(ModelDownloadEntity(modelId, "IDLE", 0L, model.sizeBytes))
    }

    suspend fun setActiveModel(modelId: String?) {
        aiDao.clearAllActiveModels()
        if (modelId != null) {
            aiDao.markModelActive(modelId)
        }
    }

    suspend fun setDefaultForTier(modelId: String) {
        val model = aiDao.getModelById(modelId) ?: return
        aiDao.clearDefaultForTier(model.tier)
        aiDao.markModelDefault(modelId)
    }

    suspend fun updateDownloadState(download: ModelDownloadEntity) {
        aiDao.upsertDownload(download)
    }

    suspend fun getDownload(modelId: String): ModelDownloadEntity? = aiDao.getDownload(modelId)

    suspend fun createConversation(title: String, attachedDocId: String?, modelId: String?): AiConversationEntity {
        val conv = AiConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            attachedDocumentId = attachedDocId,
            modelId = modelId
        )
        aiDao.upsertConversation(conv)
        return conv
    }

    suspend fun updateConversation(conv: AiConversationEntity) = aiDao.upsertConversation(conv)

    suspend fun deleteConversation(conversationId: String) {
        aiDao.deleteMessagesForConversation(conversationId)
        aiDao.deleteConversation(conversationId)
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        content: String,
        modelUsed: String? = null
    ): AiMessageEntity {
        val msg = AiMessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            role = role,
            content = content,
            modelUsed = modelUsed
        )
        aiDao.insertMessage(msg)
        return msg
    }
}
