package com.example.data.local.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "categories"
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val nameEn: String,
    val nameAr: String,
    val iconKey: String,
    val colorHex: Long,
    val isDefault: Boolean = true,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "folders",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("categoryId")]
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryId: String?,
    val parentFolderId: String? = null,
    val colorHex: Long = 0xFF43C6DB,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("categoryId"), Index("folderId"), Index("isTrashed"), Index("updatedAt")]
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val docType: String, // "SCAN", "PDF", "IMAGE", "IMPORTED"
    val mimeType: String,
    val categoryId: String?,
    val folderId: String?,
    val filePath: String,
    val thumbnailPath: String? = null,
    val fileSizeBytes: Long,
    val pageCount: Int = 1,
    val documentDate: String? = null,
    val notes: String = "",
    val isEncrypted: Boolean = false,
    val isTrashed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId")]
)
data class DocumentPageEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val pageNumber: Int,
    val imagePath: String,
    val rotationDegrees: Int = 0,
    val filterMode: String = "ORIGINAL",
    val ocrText: String = ""
)

@Entity(
    tableName = "extracted_texts",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId", unique = true)]
)
data class ExtractedTextEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val fullText: String,
    val languageDetected: String = "ara+eng",
    val confidence: Float = 0f,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "keywords",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId"), Index("keyword")]
)
data class KeywordEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val keyword: String
)

@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId", unique = true)]
)
data class FavoriteEntity(
    @PrimaryKey val documentId: String,
    val starredAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recent_files",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId", unique = true)]
)
data class RecentFileEntity(
    @PrimaryKey val documentId: String,
    val lastOpenedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "trash_items",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId", unique = true)]
)
data class TrashItemEntity(
    @PrimaryKey val documentId: String,
    val originalFolderId: String?,
    val originalCategoryId: String?,
    val trashedAt: Long = System.currentTimeMillis()
)
