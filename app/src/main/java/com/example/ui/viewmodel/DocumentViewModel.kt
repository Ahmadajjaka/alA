package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.example.data.local.database.entities.CategoryEntity
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.local.database.entities.DocumentPageEntity
import com.example.data.local.database.entities.ExtractedTextEntity
import com.example.data.local.database.entities.FolderEntity
import com.example.data.local.database.entities.KeywordEntity
import com.example.data.repositories.DocumentRepository
import com.example.di.AppContainer
import com.example.ocr.engine.OcrEngine
import com.example.ocr.engine.OcrLanguage
import com.example.security.VaultCryptoManager
import com.example.storage.VaultStorageManager
import com.example.utils.NotificationHelper
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DocSortOrder { NEWEST, OLDEST, NAME, SIZE }
enum class DocTypeFilter { ALL, PDF, IMAGE, ENCRYPTED }

class DocumentViewModel(
    private val docRepo: DocumentRepository,
    private val storageManager: VaultStorageManager,
    private val cryptoManager: VaultCryptoManager,
    private val ocrEngine: OcrEngine,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    val categories: StateFlow<List<CategoryEntity>> = docRepo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderEntity>> = docRepo.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteDocs: StateFlow<List<DocumentEntity>> = docRepo.favoriteDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteIds: StateFlow<Set<String>> = combine(docRepo.favoriteIds) { it.first().toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val trashedDocs: StateFlow<List<DocumentEntity>> = docRepo.trashedDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pagedDocuments: Flow<PagingData<DocumentEntity>> =
        docRepo.pagedDocuments().cachedIn(viewModelScope)

    private val _sortOrder = MutableStateFlow(DocSortOrder.NEWEST)
    val sortOrder: StateFlow<DocSortOrder> = _sortOrder.asStateFlow()

    private val _typeFilter = MutableStateFlow(DocTypeFilter.ALL)
    val typeFilter: StateFlow<DocTypeFilter> = _typeFilter.asStateFlow()

    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    val selectedCategoryId: StateFlow<String?> = _selectedCategoryId.asStateFlow()

    val filteredDocuments: StateFlow<List<DocumentEntity>> = combine(
        docRepo.allDocuments,
        _sortOrder,
        _typeFilter,
        _selectedCategoryId
    ) { docs, sort, filter, catId ->
        val filtered = docs.filter { doc ->
            val catOk = catId == null || doc.categoryId == catId
            val typeOk = when (filter) {
                DocTypeFilter.ALL -> true
                DocTypeFilter.PDF -> doc.docType == "PDF" || doc.mimeType == "application/pdf"
                DocTypeFilter.IMAGE -> doc.docType == "IMAGE" || doc.docType == "SCAN"
                DocTypeFilter.ENCRYPTED -> doc.isEncrypted
            }
            catOk && typeOk
        }
        when (sort) {
            DocSortOrder.NEWEST -> filtered.sortedByDescending { it.updatedAt }
            DocSortOrder.OLDEST -> filtered.sortedBy { it.updatedAt }
            DocSortOrder.NAME -> filtered.sortedBy { it.title.lowercase() }
            DocSortOrder.SIZE -> filtered.sortedByDescending { it.fileSizeBytes }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchResults: StateFlow<List<DocumentEntity>> = _searchQuery
        .flatMapLatest { q -> docRepo.smartSearch(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ocrRunning = MutableStateFlow(false)
    val ocrRunning: StateFlow<Boolean> = _ocrRunning.asStateFlow()

    private val _ocrError = MutableStateFlow<String?>(null)
    val ocrError: StateFlow<String?> = _ocrError.asStateFlow()

    fun setSortOrder(order: DocSortOrder) { _sortOrder.value = order }
    fun setTypeFilter(filter: DocTypeFilter) { _typeFilter.value = filter }
    fun setSelectedCategory(catId: String?) { _selectedCategoryId.value = catId }
    fun setSearchQuery(query: String) { _searchQuery.value = query }

    fun observeDocument(docId: String): Flow<DocumentEntity?> = docRepo.observeDocument(docId)
    fun observePages(docId: String): Flow<List<DocumentPageEntity>> = docRepo.observePages(docId)
    fun observeExtractedText(docId: String): Flow<ExtractedTextEntity?> = docRepo.observeExtractedText(docId)
    fun observeKeywords(docId: String): Flow<List<KeywordEntity>> = docRepo.observeKeywords(docId)
    fun observeFolder(folderId: String): Flow<FolderEntity?> = docRepo.observeFolder(folderId)
    fun observeDocumentsInFolder(folderId: String): Flow<List<DocumentEntity>> =
        docRepo.observeDocumentsByFolder(folderId)

    fun markOpened(docId: String) = viewModelScope.launch { docRepo.markOpened(docId) }

    fun toggleFavorite(docId: String) = viewModelScope.launch {
        val current = docId in favoriteIds.value
        docRepo.toggleFavorite(docId, current)
    }

    fun renameDocument(docId: String, newTitle: String) = viewModelScope.launch {
        if (newTitle.isNotBlank()) docRepo.renameDocument(docId, newTitle.trim())
    }

    fun moveDocument(docId: String, folderId: String?, categoryId: String?) = viewModelScope.launch {
        docRepo.moveDocument(docId, folderId, categoryId)
    }

    fun duplicateDocument(docId: String) = viewModelScope.launch(Dispatchers.IO) {
        val dest = File(storageManager.documentsDir, "copy_${UUID.randomUUID()}.dat")
        docRepo.duplicateDocument(docId, dest)
    }

    fun moveToTrash(docId: String) = viewModelScope.launch { docRepo.moveToTrash(docId) }
    fun restoreFromTrash(docId: String) = viewModelScope.launch { docRepo.restoreFromTrash(docId) }
    fun deletePermanently(docId: String) = viewModelScope.launch { docRepo.deletePermanently(docId) }

    fun emptyTrash() = viewModelScope.launch {
        trashedDocs.value.forEach { docRepo.deletePermanently(it.id) }
    }

    fun createFolder(name: String, categoryId: String?) = viewModelScope.launch {
        if (name.isNotBlank()) docRepo.createFolder(name.trim(), categoryId)
    }

    fun deleteFolder(folderId: String) = viewModelScope.launch { docRepo.deleteFolder(folderId) }

    fun updateMetadata(
        docId: String,
        title: String,
        categoryId: String?,
        folderId: String?,
        docDate: String?,
        notes: String,
        keywordsCsv: String
    ) = viewModelScope.launch {
        val kws = keywordsCsv.split(",", "،").map { it.trim() }.filter { it.isNotEmpty() }
        docRepo.updateMetadata(docId, title, categoryId, folderId, docDate, notes, kws)
    }

    fun toggleEncryption(docId: String, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch(Dispatchers.IO) {
        val doc = docRepo.getDocument(docId) ?: return@launch
        val file = File(doc.filePath)
        if (!file.exists()) return@launch
        if (doc.isEncrypted) {
            val plain = cryptoManager.readDecryptedBytes(file)
            val tmp = File(storageManager.tempDir, "${file.name}.dec")
            tmp.writeBytes(plain)
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
            docRepo.updateDocumentEncryption(docId, false, file.absolutePath, file.length())
            withContext(Dispatchers.Main) { onDone(false) }
        } else {
            cryptoManager.encryptFileAtomically(file, file)
            docRepo.updateDocumentEncryption(docId, true, file.absolutePath, file.length())
            withContext(Dispatchers.Main) { onDone(true) }
        }
    }

    suspend fun prepareReadableFile(filePath: String): File =
        storageManager.prepareReadableFile(File(filePath))

    fun exportToSaf(docId: String, destUri: Uri, onResult: (Boolean) -> Unit) =
        viewModelScope.launch(Dispatchers.IO) {
            val doc = docRepo.getDocument(docId) ?: return@launch
            val res = storageManager.exportToSafUri(File(doc.filePath), destUri)
            withContext(Dispatchers.Main) { onResult(res.isSuccess) }
        }

    fun runOcrForDocument(docId: String, language: OcrLanguage) = viewModelScope.launch(Dispatchers.IO) {
        _ocrRunning.value = true
        _ocrError.value = null
        try {
            val doc = docRepo.getDocument(docId) ?: error("Document not found")
            val storedFile = File(doc.filePath)
            val readable = storageManager.prepareReadableFile(storedFile)
            val isPdf = doc.docType == "PDF" || doc.mimeType == "application/pdf"
            val result = if (isPdf) {
                ocrEngine.extractFromPdfFile(readable, language)
            } else {
                ocrEngine.extractFromImageFile(readable, language)
            }
            if (readable != storedFile) readable.delete()

            val extracted = result.getOrThrow()
            docRepo.updateOcrText(docId, extracted.text, extracted.languageCode)
            notificationHelper.notifyDocumentProcessed(doc.title)
        } catch (e: Exception) {
            _ocrError.value = e.localizedMessage ?: "OCR failed"
        } finally {
            _ocrRunning.value = false
        }
    }

    fun saveOcrText(docId: String, editedText: String) = viewModelScope.launch {
        docRepo.updateOcrText(docId, editedText)
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DocumentViewModel(
                docRepo = container.documentRepository,
                storageManager = container.storageManager,
                cryptoManager = container.cryptoManager,
                ocrEngine = container.ocrEngine,
                notificationHelper = container.notificationHelper
            ) as T
        }
    }
}
