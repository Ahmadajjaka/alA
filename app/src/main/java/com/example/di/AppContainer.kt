package com.example.di

import android.content.Context
import com.example.ai.document.AiDocumentToolsService
import com.example.ai.engine.LocalAiEngineManager
import com.example.ai.models.DeviceCapabilityInspector
import com.example.ai.models.ModelDownloadManager
import com.example.ai.router.AiTaskRouter
import com.example.data.local.database.MamoDatabase
import com.example.data.repositories.AiRepository
import com.example.data.repositories.DocumentRepository
import com.example.data.repositories.SettingsRepository
import com.example.ocr.engine.OcrEngine
import com.example.ocr.engine.TesseractOcrEngine
import com.example.ocr.languages.OcrLanguageManager
import com.example.pdf.design.StyledPdfGenerator
import com.example.pdf.reader.PdfReaderEngine
import com.example.pdf.tools.PdfToolsManager
import com.example.security.AppLockManager
import com.example.security.VaultCryptoManager
import com.example.storage.VaultStorageManager
import com.example.utils.NotificationHelper

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val cryptoManager = VaultCryptoManager()
    val appLockManager = AppLockManager()
    val storageManager = VaultStorageManager(appContext, cryptoManager)
    val notificationHelper = NotificationHelper(appContext)

    val database = MamoDatabase.getInstance(appContext)
    val documentRepository = DocumentRepository(database)
    val settingsRepository = SettingsRepository(database.settingsDao())
    val aiRepository = AiRepository(appContext, database.aiDao())

    val ocrLanguageManager = OcrLanguageManager(storageManager)
    val ocrEngine: OcrEngine = TesseractOcrEngine(ocrLanguageManager)

    val pdfReaderEngine = PdfReaderEngine()
    val pdfToolsManager = PdfToolsManager(appContext)
    val styledPdfGenerator = StyledPdfGenerator(appContext)

    val capabilityInspector = DeviceCapabilityInspector(appContext, storageManager)
    val modelDownloadManager = ModelDownloadManager(
        context = appContext,
        aiRepository = aiRepository,
        storageManager = storageManager,
        cryptoManager = cryptoManager,
        capabilityInspector = capabilityInspector,
        notificationHelper = notificationHelper
    )
    val localAiEngineManager = LocalAiEngineManager(
        context = appContext,
        aiRepository = aiRepository,
        capabilityInspector = capabilityInspector
    )
    val aiTaskRouter = AiTaskRouter(aiRepository, capabilityInspector)
    val aiDocumentToolsService = AiDocumentToolsService(localAiEngineManager)
}
