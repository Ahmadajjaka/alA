package com.example.data.repositories

import com.example.data.local.database.dao.SettingsDao
import com.example.data.local.database.entities.AppSettingsEntity
import com.example.data.local.database.entities.SecuritySettingsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsRepository(
    private val settingsDao: SettingsDao
) {
    val appSettings: Flow<AppSettingsEntity> = settingsDao.observeAppSettings().map {
        it ?: AppSettingsEntity()
    }

    val securitySettings: Flow<SecuritySettingsEntity> = settingsDao.observeSecuritySettings().map {
        it ?: SecuritySettingsEntity()
    }

    suspend fun ensureInitialized() {
        if (settingsDao.getAppSettings() == null) {
            settingsDao.upsertAppSettings(AppSettingsEntity())
        }
        if (settingsDao.getSecuritySettings() == null) {
            settingsDao.upsertSecuritySettings(SecuritySettingsEntity())
        }
    }

    suspend fun setLanguage(languageCode: String) {
        val current = settingsDao.getAppSettings() ?: AppSettingsEntity()
        settingsDao.upsertAppSettings(current.copy(languageCode = languageCode))
    }

    suspend fun setThemeMode(themeMode: String) {
        val current = settingsDao.getAppSettings() ?: AppSettingsEntity()
        settingsDao.upsertAppSettings(current.copy(themeMode = themeMode))
    }

    suspend fun completeOnboarding() {
        val current = settingsDao.getAppSettings() ?: AppSettingsEntity()
        settingsDao.upsertAppSettings(current.copy(onboardingCompleted = true))
    }

    suspend fun setAutoOcr(enabled: Boolean) {
        val current = settingsDao.getAppSettings() ?: AppSettingsEntity()
        settingsDao.upsertAppSettings(current.copy(autoOcrAfterScan = enabled))
    }

    suspend fun setDefaultOcrLanguage(lang: String) {
        val current = settingsDao.getAppSettings() ?: AppSettingsEntity()
        settingsDao.upsertAppSettings(current.copy(defaultOcrLanguage = lang))
    }

    suspend fun updateSecuritySettings(transform: (SecuritySettingsEntity) -> SecuritySettingsEntity) {
        val current = settingsDao.getSecuritySettings() ?: SecuritySettingsEntity()
        settingsDao.upsertSecuritySettings(transform(current))
    }
}
