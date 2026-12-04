package com.example.data.local.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.local.database.entities.CategoryEntity
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.local.database.entities.DocumentPageEntity
import com.example.data.local.database.entities.DocumentSearchFtsEntity
import com.example.data.local.database.entities.ExtractedTextEntity
import com.example.data.local.database.entities.FavoriteEntity
import com.example.data.local.database.entities.FolderEntity
import com.example.data.local.database.entities.KeywordEntity
import com.example.data.local.database.entities.RecentFileEntity
import com.example.data.local.database.entities.TrashItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity)

    @Query("SELECT * FROM folders ORDER BY createdAt DESC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE categoryId = :categoryId ORDER BY createdAt DESC")
    fun observeFoldersByCategory(categoryId: String): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :folderId")
    fun observeFolderById(folderId: String): Flow<FolderEntity?>

    @Query("SELECT * FROM folders WHERE id = :folderId")
    suspend fun getFolderById(folderId: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: String)

    @Query("SELECT * FROM documents WHERE isTrashed = 0 ORDER BY updatedAt DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 ORDER BY updatedAt DESC")
    fun pagingAllDocuments(): PagingSource<Int, DocumentEntity>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND folderId = :folderId ORDER BY updatedAt DESC")
    fun observeDocumentsInFolder(folderId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 0 AND categoryId = :categoryId ORDER BY updatedAt DESC")
    fun observeDocumentsInCategory(categoryId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :docId")
    fun observeDocumentById(docId: String): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :docId")
    suspend fun getDocumentById(docId: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: DocumentEntity)

    @Update
    suspend fun updateDocument(doc: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :docId")
    suspend fun hardDeleteDocument(docId: String)

    // Pages
    @Query("SELECT * FROM document_pages WHERE documentId = :docId ORDER BY pageNumber ASC")
    fun observePages(docId: String): Flow<List<DocumentPageEntity>>

    @Query("SELECT * FROM document_pages WHERE documentId = :docId ORDER BY pageNumber ASC")
    suspend fun getPages(docId: String): List<DocumentPageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<DocumentPageEntity>)

    @Query("DELETE FROM document_pages WHERE documentId = :docId")
    suspend fun deletePagesForDocument(docId: String)

    // Extracted Texts & FTS
    @Query("SELECT * FROM extracted_texts WHERE documentId = :docId LIMIT 1")
    fun observeExtractedText(docId: String): Flow<ExtractedTextEntity?>

    @Query("SELECT * FROM extracted_texts WHERE documentId = :docId LIMIT 1")
    suspend fun getExtractedText(docId: String): ExtractedTextEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExtractedText(extracted: ExtractedTextEntity)

    @Query("SELECT * FROM keywords WHERE documentId = :docId")
    fun observeKeywords(docId: String): Flow<List<KeywordEntity>>

    @Query("SELECT * FROM keywords WHERE documentId = :docId")
    suspend fun getKeywords(docId: String): List<KeywordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKeywords(keywords: List<KeywordEntity>)

    @Query("DELETE FROM keywords WHERE documentId = :docId")
    suspend fun deleteKeywordsForDocument(docId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFtsEntry(entry: DocumentSearchFtsEntity)

    @Query("DELETE FROM document_search_fts WHERE documentId = :docId")
    suspend fun deleteFtsEntry(docId: String)

    @Query(
        """
        SELECT documents.* FROM documents
        INNER JOIN document_search_fts ON documents.id = document_search_fts.documentId
        WHERE documents.isTrashed = 0 AND document_search_fts MATCH :ftsQuery
        ORDER BY documents.updatedAt DESC
        """
    )
    fun searchDocumentsFts(ftsQuery: String): Flow<List<DocumentEntity>>

    @Query(
        """
        SELECT DISTINCT documents.* FROM documents
        LEFT JOIN extracted_texts ON documents.id = extracted_texts.documentId
        LEFT JOIN document_search_fts ON documents.id = document_search_fts.documentId
        WHERE documents.isTrashed = 0 AND (
            documents.title LIKE '%' || :query || '%' OR
            documents.notes LIKE '%' || :query || '%' OR
            documents.documentDate LIKE '%' || :query || '%' OR
            extracted_texts.fullText LIKE '%' || :query || '%' OR
            document_search_fts.normalizedTitle LIKE '%' || :normalizedToken || '%' OR
            document_search_fts.normalizedOcrText LIKE '%' || :normalizedToken || '%' OR
            document_search_fts.normalizedKeywords LIKE '%' || :normalizedToken || '%' OR
            document_search_fts.normalizedFolder LIKE '%' || :normalizedToken || '%' OR
            document_search_fts.normalizedNotes LIKE '%' || :normalizedToken || '%'
        )
        ORDER BY documents.updatedAt DESC
        """
    )
    fun searchDocumentsFallback(query: String, normalizedToken: String): Flow<List<DocumentEntity>>

    // Favorites
    @Query(
        """
        SELECT documents.* FROM documents
        INNER JOIN favorites ON documents.id = favorites.documentId
        WHERE documents.isTrashed = 0
        ORDER BY favorites.starredAt DESC
        """
    )
    fun observeFavoriteDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT documentId FROM favorites")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE documentId = :docId")
    suspend fun removeFavorite(docId: String)

    // Recent files
    @Query(
        """
        SELECT documents.* FROM documents
        INNER JOIN recent_files ON documents.id = recent_files.documentId
        WHERE documents.isTrashed = 0
        ORDER BY recent_files.lastOpenedAt DESC
        LIMIT 15
        """
    )
    fun observeRecentDocuments(): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordRecent(recent: RecentFileEntity)

    // Trash
    @Query(
        """
        SELECT documents.* FROM documents
        INNER JOIN trash_items ON documents.id = trash_items.documentId
        WHERE documents.isTrashed = 1
        ORDER BY trash_items.trashedAt DESC
        """
    )
    fun observeTrashedDocuments(): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrashItem(item: TrashItemEntity)

    @Query("SELECT * FROM trash_items WHERE documentId = :docId LIMIT 1")
    suspend fun getTrashItem(docId: String): TrashItemEntity?

    @Query("DELETE FROM trash_items WHERE documentId = :docId")
    suspend fun deleteTrashItem(docId: String)

    @Transaction
    suspend fun moveToTrash(docId: String) {
        val doc = getDocumentById(docId) ?: return
        insertTrashItem(
            TrashItemEntity(
                documentId = docId,
                originalFolderId = doc.folderId,
                originalCategoryId = doc.categoryId
            )
        )
        updateDocument(doc.copy(isTrashed = true, updatedAt = System.currentTimeMillis()))
    }

    @Transaction
    suspend fun restoreFromTrash(docId: String) {
        val doc = getDocumentById(docId) ?: return
        val trash = getTrashItem(docId)
        updateDocument(
            doc.copy(
                isTrashed = false,
                folderId = trash?.originalFolderId ?: doc.folderId,
                categoryId = trash?.originalCategoryId ?: doc.categoryId,
                updatedAt = System.currentTimeMillis()
            )
        )
        deleteTrashItem(docId)
    }

    // Telemetry counts
    @Query("SELECT COUNT(*) FROM documents WHERE isTrashed = 0")
    fun observeDocumentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM documents WHERE isTrashed = 0 AND (docType = 'PDF' OR mimeType = 'application/pdf')")
    fun observePdfCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM documents WHERE isTrashed = 0 AND (docType = 'IMAGE' OR docType = 'SCAN')")
    fun observeImageDocCount(): Flow<Int>
}
