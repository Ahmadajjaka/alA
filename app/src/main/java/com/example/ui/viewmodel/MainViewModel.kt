package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.database.entities.AppSettingsEntity
import com.example.data.local.database.entities.CategoryEntity
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.local.database.entities.FolderEntity
import com.example.data.local.database.entities.SecuritySettingsEntity
import com.example.data.repositories.DocumentRepository
import com.example.data.repositories.SettingsRepository
import com.example.di.AppContainer
import com.example.ocr.engine.OcrEngine
import com.example.ocr.engine.OcrLanguage
import com.example.pdf.reader.PdfReaderEngine
import com.example.security.AppLockManager
import com.example.security.VaultCryptoManager
import com.example.storage.StorageStats
import com.example.storage.VaultStorageManager
import com.example.utils.Formatters
import com.example.utils.NotificationHelper
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DashboardStats(
    val totalDocs: Int = 0,
    val totalPdfs: Int = 0,
    val totalImages: Int = 0,
    val storageStats: StorageStats? = null
)

class MainViewModel(
    private val context: Context,
    private val docRepo: DocumentRepository,
    private val settingsRepo: SettingsRepository,
    private val storageManager: VaultStorageManager,
    private val cryptoManager: VaultCryptoManager,
    val appLockManager: AppLockManager,
    private val ocrEngine: OcrEngine,
    private val pdfReader: PdfReaderEngine,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    val appSettings: StateFlow<AppSettingsEntity> = settingsRepo.appSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettingsEntity())

    val securitySettings: StateFlow<SecuritySettingsEntity> = settingsRepo.securitySettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, SecuritySettingsEntity())

    val isVaultLocked: StateFlow<Boolean> = appLockManager.isLocked

    val categories: StateFlow<List<CategoryEntity>> = docRepo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderEntity>> = docRepo.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentDocuments: StateFlow<List<DocumentEntity>> = docRepo.recentDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _storageStats = MutableStateFlow(storageManager.getStorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    val dashboardStats: StateFlow<DashboardStats> = combine(
        docRepo.documentCount,
        docRepo.pdfCount,
        docRepo.imageDocCount,
        _storageStats
    ) { docs, pdfs, imgs, storage ->
        DashboardStats(docs, pdfs, imgs, storage)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardStats())

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepo.securitySettings.collect { sec ->
                appLockManager.configure(sec.pinEnabled, sec.autoLockSeconds)
            }
        }
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageStats.value = storageManager.getStorageStats()
        }
    }

    fun clearTempCache() {
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.clearTempCache()
            _storageStats.value = storageManager.getStorageStats()
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun completeOnboarding() = viewModelScope.launch {
        settingsRepo.completeOnboarding()
    }

    fun setLanguage(code: String) = viewModelScope.launch {
        settingsRepo.setLanguage(code)
    }

    fun setThemeMode(mode: String) = viewModelScope.launch {
        settingsRepo.setThemeMode(mode)
    }

    fun setAutoOcr(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAutoOcr(enabled)
    }

    fun setDefaultOcrLang(lang: String) = viewModelScope.launch {
        settingsRepo.setDefaultOcrLanguage(lang)
    }

    fun setPinCode(pin: String) = viewModelScope.launch(Dispatchers.IO) {
        val (hash, salt) = cryptoManager.hashPin(pin)
        settingsRepo.updateSecuritySettings {
            it.copy(pinEnabled = true, pinHash = hash, pinSalt = salt)
        }
    }

    fun disablePin() = viewModelScope.launch {
        settingsRepo.updateSecuritySettings {
            it.copy(pinEnabled = false, pinHash = "", pinSalt = "", biometricEnabled = false)
        }
        appLockManager.unlock()
    }

    fun verifyAndUnlockPin(pin: String): Boolean {
        val sec = securitySettings.value
        val ok = cryptoManager.verifyPin(pin, sec.pinHash, sec.pinSalt)
        if (ok) appLockManager.unlock()
        return ok
    }

    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.updateSecuritySettings { it.copy(biometricEnabled = enabled) }
    }

    fun setAutoLockSeconds(seconds: Int) = viewModelScope.launch {
        settingsRepo.updateSecuritySettings { it.copy(autoLockSeconds = seconds) }
    }

    fun setEncryptNewDocuments(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.updateSecuritySettings { it.copy(encryptNewDocuments = enabled) }
    }

    fun createCategory(name: String) = viewModelScope.launch {
        if (name.isNotBlank()) docRepo.createCategory(name.trim(), name.trim())
    }

    fun createFolder(name: String, categoryId: String?) = viewModelScope.launch {
        if (name.isNotBlank()) docRepo.createFolder(name.trim(), categoryId)
    }

    fun importSafDocument(
        uri: Uri,
        categoryId: String? = "cat_other",
        folderId: String? = null,
        onImported: (String) -> Unit = {}
    ) = viewModelScope.launch(Dispatchers.IO) {
        val (displayName, mime) = resolveDisplayNameAndMime(uri)
        val shouldEncrypt = securitySettings.value.encryptNewDocuments
        val safeName = Formatters.sanitizeFileName(displayName)
        val storedResult = storageManager.importFromSafUri(uri, safeName, encrypt = shouldEncrypt)

        storedResult.onSuccess { storedFile ->
            val isPdf = mime.contains("pdf", ignoreCase = true) || safeName.endsWith(".pdf", true)
            val docId = UUID.randomUUID().toString()
            val readable = storageManager.prepareReadableFile(storedFile)

            val pageCount = if (isPdf) pdfReader.getPageCount(readable).coerceAtLeast(1) else 1
            var extracted = ""
            if (isPdf) {
                extracted = pdfReader.extractTextAllPages(readable).getOrDefault("")
                if (extracted.isBlank() && appSettings.value.autoOcrAfterScan) {
                    extracted = ocrEngine.extractFromPdfFile(readable, OcrLanguage.ARABIC_AND_ENGLISH, maxPages = 15)
                        .getOrNull()?.text.orEmpty()
                }
            } else if (mime.startsWith("image/") && appSettings.value.autoOcrAfterScan) {
                extracted = ocrEngine.extractFromImageFile(readable, OcrLanguage.ARABIC_AND_ENGLISH)
                    .getOrNull()?.text.orEmpty()
            }
            if (readable != storedFile) readable.delete()

            val entity = DocumentEntity(
                id = docId,
                title = displayName.substringBeforeLast(".").ifBlank { safeName },
                docType = if (isPdf) "PDF" else "IMAGE",
                mimeType = if (isPdf) "application/pdf" else mime,
                categoryId = categoryId,
                folderId = folderId,
                filePath = storedFile.absolutePath,
                fileSizeBytes = storedFile.length(),
                pageCount = pageCount,
                isEncrypted = shouldEncrypt
            )
            docRepo.saveDocumentWithDetails(entity, extractedText = extracted)
            docRepo.markOpened(docId)
            notificationHelper.notifyDocumentProcessed(entity.title)
            refreshStorageStats()
            withContext(Dispatchers.Main) { onImported(docId) }
        }.onFailure { err ->
            _statusBanner.value = err.localizedMessage
        }
    }

    private fun resolveDisplayNameAndMime(uri: Uri): Pair<String, String> {
        var name = "document_${System.currentTimeMillis()}"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(idx) ?: name
            }
        }
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        return name to mime
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                context = context.applicationContext,
                docRepo = container.documentRepository,
                settingsRepo = container.settingsRepository,
                storageManager = container.storageManager,
                cryptoManager = container.cryptoManager,
                appLockManager = container.appLockManager,
                ocrEngine = container.ocrEngine,
                pdfReader = container.pdfReaderEngine,
                notificationHelper = container.notificationHelper
            ) as T
        }
    }
}
