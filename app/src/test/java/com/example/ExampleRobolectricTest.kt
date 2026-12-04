package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.models.CompatibilityStatus
import com.example.ai.models.DeviceCapabilityInspector
import com.example.ai.router.AiTaskComplexity
import com.example.ai.router.AiTaskRouter
import com.example.ai.router.RouterDecision
import com.example.data.local.database.MamoDatabase
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.repositories.AiRepository
import com.example.data.repositories.DocumentRepository
import com.example.ocr.languages.OcrLanguageManager
import com.example.pdf.converter.ImageToPdfConverter
import com.example.pdf.design.MarginPreset
import com.example.pdf.design.MultiUpLayout
import com.example.pdf.design.PaperDesignTemplate
import com.example.pdf.design.PaperSizePreset
import com.example.pdf.design.PrintPaperConfig
import com.example.pdf.design.StyledPdfGenerator
import com.example.pdf.tools.PdfToolsManager
import com.example.scanner.crop.EdgeDetector
import com.example.scanner.crop.PerspectiveCorrector
import com.example.scanner.filters.DocumentFilters
import com.example.scanner.filters.ScanFilterMode
import com.example.scanner.idcard.IdCardCompositor
import com.example.scanner.idcard.IdCardLayoutStyle
import com.example.security.AppLockManager
import com.example.security.VaultCryptoManager
import com.example.storage.VaultStorageManager
import com.example.utils.AppLanguage
import com.example.utils.LocaleHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var context: Context
    private lateinit var db: MamoDatabase
    private lateinit var docRepo: DocumentRepository
    private lateinit var aiRepo: AiRepository
    private lateinit var cryptoManager: VaultCryptoManager
    private lateinit var storageManager: VaultStorageManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        db = Room.inMemoryDatabaseBuilder(context, MamoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        docRepo = DocumentRepository(db)
        aiRepo = AiRepository(context, db.aiDao())
        cryptoManager = VaultCryptoManager()
        storageManager = VaultStorageManager(context, cryptoManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app localization supports English and Arabic RTL resources`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("MAMO Documents", appName)

        val arContext = LocaleHelper.wrapContext(context, AppLanguage.ARABIC)
        assertEquals("MAMO أوراقي", arContext.getString(R.string.app_name))
        assertEquals(
            LayoutDirection.Rtl,
            LocaleHelper.layoutDirectionFor(LocaleHelper.resolveLocale(AppLanguage.ARABIC))
        )
        assertEquals(
            LayoutDirection.Ltr,
            LocaleHelper.layoutDirectionFor(LocaleHelper.resolveLocale(AppLanguage.ENGLISH))
        )
    }

    @Test
    fun `bundled arabic and english tessdata extract cleanly offline`() = runBlocking {
        val langManager = OcrLanguageManager(storageManager)
        langManager.ensureBundledLanguagesReady()
        assertTrue(langManager.areLanguagesInstalled())
        assertTrue(File(storageManager.tessDataDir, "ara.traineddata").length() > 100_000L)
        assertTrue(File(storageManager.tessDataDir, "eng.traineddata").length() > 100_000L)
    }

    @Test
    fun `room seeds 10 categories saves doc indexes arabic fts and handles trash`() = runBlocking {
        docRepo.ensureSeeded()
        val categories = docRepo.categories.first()
        assertEquals(10, categories.size)

        val folder = docRepo.createFolder("Contracts 2026", "cat_contract")
        val tmpFile = File(storageManager.documentsDir, "sample_doc.pdf").apply { writeText("PDF") }

        val doc = DocumentEntity(
            id = "doc_1",
            title = "عقد إيجار شقة",
            docType = "PDF",
            mimeType = "application/pdf",
            categoryId = "cat_contract",
            folderId = folder.id,
            filePath = tmpFile.absolutePath,
            fileSizeBytes = tmpFile.length(),
            documentDate = "2026-05-01"
        )
        docRepo.saveDocumentWithDetails(
            document = doc,
            extractedText = "عَقْدُ إِيجَارٍ رَسْمِيٌّ بَيْنَ الطَّرَفَيْنِ",
            keywords = listOf("إيجار", "عقد")
        )

        // Search without hamza / tashkeel
        val searchHits = docRepo.smartSearch("عقد ايجار").first()
        assertEquals(1, searchHits.size)
        assertEquals("doc_1", searchHits.first().id)

        // Favorite toggle
        docRepo.toggleFavorite("doc_1", currentlyFavorite = false)
        assertEquals(1, docRepo.favoriteDocuments.first().size)

        // Trash & restore
        docRepo.moveToTrash("doc_1")
        assertTrue(docRepo.allDocuments.first().isEmpty())
        assertEquals(1, docRepo.trashedDocuments.first().size)

        docRepo.restoreFromTrash("doc_1")
        assertEquals(1, docRepo.allDocuments.first().size)
    }

    @Test
    fun `image to pdf and pdf merge produce valid pages and preserve sources on failure`() = runBlocking {
        val img1 = createSampleJpeg("p1.jpg", Color.CYAN)
        val img2 = createSampleJpeg("p2.jpg", Color.BLUE)
        val pdf1 = File(storageManager.tempDir, "one.pdf")
        val pdf2 = File(storageManager.tempDir, "two.pdf")

        ImageToPdfConverter.convertImagesToPdf(listOf(img1, img2), pdf1).getOrThrow()
        ImageToPdfConverter.convertImagesToPdf(listOf(img1), pdf2).getOrThrow()

        PDDocument.load(pdf1).use { assertEquals(2, it.numberOfPages) }

        val tools = PdfToolsManager(context)
        val merged = File(storageManager.tempDir, "merged.pdf")
        tools.mergePdfs(listOf(pdf1, pdf2), merged).getOrThrow()
        PDDocument.load(merged).use { assertEquals(3, it.numberOfPages) }

        // Failure case (single PDF merge rejected) leaves sources untouched
        val badResult = tools.mergePdfs(listOf(pdf1), File(storageManager.tempDir, "bad.pdf"))
        assertTrue(badResult.isFailure)
        assertTrue(pdf1.exists() && pdf1.length() > 0L)
    }

    @Test
    fun `pin hashing and sha256 verification work reliably`() {
        val (hash, salt) = cryptoManager.hashPin("2580")
        assertTrue(cryptoManager.verifyPin("2580", hash, salt))
        assertFalse(cryptoManager.verifyPin("9999", hash, salt))

        val sample = File(storageManager.tempDir, "hash_check.txt").apply {
            writeText("MAMO offline vault integrity")
        }
        val digest = cryptoManager.sha256(sample)
        assertEquals(64, digest.length)

        val lockManager = AppLockManager()
        lockManager.lockOnColdStartIfEnabled(true)
        assertTrue(lockManager.isLocked.value)
        lockManager.unlock()
        assertFalse(lockManager.isLocked.value)
    }

    @Test
    fun `ai registry syncs and router handles compatibility and fallback`() = runBlocking {
        aiRepo.syncRegistryFromAssets()
        val seededModels = aiRepo.getAllModels()
        assertTrue(seededModels.size >= 5)

        val inspector = DeviceCapabilityInspector(context, storageManager)
        val badFormat = seededModels.first().copy(format = "GGUF")
        assertEquals(CompatibilityStatus.UNSUPPORTED_FORMAT, inspector.evaluateModel(badFormat).status)

        val impossibleRam = seededModels.first().copy(minRamMb = 999_999)
        val ramStatus = inspector.evaluateModel(impossibleRam).status
        assertTrue(ramStatus == CompatibilityStatus.INCOMPATIBLE_RAM || ramStatus == CompatibilityStatus.INCOMPATIBLE_ABI)

        // Install a dummy Lite model file and verify router falls back to LITE when STRONG isn't installed
        val dummyLiteFile = File(storageManager.modelsDir, "lite_test.litertlm").apply { writeText("bundle") }
        val liteModel = AiModelEntity(
            id = "test_lite",
            name = "Test Lite",
            family = "Qwen",
            developer = "Test",
            tier = "LITE",
            format = "LITERTLM",
            fileName = "lite_test.litertlm",
            downloadUrl = "",
            sizeBytes = 10_000L,
            minRamMb = 128,
            contextLength = 2048,
            supportedLanguages = "en,ar",
            supportedTasks = "summary",
            supportedAbis = android.os.Build.SUPPORTED_ABIS.joinToString(","),
            supportsGpu = true,
            licenseName = "Apache-2.0",
            licenseTerms = "Free",
            sha256 = "",
            localPath = dummyLiteFile.absolutePath,
            isInstalled = true,
            isDefault = true
        )
        db.aiDao().upsertModel(liteModel)

        val router = AiTaskRouter(aiRepo, inspector)
        val decision = router.routeTask(AiTaskComplexity.DEEP_CONTRACT_ANALYSIS)
        assertNotNull(decision)
        assertTrue(decision is RouterDecision.Selected)
        val selected = decision as RouterDecision.Selected
        assertEquals("test_lite", selected.model.id)
        assertTrue(selected.isFallback)
    }

    @Test
    fun `main activity composes MamoAppRoot with ActivityResultRegistryOwner intact`() {
        composeRule.waitForIdle()
        assertNotNull(composeRule.activity)
    }

    @Test
    fun `id card compositor combines front and back onto single A4 page`() {
        val front = Bitmap.createBitmap(400, 260, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawColor(Color.CYAN)
        }
        val back = Bitmap.createBitmap(400, 260, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawColor(Color.LTGRAY)
        }
        val stacked = IdCardCompositor.composeFrontAndBack(
            frontRaw = front,
            backRaw = back,
            layoutStyle = IdCardLayoutStyle.VERTICAL_STACKED,
            showCutGuides = true,
            frontLabel = "Front",
            backLabel = "Back"
        )
        assertEquals(1654, stacked.width)
        assertEquals(2339, stacked.height)
        stacked.recycle()

        val sideBySide = IdCardCompositor.composeFrontAndBack(
            frontRaw = front,
            backRaw = back,
            layoutStyle = IdCardLayoutStyle.SIDE_BY_SIDE,
            showCutGuides = false
        )
        assertEquals(2339, sideBySide.width)
        assertEquals(1654, sideBySide.height)
        sideBySide.recycle()
        front.recycle()
        back.recycle()
    }

    @Test
    fun `book spread splits into two pages and filters work`() {
        val spread = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        Canvas(spread).drawColor(Color.WHITE)
        val (first, second) = PerspectiveCorrector.splitBookSpread(spread, isRtlBook = true)
        assertTrue(first.width in 270..300)
        assertTrue(second.width in 270..300)
        first.recycle()
        second.recycle()

        val filtered = DocumentFilters.applyFilterWithAdjustments(
            source = spread,
            mode = ScanFilterMode.SUPER_CLEAR,
            brightness = 0.05f,
            contrast = 1.1f,
            sharpness = 0.3f
        )
        assertEquals(spread.width, filtered.width)
        val detection = EdgeDetector.detectDocumentQuadWithConfidence(spread)
        assertEquals(4, detection.quad.asList().size)
        filtered.recycle()
        spread.recycle()
    }

    @Test
    fun `styled pdf generator builds multi-up and template styled pdfs`() = runBlocking {
        val images = (1..4).map { createSampleJpeg("sheet_$it.jpg", Color.BLUE) }
        val generator = StyledPdfGenerator(context)

        val outTwoUp = File(storageManager.tempDir, "styled_2up.pdf")
        generator.generateStyledPdfFromImages(
            imageFiles = images,
            config = PrintPaperConfig(
                paperSize = PaperSizePreset.LETTER,
                marginPreset = MarginPreset.STANDARD,
                template = PaperDesignTemplate.EXECUTIVE_DOUBLE_FRAME,
                multiUp = MultiUpLayout.TWO_UP,
                headerText = "MAMO أوراقي Official",
                footerText = "Confidential",
                showPageNumbers = true,
                showDateStamp = true
            ),
            destFile = outTwoUp
        ).getOrThrow()

        PDDocument.load(outTwoUp).use { doc ->
            assertEquals(2, doc.numberOfPages) // 4 images / 2-up = 2 sheets
        }

        val outFourUp = File(storageManager.tempDir, "styled_4up.pdf")
        generator.generateStyledPdfFromImages(
            imageFiles = images,
            config = PrintPaperConfig(
                paperSize = PaperSizePreset.A4,
                template = PaperDesignTemplate.LINED_NOTEBOOK,
                multiUp = MultiUpLayout.FOUR_UP
            ),
            destFile = outFourUp
        ).getOrThrow()

        PDDocument.load(outFourUp).use { doc ->
            assertEquals(1, doc.numberOfPages) // 4 images / 4-up = 1 sheet
        }
    }

    private fun createSampleJpeg(name: String, color: Int): File {
        val file = File(storageManager.tempDir, name)
        val bmp = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(color)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        return file
    }
}
