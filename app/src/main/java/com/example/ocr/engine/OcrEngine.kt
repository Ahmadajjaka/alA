package com.example.ocr.engine

import android.graphics.Bitmap
import java.io.File

enum class OcrLanguage(val tessCode: String) {
    ARABIC_AND_ENGLISH("ara+eng"),
    ARABIC_ONLY("ara"),
    ENGLISH_ONLY("eng")
}

data class OcrResult(
    val text: String,
    val languageCode: String,
    val confidence: Float,
    val pageTexts: List<String> = emptyList(),
    val containsRtl: Boolean = false
)

/**
 * Decoupled OCR engine abstraction allowing future swapping (e.g., Tesseract 5, PaddleOCR Mobile).
 */
interface OcrEngine {
    val engineName: String
    suspend fun isReady(): Boolean
    suspend fun extractFromBitmap(bitmap: Bitmap, language: OcrLanguage): Result<OcrResult>
    suspend fun extractFromImageFile(imageFile: File, language: OcrLanguage): Result<OcrResult>
    suspend fun extractFromPdfFile(pdfFile: File, language: OcrLanguage, maxPages: Int = 50): Result<OcrResult>
}
