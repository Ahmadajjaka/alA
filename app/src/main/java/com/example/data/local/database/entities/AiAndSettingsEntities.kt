package com.example.data.local.database.entities

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.PrimaryKey

/**
 * Full-Text Search index storing Arabic-normalized tokens without altering original displayed text.
 */
@Fts4(tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "document_search_fts")
data class DocumentSearchFtsEntity(
    val documentId: String,
    val normalizedTitle: String,
    val normalizedFolder: String,
    val normalizedOcrText: String,
    val normalizedKeywords: String,
    val normalizedNotes: String,
    val documentDate: String,
    val docType: String
)

@Entity(tableName = "ai_models")
data class AiModelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val family: String,
    val developer: String,
    val tier: String, // "LITE", "MEDIUM", "STRONG"
    val format: String, // "LITERTLM"
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val minRamMb: Int,
    val contextLength: Int,
    val supportedLanguages: String,
    val supportedTasks: String,
    val supportedAbis: String,
    val supportsGpu: Boolean,
    val licenseName: String,
    val licenseTerms: String,
    val sha256: String,
    val localPath: String? = null,
    val isInstalled: Boolean = false,
    val isDefault: Boolean = false,
    val isActive: Boolean = false,
    val isUserImported: Boolean = false
)

@Entity(tableName = "model_downloads")
data class ModelDownloadEntity(
    @PrimaryKey val modelId: String,
    val status: String, // "IDLE", "DOWNLOADING", "PAUSED", "VERIFYING", "COMPLETED", "FAILED"
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_conversations")
data class AiConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val attachedDocumentId: String? = null,
    val modelId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_messages")
data class AiMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "USER", "ASSISTANT", "SYSTEM"
    val content: String,
    val modelUsed: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val languageCode: String = "system", // "system", "ar", "en"
    val themeMode: String = "DARK", // "DARK", "LIGHT", "SYSTEM"
    val onboardingCompleted: Boolean = false,
    val defaultOcrLanguage: String = "ara+eng",
    val autoOcrAfterScan: Boolean = true
)

@Entity(tableName = "security_settings")
data class SecuritySettingsEntity(
    @PrimaryKey val id: Int = 1,
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val biometricEnabled: Boolean = false,
    val autoLockSeconds: Int = 60,
    val encryptNewDocuments: Boolean = true
)
