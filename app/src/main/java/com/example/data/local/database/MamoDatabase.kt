package com.example.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.database.dao.AiDao
import com.example.data.local.database.dao.DocumentDao
import com.example.data.local.database.dao.SettingsDao
import com.example.data.local.database.entities.AiConversationEntity
import com.example.data.local.database.entities.AiMessageEntity
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.local.database.entities.AppSettingsEntity
import com.example.data.local.database.entities.CategoryEntity
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.local.database.entities.DocumentPageEntity
import com.example.data.local.database.entities.DocumentSearchFtsEntity
import com.example.data.local.database.entities.ExtractedTextEntity
import com.example.data.local.database.entities.FavoriteEntity
import com.example.data.local.database.entities.FolderEntity
import com.example.data.local.database.entities.KeywordEntity
import com.example.data.local.database.entities.ModelDownloadEntity
import com.example.data.local.database.entities.RecentFileEntity
import com.example.data.local.database.entities.SecuritySettingsEntity
import com.example.data.local.database.entities.TrashItemEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        CategoryEntity::class,
        FolderEntity::class,
        DocumentEntity::class,
        DocumentPageEntity::class,
        ExtractedTextEntity::class,
        DocumentSearchFtsEntity::class,
        KeywordEntity::class,
        FavoriteEntity::class,
        RecentFileEntity::class,
        TrashItemEntity::class,
        AiModelEntity::class,
        ModelDownloadEntity::class,
        AiConversationEntity::class,
        AiMessageEntity::class,
        AppSettingsEntity::class,
        SecuritySettingsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MamoDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun aiDao(): AiDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved schema migration scaffold for future upgrades without destructive fallback.
            }
        }

        val DEFAULT_CATEGORIES = listOf(
            CategoryEntity("cat_id", "Personal IDs", "الهوية الشخصية", "badge", 0xFF43C6DB, true, 1),
            CategoryEntity("cat_passport", "Passports", "جوازات السفر", "flight", 0xFF38BDF8, true, 2),
            CategoryEntity("cat_cert", "Certificates", "الشهادات", "workspace_premium", 0xFF818CF8, true, 3),
            CategoryEntity("cat_contract", "Contracts", "العقود", "gavel", 0xFFF59E0B, true, 4),
            CategoryEntity("cat_invoice", "Invoices", "الفواتير", "receipt_long", 0xFF10B981, true, 5),
            CategoryEntity("cat_medical", "Medical Documents", "الوثائق الطبية", "medical_services", 0xFFF43F5E, true, 6),
            CategoryEntity("cat_legal", "Legal Documents", "الوثائق القانونية", "balance", 0xFFA855F7, true, 7),
            CategoryEntity("cat_academic", "Academic Documents", "المستندات الدراسية", "school", 0xFF06B6D4, true, 8),
            CategoryEntity("cat_financial", "Financial Documents", "المستندات المالية", "account_balance", 0xFF22C55E, true, 9),
            CategoryEntity("cat_other", "Other Documents", "مستندات أخرى", "folder", 0xFF94A3B8, true, 10)
        )

        @Volatile
        private var INSTANCE: MamoDatabase? = null

        fun getInstance(context: Context): MamoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MamoDatabase::class.java,
                    "mamo_documents.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val instance = getInstance(context)
                                instance.documentDao().insertCategories(DEFAULT_CATEGORIES)
                                instance.settingsDao().upsertAppSettings(AppSettingsEntity())
                                instance.settingsDao().upsertSecuritySettings(SecuritySettingsEntity())
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
