package com.example.data.repositories

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.room.withTransaction
import com.example.data.local.database.MamoDatabase
import com.example.data.local.database.entities.CategoryEntity
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.local.database.entities.DocumentPageEntity
import com.example.data.local.database.entities.DocumentSearchFtsEntity
import com.example.data.local.database.entities.ExtractedTextEntity
import com.example.data.local.database.entities.FavoriteEntity
import com.example.data.local.database.entities.FolderEntity
import com.example.data.local.database.entities.KeywordEntity
import com.example.data.local.database.entities.RecentFileEntity
import com.example.utils.ArabicNormalizer
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

class DocumentRepository(
    private val db: MamoDatabase
) {
    private val dao = db.documentDao()

    val categories: Flow<List<CategoryEntity>> = dao.observeCategories()
    val folders: Flow<List<FolderEntity>> = dao.observeFolders()
    val allDocuments: Flow<List<DocumentEntity>> = dao.observeAllDocuments()
    val favoriteDocuments: Flow<List<DocumentEntity>> = dao.observeFavoriteDocuments()
    val favoriteIds: Flow<List<String>> = dao.observeFavoriteIds()
    val recentDocuments: Flow<List<DocumentEntity>> = dao.observeRecentDocuments()
    val trashedDocuments: Flow<List<DocumentEntity>> = dao.observeTrashedDocuments()

    val documentCount: Flow<Int> = dao.observeDocumentCount()
    val pdfCount: Flow<Int> = dao.observePdfCount()
    val imageDocCount: Flow<Int> = dao.observeImageDocCount()

    fun pagedDocuments(): Flow<PagingData<DocumentEntity>> = Pager(
        config = PagingConfig(pageSize = 30, enablePlaceholders = false),
        pagingSourceFactory = { dao.pagingAllDocuments() }
    ).flow

    fun observeDocumentsByFolder(folderId: String): Flow<List<DocumentEntity>> =
        dao.observeDocumentsInFolder(folderId)

    fun observeDocumentsByCategory(categoryId: String): Flow<List<DocumentEntity>> =
        dao.observeDocumentsInCategory(categoryId)

    fun observeFolder(folderId: String): Flow<FolderEntity?> = dao.observeFolderById(folderId)

    fun observeDocument(docId: String): Flow<DocumentEntity?> = dao.observeDocumentById(docId)

    fun observePages(docId: String): Flow<List<DocumentPageEntity>> = dao.observePages(docId)

    fun observeExtractedText(docId: String): Flow<ExtractedTextEntity?> = dao.observeExtractedText(docId)

    fun observeKeywords(docId: String): Flow<List<KeywordEntity>> = dao.observeKeywords(docId)

    suspend fun ensureSeeded() {
        dao.insertCategories(MamoDatabase.DEFAULT_CATEGORIES)
    }

    suspend fun createCategory(nameEn: String, nameAr: String, colorHex: Long = 0xFF43C6DB): CategoryEntity {
        val entity = CategoryEntity(
            id = "cat_${UUID.randomUUID()}",
            nameEn = nameEn,
            nameAr = nameAr.ifBlank { nameEn },
            iconKey = "folder",
            colorHex = colorHex,
            isDefault = false,
            sortOrder = 100
        )
        dao.insertCategory(entity)
        return entity
    }

    suspend fun createFolder(name: String, categoryId: String?, colorHex: Long = 0xFF43C6DB): FolderEntity {
        val folder = FolderEntity(
            id = "fld_${UUID.randomUUID()}",
            name = name,
            categoryId = categoryId,
            colorHex = colorHex
        )
        dao.insertFolder(folder)
        return folder
    }

    suspend fun deleteFolder(folderId: String) = dao.deleteFolder(folderId)

    suspend fun saveDocumentWithDetails(
        document: DocumentEntity,
        pages: List<DocumentPageEntity> = emptyList(),
        extractedText: String = "",
        languageDetected: String = "ara+eng",
        keywords: List<String> = emptyList()
    ) {
        db.withTransaction {
            dao.insertDocument(document)
            if (pages.isNotEmpty()) {
                dao.deletePagesForDocument(document.id)
                dao.insertPages(pages)
            }
            if (extractedText.isNotBlank()) {
                dao.insertExtractedText(
                    ExtractedTextEntity(
                        id = "ocr_${document.id}",
                        documentId = document.id,
                        fullText = extractedText,
                        languageDetected = languageDetected,
                        confidence = 0.9f
                    )
                )
            }
            if (keywords.isNotEmpty()) {
                dao.deleteKeywordsForDocument(document.id)
                dao.insertKeywords(
                    keywords.map { kw ->
                        KeywordEntity(
                            id = "kw_${UUID.randomUUID()}",
                            documentId = document.id,
                            keyword = kw.trim()
                        )
                    }
                )
            }
        }
        rebuildFtsIndex(document.id)
    }

    suspend fun updateOcrText(docId: String, newText: String, language: String = "ara+eng") {
        db.withTransaction {
            dao.insertExtractedText(
                ExtractedTextEntity(
                    id = "ocr_$docId",
                    documentId = docId,
                    fullText = newText,
                    languageDetected = language,
                    confidence = 1f,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dao.getDocumentById(docId)?.let { doc ->
                dao.updateDocument(doc.copy(updatedAt = System.currentTimeMillis()))
            }
        }
        rebuildFtsIndex(docId)
    }

    suspend fun updateMetadata(
        docId: String,
        title: String,
        categoryId: String?,
        folderId: String?,
        documentDate: String?,
        notes: String,
        keywords: List<String>
    ) {
        db.withTransaction {
            val doc = dao.getDocumentById(docId) ?: return@withTransaction
            dao.updateDocument(
                doc.copy(
                    title = title,
                    categoryId = categoryId,
                    folderId = folderId,
                    documentDate = documentDate?.takeIf { it.isNotBlank() },
                    notes = notes,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dao.deleteKeywordsForDocument(docId)
            if (keywords.isNotEmpty()) {
                dao.insertKeywords(
                    keywords.filter { it.isNotBlank() }.map { kw ->
                        KeywordEntity(id = "kw_${UUID.randomUUID()}", documentId = docId, keyword = kw.trim())
                    }
                )
            }
        }
        rebuildFtsIndex(docId)
    }

    suspend fun updateDocumentEncryption(docId: String, encrypted: Boolean, newPath: String, newSize: Long) {
        val doc = dao.getDocumentById(docId) ?: return
        dao.updateDocument(
            doc.copy(
                isEncrypted = encrypted,
                filePath = newPath,
                fileSizeBytes = newSize,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameDocument(docId: String, newTitle: String) {
        val doc = dao.getDocumentById(docId) ?: return
        dao.updateDocument(doc.copy(title = newTitle, updatedAt = System.currentTimeMillis()))
        rebuildFtsIndex(docId)
    }

    suspend fun moveDocument(docId: String, folderId: String?, categoryId: String?) {
        val doc = dao.getDocumentById(docId) ?: return
        dao.updateDocument(
            doc.copy(
                folderId = folderId,
                categoryId = categoryId ?: doc.categoryId,
                updatedAt = System.currentTimeMillis()
            )
        )
        rebuildFtsIndex(docId)
    }

    suspend fun duplicateDocument(docId: String, destFile: File): DocumentEntity? = withContext(Dispatchers.IO) {
        val original = dao.getDocumentById(docId) ?: return@withContext null
        val srcFile = File(original.filePath)
        if (!srcFile.exists()) return@withContext null
        srcFile.copyTo(destFile, overwrite = true)

        val newId = UUID.randomUUID().toString()
        val copyDoc = original.copy(
            id = newId,
            title = "${original.title} (Copy)",
            filePath = destFile.absolutePath,
            fileSizeBytes = destFile.length(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val ocr = dao.getExtractedText(docId)?.fullText.orEmpty()
        val kws = dao.getKeywords(docId).map { it.keyword }
        saveDocumentWithDetails(copyDoc, emptyList(), ocr, "ara+eng", kws)
        copyDoc
    }

    suspend fun moveToTrash(docId: String) = dao.moveToTrash(docId)

    suspend fun restoreFromTrash(docId: String) = dao.restoreFromTrash(docId)

    suspend fun deletePermanently(docId: String) {
        val doc = dao.getDocumentById(docId)
        val pages = dao.getPages(docId)
        db.withTransaction {
            dao.deleteTrashItem(docId)
            dao.deleteFtsEntry(docId)
            dao.hardDeleteDocument(docId)
        }
        withContext(Dispatchers.IO) {
            doc?.filePath?.let { File(it).delete() }
            doc?.thumbnailPath?.let { File(it).delete() }
            pages.forEach { File(it.imagePath).delete() }
        }
    }

    suspend fun toggleFavorite(docId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) dao.removeFavorite(docId) else dao.addFavorite(FavoriteEntity(docId))
    }

    suspend fun markOpened(docId: String) {
        dao.recordRecent(RecentFileEntity(docId, System.currentTimeMillis()))
    }

    suspend fun getDocument(docId: String): DocumentEntity? = dao.getDocumentById(docId)
    suspend fun getPagesSync(docId: String): List<DocumentPageEntity> = dao.getPages(docId)
    suspend fun getExtractedTextSync(docId: String): String = dao.getExtractedText(docId)?.fullText.orEmpty()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun smartSearch(rawQuery: String): Flow<List<DocumentEntity>> {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return allDocuments
        val normalized = ArabicNormalizer.normalizeForSearch(trimmed)
        val tokens = normalized.split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return flowOf(emptyList())
        val ftsQuery = tokens.joinToString(" ") { "${it.replace("\"", "")}*" }
        return combine(
            dao.searchDocumentsFts(ftsQuery),
            dao.searchDocumentsFallback(trimmed, tokens.first())
        ) { ftsMatches, likeMatches ->
            (ftsMatches + likeMatches).distinctBy { it.id }
        }
    }

    private suspend fun rebuildFtsIndex(docId: String) {
        val doc = dao.getDocumentById(docId) ?: return
        val folderName = doc.folderId?.let { dao.getFolderById(it)?.name }.orEmpty()
        val ocrText = dao.getExtractedText(docId)?.fullText.orEmpty()
        val keywords = dao.getKeywords(docId).joinToString(" ") { it.keyword }
        dao.upsertFtsEntry(
            DocumentSearchFtsEntity(
                documentId = docId,
                normalizedTitle = ArabicNormalizer.normalizeForSearch(doc.title),
                normalizedFolder = ArabicNormalizer.normalizeForSearch(folderName),
                normalizedOcrText = ArabicNormalizer.normalizeForSearch(ocrText),
                normalizedKeywords = ArabicNormalizer.normalizeForSearch(keywords),
                normalizedNotes = ArabicNormalizer.normalizeForSearch(doc.notes),
                documentDate = doc.documentDate.orEmpty(),
                docType = doc.docType.lowercase()
            )
        )
    }
}
