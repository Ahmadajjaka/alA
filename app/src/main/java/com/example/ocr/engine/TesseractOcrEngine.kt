package com.example.ocr.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.ocr.languages.OcrLanguageManager
import com.example.ocr.processing.ImageOcrPreprocessor
import com.example.utils.ArabicNormalizer
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Real offline OCR engine powered by Tesseract 5 (Tesseract4Android) with bundled Arabic + English LSTM data.
 */
class TesseractOcrEngine(
    private val languageManager: OcrLanguageManager
) : OcrEngine {

    override val engineName: String = "Tesseract 5 LSTM (Offline)"
    private val tessMutex = Mutex()

    override suspend fun isReady(): Boolean = withContext(Dispatchers.IO) {
        languageManager.ensureBundledLanguagesReady()
        languageManager.areLanguagesInstalled()
    }

    override suspend fun extractFromBitmap(
        bitmap: Bitmap,
        language: OcrLanguage
    ): Result<OcrResult> = withContext(Dispatchers.IO) {
        tessMutex.withLock {
            runCatching {
                val rootDir = languageManager.ensureBundledLanguagesReady()
                val preprocessed = ImageOcrPreprocessor.prepareForOcr(bitmap)
                val api = TessBaseAPI()
                try {
                    val ok = api.init(rootDir.absolutePath, language.tessCode, TessBaseAPI.OEM_LSTM_ONLY)
                    check(ok) { "Tesseract failed to initialize for ${language.tessCode}" }
                    api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                    api.setImage(preprocessed)
                    val text = api.utF8Text?.trim().orEmpty()
                    val conf = (api.meanConfidence() / 100f).coerceIn(0f, 1f)
                    OcrResult(
                        text = text,
                        languageCode = language.tessCode,
                        confidence = conf,
                        pageTexts = listOf(text),
                        containsRtl = ArabicNormalizer.containsArabic(text)
                    )
                } finally {
                    runCatching { api.recycle() }
                    if (preprocessed != bitmap) preprocessed.recycle()
                }
            }
        }
    }

    override suspend fun extractFromImageFile(
        imageFile: File,
        language: OcrLanguage
    ): Result<OcrResult> = withContext(Dispatchers.IO) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, opts)
                ?: error("Unable to decode image for OCR: ${imageFile.name}")
            try {
                extractFromBitmap(bitmap, language).getOrThrow()
            } finally {
                bitmap.recycle()
            }
        }
    }

    override suspend fun extractFromPdfFile(
        pdfFile: File,
        language: OcrLanguage,
        maxPages: Int
    ): Result<OcrResult> = withContext(Dispatchers.IO) {
        tessMutex.withLock {
            runCatching {
                val rootDir = languageManager.ensureBundledLanguagesReady()
                val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val pageTexts = mutableListOf<String>()
                var confidenceSum = 0f

                val api = TessBaseAPI()
                try {
                    val ok = api.init(rootDir.absolutePath, language.tessCode, TessBaseAPI.OEM_LSTM_ONLY)
                    check(ok) { "Tesseract failed to initialize for ${language.tessCode}" }
                    api.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO

                    val total = minOf(renderer.pageCount, maxPages)
                    for (index in 0 until total) {
                        renderer.openPage(index).use { page ->
                            val renderW = (page.width * 2).coerceIn(800, 2200)
                            val renderH = (page.height * 2).coerceIn(800, 3000)
                            val pageBmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                            Canvas(pageBmp).drawColor(Color.WHITE)
                            page.render(pageBmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val pre = ImageOcrPreprocessor.prepareForOcr(pageBmp)
                            pageBmp.recycle()

                            api.setImage(pre)
                            val pageText = api.utF8Text?.trim().orEmpty()
                            confidenceSum += (api.meanConfidence() / 100f).coerceIn(0f, 1f)
                            pre.recycle()
                            if (pageText.isNotBlank()) {
                                pageTexts.add(pageText)
                            }
                        }
                    }

                    val combined = pageTexts.joinToString("\n\n--- Page ---\n\n")
                    OcrResult(
                        text = combined,
                        languageCode = language.tessCode,
                        confidence = if (total > 0) confidenceSum / total else 0f,
                        pageTexts = pageTexts,
                        containsRtl = ArabicNormalizer.containsArabic(combined)
                    )
                } finally {
                    runCatching { api.recycle() }
                    runCatching { renderer.close() }
                    runCatching { pfd.close() }
                }
            }
        }
    }
}
