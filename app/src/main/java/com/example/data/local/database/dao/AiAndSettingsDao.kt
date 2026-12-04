package com.example.data.local.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.database.entities.AiConversationEntity
import com.example.data.local.database.entities.AiMessageEntity
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.local.database.entities.AppSettingsEntity
import com.example.data.local.database.entities.ModelDownloadEntity
import com.example.data.local.database.entities.SecuritySettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AiDao {
    @Query("SELECT * FROM ai_models ORDER BY CASE tier WHEN 'LITE' THEN 1 WHEN 'MEDIUM' THEN 2 ELSE 3 END, sizeBytes ASC")
    fun observeModels(): Flow<List<AiModelEntity>>

    @Query("SELECT * FROM ai_models")
    suspend fun getAllModels(): List<AiModelEntity>

    @Query("SELECT * FROM ai_models WHERE id = :modelId")
    fun observeModelById(modelId: String): Flow<AiModelEntity?>

    @Query("SELECT * FROM ai_models WHERE id = :modelId")
    suspend fun getModelById(modelId: String): AiModelEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertModelsIgnore(models: List<AiModelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModel(model: AiModelEntity)

    @Query("UPDATE ai_models SET isActive = 0")
    suspend fun clearAllActiveModels()

    @Query("UPDATE ai_models SET isActive = 1 WHERE id = :modelId")
    suspend fun markModelActive(modelId: String)

    @Query("UPDATE ai_models SET isDefault = 0 WHERE tier = :tier")
    suspend fun clearDefaultForTier(tier: String)

    @Query("UPDATE ai_models SET isDefault = 1 WHERE id = :modelId")
    suspend fun markModelDefault(modelId: String)

    @Query("DELETE FROM ai_models WHERE id = :modelId AND isUserImported = 1")
    suspend fun deleteImportedModelEntry(modelId: String)

    // Downloads
    @Query("SELECT * FROM model_downloads")
    fun observeAllDownloads(): Flow<List<ModelDownloadEntity>>

    @Query("SELECT * FROM model_downloads WHERE modelId = :modelId")
    fun observeDownload(modelId: String): Flow<ModelDownloadEntity?>

    @Query("SELECT * FROM model_downloads WHERE modelId = :modelId")
    suspend fun getDownload(modelId: String): ModelDownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: ModelDownloadEntity)

    // Conversations & Messages
    @Query("SELECT * FROM ai_conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<AiConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: AiConversationEntity)

    @Query("DELETE FROM ai_conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)

    @Query("DELETE FROM ai_messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    @Query("SELECT * FROM ai_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: String): Flow<List<AiMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AiMessageEntity)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeAppSettings(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getAppSettings(): AppSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppSettings(settings: AppSettingsEntity)

    @Query("SELECT * FROM security_settings WHERE id = 1")
    fun observeSecuritySettings(): Flow<SecuritySettingsEntity?>

    @Query("SELECT * FROM security_settings WHERE id = 1")
    suspend fun getSecuritySettings(): SecuritySettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSecuritySettings(settings: SecuritySettingsEntity)
}
