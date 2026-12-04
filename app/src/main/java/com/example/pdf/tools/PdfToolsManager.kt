package com.example.pdf.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Real offline PDF Editor & Tools engine powered by PdfBox-Android + Android Canvas/StaticLayout
 * for flawless Arabic & English text, watermark, and signature rendering.
 * Every operation uses atomic temp files and verifies output before committing.
 */
class PdfToolsManager(private val context: Context) {

    suspend fun mergePdfs(sources: List<File>, destFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(sources.size >= 2) { "Select at least 2 PDF files to merge" }
                executeAtomicPdfWrite(destFile) { outDoc, tmp ->
                    val opened = mutableListOf<PDDocument>()
                    try {
                        for (src in sources) {
                            val srcDoc = PDDocument.load(src)
                            opened.add(srcDoc)
                            for (page in srcDoc.pages) {
                                outDoc.importPage(page)
                            }
                        }
                        outDoc.save(tmp)
                    } finally {
                        opened.forEach { d -> runCatching { d.close() } }
                    }
                }
            }
        }

    suspend fun splitPdf(
        source: File,
        outputDir: File,
        baseName: String,
        pagesPerChunk: Int = 1
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            outputDir.mkdirs()
            val produced = mutableListOf<File>()
            PDDocument.load(source).use { srcDoc ->
                val total = srcDoc.numberOfPages
                val step = pagesPerChunk.coerceAtLeast(1)
                var start = 0
                var part = 1
                while (start < total) {
                    val end = minOf(start + step, total)
                    val outFile = File(outputDir, "${baseName}_part$part.pdf")
                    val committed = executeAtomicPdfWrite(outFile) { outDoc, tmp ->
                        for (i in start until end) {
                            outDoc.importPage(srcDoc.getPage(i))
                        }
                        outDoc.save(tmp)
                    }
                    produced.add(committed)
                    start = end
                    part++
                }
            }
            produced
        }
    }

    suspend fun extractPages(
        source: File,
        pageNumbersOneBased: List<Int>,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(pageNumbersOneBased.isNotEmpty()) { "Select at least 1 page" }
            PDDocument.load(source).use { srcDoc ->
                executeAtomicPdfWrite(destFile) { outDoc, tmp ->
                    for (num in pageNumbersOneBased) {
                        val idx = num - 1
                        if (idx in 0 until srcDoc.numberOfPages) {
                            outDoc.importPage(srcDoc.getPage(idx))
                        }
                    }
                    check(outDoc.numberOfPages > 0) { "No valid pages selected" }
                    outDoc.save(tmp)
                }
            }
        }
    }

    suspend fun deletePages(
        source: File,
        pagesToDeleteOneBased: Set<Int>,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(source).use { srcDoc ->
                val remaining = (1..srcDoc.numberOfPages).filterNot { it in pagesToDeleteOneBased }
                require(remaining.isNotEmpty()) { "Cannot delete all pages from a PDF" }
                executeAtomicPdfWrite(destFile) { outDoc, tmp ->
                    for (num in remaining) {
                        outDoc.importPage(srcDoc.getPage(num - 1))
                    }
                    outDoc.save(tmp)
                }
            }
        }
    }

    suspend fun rotatePages(
        source: File,
        pageNumbersOneBased: Set<Int>,
        deltaDegrees: Int,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(source).use { doc ->
                for (num in pageNumbersOneBased) {
                    val idx = num - 1
                    if (idx in 0 until doc.numberOfPages) {
                        val page = doc.getPage(idx)
                        val newRot = ((page.rotation + deltaDegrees) % 360 + 360) % 360
                        page.rotation = newRot
                    }
                }
                saveDocAtomically(doc, destFile)
            }
        }
    }

    suspend fun reorderPages(
        source: File,
        newOrderOneBased: List<Int>,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(source).use { srcDoc ->
                executeAtomicPdfWrite(destFile) { outDoc, tmp ->
                    for (num in newOrderOneBased) {
                        val idx = num - 1
                        if (idx in 0 until srcDoc.numberOfPages) {
                            outDoc.importPage(srcDoc.getPage(idx))
                        }
                    }
                    check(outDoc.numberOfPages > 0) { "Invalid page order" }
                    outDoc.save(tmp)
                }
            }
        }
    }

    suspend fun addImageOverlay(
        source: File,
        targetPageOneBased: Int,
        overlayBitmap: Bitmap,
        normalizedX: Float,
        normalizedY: Float,
        normalizedWidth: Float,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(source).use { doc ->
                val idx = (targetPageOneBased - 1).coerceIn(0, doc.numberOfPages - 1)
                val page = doc.getPage(idx)
                val box = page.mediaBox
                val pdImg = LosslessFactory.createFromImage(doc, overlayBitmap)
                val drawW = box.width * normalizedWidth.coerceIn(0.08f, 0.9f)
                val aspect = overlayBitmap.height.toFloat() / overlayBitmap.width.coerceAtLeast(1)
                val drawH = drawW * aspect
                val x = (box.width * normalizedX).coerceIn(0f, box.width - drawW)
                val y = (box.height * (1f - normalizedY) - drawH).coerceIn(0f, box.height - drawH)

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    cs.drawImage(pdImg, x, y, drawW, drawH)
                }
                saveDocAtomically(doc, destFile)
            }
        }
    }

    suspend fun addTextOverlay(
        source: File,
        targetPageOneBased: Int,
        text: String,
        colorArgb: Int = Color.parseColor("#101C32"),
        normalizedX: Float = 0.1f,
        normalizedY: Float = 0.2f,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(text.isNotBlank()) { "Text cannot be empty" }
            val textBmp = renderTextToBitmap(text, colorArgb, maxWidthPx = 800, textSizePx = 38f)
            try {
                addImageOverlay(
                    source = source,
                    targetPageOneBased = targetPageOneBased,
                    overlayBitmap = textBmp,
                    normalizedX = normalizedX,
                    normalizedY = normalizedY,
                    normalizedWidth = 0.55f,
                    destFile = destFile
                ).getOrThrow()
            } finally {
                textBmp.recycle()
            }
        }
    }

    suspend fun addDrawnSignature(
        source: File,
        targetPageOneBased: Int,
        strokes: List<List<Pair<Float, Float>>>,
        canvasWidth: Float,
        canvasHeight: Float,
        inkColor: Int = Color.parseColor("#101C32"),
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(strokes.any { it.isNotEmpty() }) { "Draw a signature first" }
            val sigBmp = renderSignatureBitmap(strokes, canvasWidth, canvasHeight, inkColor)
            try {
                addImageOverlay(
                    source = source,
                    targetPageOneBased = targetPageOneBased,
                    overlayBitmap = sigBmp,
                    normalizedX = 0.58f,
                    normalizedY = 0.78f,
                    normalizedWidth = 0.34f,
                    destFile = destFile
                ).getOrThrow()
            } finally {
                sigBmp.recycle()
            }
        }
    }

    suspend fun addWatermark(
        source: File,
        watermarkText: String,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(watermarkText.isNotBlank()) { "Watermark text cannot be empty" }
            val wmBmp = renderDiagonalWatermarkBitmap(watermarkText)
            try {
                PDDocument.load(source).use { doc ->
                    val pdImg = LosslessFactory.createFromImage(doc, wmBmp)
                    for (page in doc.pages) {
                        val box = page.mediaBox
                        val drawW = box.width * 0.72f
                        val drawH = drawW * (wmBmp.height.toFloat() / wmBmp.width.coerceAtLeast(1))
                        val x = (box.width - drawW) / 2f
                        val y = (box.height - drawH) / 2f
                        PDPageContentStream(
                            doc,
                            page,
                            PDPageContentStream.AppendMode.APPEND,
                            true,
                            true
                        ).use { cs ->
                            cs.drawImage(pdImg, x, y, drawW, drawH)
                        }
                    }
                    saveDocAtomically(doc, destFile)
                }
            } finally {
                wmBmp.recycle()
            }
        }
    }

    suspend fun addPageNumbers(
        source: File,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(source).use { doc ->
                val total = doc.numberOfPages
                val font = PDType1Font.HELVETICA_BOLD
                for (i in 0 until total) {
                    val page = doc.getPage(i)
                    val box = page.mediaBox
                    val label = "${i + 1} / $total"
                    val fontSize = 11f
                    val textWidth = font.getStringWidth(label) / 1000f * fontSize
                    val x = (box.width - textWidth) / 2f
                    val y = 20f
                    PDPageContentStream(
                        doc,
                        page,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    ).use { cs ->
                        cs.beginText()
                        cs.setFont(font, fontSize)
                        cs.setNonStrokingColor(60, 75, 95)
                        cs.newLineAtOffset(x, y)
                        cs.showText(label)
                        cs.endText()
                    }
                }
                saveDocAtomically(doc, destFile)
            }
        }
    }

    suspend fun compressPdf(
        source: File,
        destFile: File,
        jpegQuality: Float = 0.68f
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            try {
                executeAtomicPdfWrite(destFile) { outDoc, tmp ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val targetW = (page.width * 1.6f).toInt().coerceIn(720, 1450)
                            val targetH = (page.height * 1.6f).toInt().coerceIn(900, 2000)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                            val pdPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                            outDoc.addPage(pdPage)
                            val pdImg = JPEGFactory.createFromImage(outDoc, bmp, jpegQuality)
                            bmp.recycle()
                            PDPageContentStream(outDoc, pdPage).use { cs ->
                                cs.drawImage(pdImg, 0f, 0f, pdPage.mediaBox.width, pdPage.mediaBox.height)
                            }
                        }
                    }
                    outDoc.save(tmp)
                }
            } finally {
                runCatching { renderer.close() }
                runCatching { pfd.close() }
            }
        }
    }

    private fun renderTextToBitmap(
        text: String,
        colorArgb: Int,
        maxWidthPx: Int,
        textSizePx: Float
    ): Bitmap {
        val typeface = runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_arabic) }.getOrNull()
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = textSizePx
            this.typeface = typeface
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidthPx)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        val bmp = Bitmap.createBitmap(
            layout.width.coerceAtLeast(10),
            layout.height.coerceAtLeast(10),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        layout.draw(canvas)
        return bmp
    }

    private fun renderDiagonalWatermarkBitmap(text: String): Bitmap {
        val typeface = runCatching { ResourcesCompat.getFont(context, R.font.cairo) }.getOrNull()
        val w = 900
        val h = 900
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(68, 23, 41, 69)
            textSize = 72f
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        canvas.save()
        canvas.rotate(-35f, w / 2f, h / 2f)
        canvas.drawText(text, w / 2f, h / 2f, paint)
        canvas.restore()
        return bmp
    }

    private fun renderSignatureBitmap(
        strokes: List<List<Pair<Float, Float>>>,
        canvasW: Float,
        canvasH: Float,
        inkColor: Int
    ): Bitmap {
        val outW = 640
        val outH = 280
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val sx = outW / canvasW.coerceAtLeast(1f)
        val sy = outH / canvasH.coerceAtLeast(1f)
        for (stroke in strokes) {
            if (stroke.isEmpty()) continue
            val path = Path()
            path.moveTo(stroke.first().first * sx, stroke.first().second * sy)
            for (i in 1 until stroke.size) {
                path.lineTo(stroke[i].first * sx, stroke[i].second * sy)
            }
            canvas.drawPath(path, paint)
        }
        return bmp
    }

    private fun saveDocAtomically(doc: PDDocument, destFile: File): File {
        destFile.parentFile?.mkdirs()
        val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
        if (tmp.exists()) tmp.delete()
        doc.save(tmp)
        PDDocument.load(tmp).use { verify ->
            check(verify.numberOfPages > 0) { "Saved PDF has zero pages" }
        }
        if (destFile.exists()) destFile.delete()
        check(tmp.renameTo(destFile)) { "Atomic PDF replace failed" }
        return destFile
    }

    private inline fun executeAtomicPdfWrite(
        destFile: File,
        block: (PDDocument, File) -> Unit
    ): File {
        destFile.parentFile?.mkdirs()
        val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
        if (tmp.exists()) tmp.delete()
        PDDocument().use { outDoc ->
            block(outDoc, tmp)
        }
        PDDocument.load(tmp).use { verify ->
            check(verify.numberOfPages > 0) { "Resulting PDF is empty" }
        }
        if (destFile.exists()) destFile.delete()
        check(tmp.renameTo(destFile)) { "Atomic commit failed" }
        return destFile
    }
}
