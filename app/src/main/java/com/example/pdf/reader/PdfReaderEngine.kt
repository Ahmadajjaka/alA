package com.example.pdf.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.utils.ArabicNormalizer
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfSearchHit(
    val pageNumber: Int, // 1-based
    val snippet: String
)

class PdfReaderEngine {

    suspend fun getPageCount(pdfFile: File): Int = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            }
        }.getOrDefault(0)
    }

    suspend fun renderPage(
        pdfFile: File,
        pageIndex: Int,
        targetWidthPx: Int = 1400
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    require(pageIndex in 0 until renderer.pageCount) {
                        "Page index $pageIndex out of bounds (0..${renderer.pageCount - 1})"
                    }
                    renderer.openPage(pageIndex).use { page ->
                        val ratio = page.height.toFloat() / page.width.coerceAtLeast(1)
                        val width = targetWidthPx.coerceIn(200, 2600)
                        val height = (width * ratio).toInt().coerceIn(200, 3600)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        }
    }

    suspend fun renderThumbnail(pdfFile: File, pageIndex: Int): Bitmap? =
        renderPage(pdfFile, pageIndex, targetWidthPx = 280).getOrNull()

    suspend fun extractTextAllPages(pdfFile: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(pdfFile).use { doc ->
                val stripper = PDFTextStripper()
                stripper.getText(doc).trim()
            }
        }
    }

    suspend fun searchTextInPdf(pdfFile: File, query: String): Result<List<PdfSearchHit>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalizedQuery = ArabicNormalizer.normalizeForSearch(query)
                if (normalizedQuery.isBlank()) return@runCatching emptyList()
                val hits = mutableListOf<PdfSearchHit>()
                PDDocument.load(pdfFile).use { doc ->
                    val stripper = PDFTextStripper()
                    for (page in 1..doc.numberOfPages) {
                        stripper.startPage = page
                        stripper.endPage = page
                        val raw = stripper.getText(doc).orEmpty()
                        val normalizedPage = ArabicNormalizer.normalizeForSearch(raw)
                        val idx = normalizedPage.indexOf(normalizedQuery)
                        if (idx >= 0) {
                            val start = (idx - 30).coerceAtLeast(0)
                            val end = (idx + normalizedQuery.length + 50).coerceAtMost(raw.length)
                            val snippet = raw.substring(start, end).replace("\n", " ").trim()
                            hits.add(PdfSearchHit(pageNumber = page, snippet = snippet))
                        }
                    }
                }
                hits
            }
        }
}
