package com.example.pdf.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generates publication-grade styled PDFs with global paper sizes, custom margins,
 * 8 decorative stationery & border templates, 1-up/2-up/4-up packing, and Arabic/English
 * StaticLayout headers, footers, page numbers, and date stamps.
 */
class StyledPdfGenerator(private val context: Context) {

    suspend fun generateStyledPdfFromImages(
        imageFiles: List<File>,
        config: PrintPaperConfig,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageFiles.isNotEmpty()) { "At least 1 image is required" }
            val sources = imageFiles.mapNotNull { decodeScaledBitmap(it, 1600) }
            try {
                require(sources.isNotEmpty()) { "No readable images found" }
                buildStyledPdfInternal(sources, config, destFile)
            } finally {
                sources.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    suspend fun generateStyledPdfFromPdf(
        sourcePdf: File,
        config: PrintPaperConfig,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val renderedPages = renderPdfPages(sourcePdf, maxPages = 60, targetWidth = 1400)
            try {
                require(renderedPages.isNotEmpty()) { "PDF has no readable pages" }
                buildStyledPdfInternal(renderedPages, config, destFile)
            } finally {
                renderedPages.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    suspend fun renderFirstSheetPreview(
        sourceImages: List<File>,
        sourcePdf: File?,
        config: PrintPaperConfig
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val takeCount = config.multiUp.pagesPerSheet
            val bitmaps: List<Bitmap> = if (sourceImages.isNotEmpty()) {
                sourceImages.take(takeCount).mapNotNull { decodeScaledBitmap(it, 900) }
            } else if (sourcePdf != null) {
                renderPdfPages(sourcePdf, maxPages = takeCount, targetWidth = 900)
            } else {
                emptyList()
            }
            if (bitmaps.isEmpty()) return@runCatching null

            try {
                val (sheetW, sheetH) = resolveSheetDimensionsPt(bitmaps.first(), config)
                val scale = 720f / sheetW.coerceAtLeast(1f)
                val outW = (sheetW * scale).toInt().coerceIn(300, 1080)
                val outH = (sheetH * scale).toInt().coerceIn(300, 1440)
                val sheetBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(sheetBmp)
                canvas.drawColor(Color.WHITE)
                canvas.scale(scale, scale)

                drawDecorationsOnCanvas(canvas, sheetW, sheetH, config)
                val contentArea = computeContentRect(sheetW, sheetH, config)
                drawCellsOnCanvas(canvas, bitmaps, contentArea, config)
                drawHeaderFooterOnCanvas(canvas, sheetW, sheetH, config, sheetIndex = 0, totalSheets = 1)
                sheetBmp
            } finally {
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            }
        }.getOrNull()
    }

    private fun buildStyledPdfInternal(
        sourceBitmaps: List<Bitmap>,
        config: PrintPaperConfig,
        destFile: File
    ): File {
        destFile.parentFile?.mkdirs()
        val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
        if (tmp.exists()) tmp.delete()

        val perSheet = config.multiUp.pagesPerSheet
        val chunks = sourceBitmaps.chunked(perSheet)
        val totalSheets = chunks.size

        PDDocument().use { doc ->
            chunks.forEachIndexed { sheetIdx, group ->
                val (sheetW, sheetH) = resolveSheetDimensionsPt(group.first(), config)
                val page = PDPage(PDRectangle(sheetW, sheetH))
                doc.addPage(page)

                PDPageContentStream(doc, page).use { cs ->
                    // Solid white paper base
                    cs.setNonStrokingColor(255, 255, 255)
                    cs.addRect(0f, 0f, sheetW, sheetH)
                    cs.fill()

                    drawTemplateVectorsPdf(cs, sheetW, sheetH, config)

                    val contentArea = computeContentRect(sheetW, sheetH, config)
                    val rects = computeMultiUpRects(contentArea, sheetW >= sheetH, config.multiUp)

                    group.forEachIndexed { cellIdx, bmp ->
                        if (cellIdx < rects.size) {
                            val cell = rects[cellIdx]
                            val pdImg = JPEGFactory.createFromImage(doc, bmp, 0.90f)
                            val scale = min(cell.width / bmp.width.coerceAtLeast(1), cell.height / bmp.height.coerceAtLeast(1))
                            val drawW = bmp.width * scale
                            val drawH = bmp.height * scale
                            val drawX = cell.left + (cell.width - drawW) / 2f
                            // PDF coordinate origin is bottom-left
                            val drawY = sheetH - (cell.top + (cell.height + drawH) / 2f)
                            cs.drawImage(pdImg, drawX, drawY, drawW, drawH)
                        }
                    }

                    // Draw header/footer/page numbers/date stamp using Arabic-safe bitmap overlay
                    val hasTextBand = config.headerText.isNotBlank() ||
                        config.footerText.isNotBlank() ||
                        config.showPageNumbers ||
                        config.showDateStamp ||
                        config.template == PaperDesignTemplate.CLASSIC_LETTERHEAD

                    if (hasTextBand) {
                        val headerOverlay = renderHeaderFooterStripBitmap(
                            sheetW = sheetW,
                            config = config,
                            sheetIndex = sheetIdx,
                            totalSheets = totalSheets,
                            isHeader = true
                        )
                        if (headerOverlay != null) {
                            val pdHeader = LosslessFactory.createFromImage(doc, headerOverlay)
                            val overlayH = headerOverlay.height.toFloat() * (sheetW / headerOverlay.width.toFloat())
                            cs.drawImage(pdHeader, 0f, sheetH - overlayH, sheetW, overlayH)
                            headerOverlay.recycle()
                        }

                        val footerOverlay = renderHeaderFooterStripBitmap(
                            sheetW = sheetW,
                            config = config,
                            sheetIndex = sheetIdx,
                            totalSheets = totalSheets,
                            isHeader = false
                        )
                        if (footerOverlay != null) {
                            val pdFooter = LosslessFactory.createFromImage(doc, footerOverlay)
                            val overlayH = footerOverlay.height.toFloat() * (sheetW / footerOverlay.width.toFloat())
                            cs.drawImage(pdFooter, 0f, 0f, sheetW, overlayH)
                            footerOverlay.recycle()
                        }
                    }
                }
            }
            doc.save(tmp)
        }

        PDDocument.load(tmp).use { verify ->
            check(verify.numberOfPages > 0) { "Generated PDF is empty" }
        }
        if (destFile.exists()) destFile.delete()
        check(tmp.renameTo(destFile)) { "Atomic PDF save failed" }
        return destFile
    }

    private fun resolveSheetDimensionsPt(firstBmp: Bitmap, config: PrintPaperConfig): Pair<Float, Float> {
        val (baseW, baseH) = if (config.paperSize == PaperSizePreset.AUTO) {
            val isLandscapeBmp = firstBmp.width > firstBmp.height
            if (isLandscapeBmp) 842f to 595f else 595f to 842f
        } else {
            config.paperSize.widthPt to config.paperSize.heightPt
        }

        return when (config.orientation) {
            PaperOrientation.AUTO -> {
                if (config.paperSize != PaperSizePreset.AUTO && config.paperSize != PaperSizePreset.RECEIPT) {
                    val isLandscape = firstBmp.width > firstBmp.height * 1.1f && config.multiUp != MultiUpLayout.TWO_UP
                    if (isLandscape) baseH to baseW else baseW to baseH
                } else {
                    baseW to baseH
                }
            }
            PaperOrientation.PORTRAIT -> minOf(baseW, baseH) to maxOf(baseW, baseH)
            PaperOrientation.LANDSCAPE -> maxOf(baseW, baseH) to minOf(baseW, baseH)
        }
    }

    private data class RectPt(val left: Float, val top: Float, val width: Float, val height: Float)

    private fun computeContentRect(sheetW: Float, sheetH: Float, config: PrintPaperConfig): RectPt {
        val m = config.marginPreset.marginPt.coerceAtMost(sheetW * 0.16f)
        val hasHeader = config.headerText.isNotBlank() ||
            config.template == PaperDesignTemplate.CLASSIC_LETTERHEAD ||
            config.template == PaperDesignTemplate.MINIMAL_ACCENT_HEADER
        val hasFooter = config.footerText.isNotBlank() || config.showPageNumbers || config.showDateStamp

        val topExtra = if (hasHeader) 36f else 0f
        val bottomExtra = if (hasFooter) 30f else 0f
        val extraInset = when (config.template) {
            PaperDesignTemplate.EXECUTIVE_DOUBLE_FRAME, PaperDesignTemplate.OFFICIAL_BORDER -> 12f
            else -> 0f
        }
        val left = (m + extraInset).coerceAtMost(sheetW * 0.25f)
        val top = (m + topExtra + extraInset).coerceAtMost(sheetH * 0.35f)
        val w = (sheetW - 2f * left).coerceAtLeast(40f)
        val h = (sheetH - top - (m + bottomExtra + extraInset)).coerceAtLeast(40f)
        return RectPt(left, top, w, h)
    }

    private fun computeMultiUpRects(
        area: RectPt,
        isLandscapeSheet: Boolean,
        multiUp: MultiUpLayout
    ): List<RectPt> {
        val gap = 14f
        return when (multiUp) {
            MultiUpLayout.ONE_UP -> listOf(area)
            MultiUpLayout.TWO_UP -> {
                if (isLandscapeSheet) {
                    val cellW = (area.width - gap) / 2f
                    listOf(
                        RectPt(area.left, area.top, cellW, area.height),
                        RectPt(area.left + cellW + gap, area.top, cellW, area.height)
                    )
                } else {
                    val cellH = (area.height - gap) / 2f
                    listOf(
                        RectPt(area.left, area.top, area.width, cellH),
                        RectPt(area.left, area.top + cellH + gap, area.width, cellH)
                    )
                }
            }
            MultiUpLayout.FOUR_UP -> {
                val cellW = (area.width - gap) / 2f
                val cellH = (area.height - gap) / 2f
                listOf(
                    RectPt(area.left, area.top, cellW, cellH),
                    RectPt(area.left + cellW + gap, area.top, cellW, cellH),
                    RectPt(area.left, area.top + cellH + gap, cellW, cellH),
                    RectPt(area.left + cellW + gap, area.top + cellH + gap, cellW, cellH)
                )
            }
        }
    }

    private fun drawTemplateVectorsPdf(
        cs: PDPageContentStream,
        sheetW: Float,
        sheetH: Float,
        config: PrintPaperConfig
    ) {
        val r = Color.red(config.accentColorArgb)
        val g = Color.green(config.accentColorArgb)
        val b = Color.blue(config.accentColorArgb)

        when (config.template) {
            PaperDesignTemplate.PLAIN_CLEAN -> Unit
            PaperDesignTemplate.CLASSIC_LETTERHEAD -> {
                cs.setNonStrokingColor(r, g, b)
                cs.addRect(0f, sheetH - 12f, sheetW, 12f)
                cs.fill()
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(1.2f)
                cs.moveTo(24f, sheetH - 52f)
                cs.lineTo(sheetW - 24f, sheetH - 52f)
                cs.stroke()
            }
            PaperDesignTemplate.EXECUTIVE_DOUBLE_FRAME -> {
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(2f)
                cs.addRect(18f, 18f, sheetW - 36f, sheetH - 36f)
                cs.stroke()
                cs.setLineWidth(0.75f)
                cs.addRect(23f, 23f, sheetW - 46f, sheetH - 46f)
                cs.stroke()
            }
            PaperDesignTemplate.MINIMAL_ACCENT_HEADER -> {
                cs.setNonStrokingColor(r, g, b)
                cs.addRect(24f, sheetH - 18f, sheetW - 48f, 5f)
                cs.fill()
            }
            PaperDesignTemplate.LINED_NOTEBOOK -> {
                cs.setStrokingColor(215, 224, 236)
                cs.setLineWidth(0.6f)
                var y = 40f
                while (y < sheetH - 40f) {
                    cs.moveTo(24f, y)
                    cs.lineTo(sheetW - 24f, y)
                    y += 22f
                }
                cs.stroke()
                cs.setStrokingColor(224, 122, 134)
                cs.setLineWidth(0.9f)
                cs.moveTo(46f, 24f)
                cs.lineTo(46f, sheetH - 24f)
                cs.stroke()
            }
            PaperDesignTemplate.DOTTED_GRID -> {
                cs.setNonStrokingColor(195, 206, 220)
                var y = 26f
                while (y < sheetH - 24f) {
                    var x = 26f
                    while (x < sheetW - 24f) {
                        cs.addRect(x, y, 1.3f, 1.3f)
                        x += 18f
                    }
                    y += 18f
                }
                cs.fill()
            }
            PaperDesignTemplate.CORNER_MARKS -> {
                val m = config.marginPreset.marginPt.coerceAtLeast(22f)
                val len = 14f
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(1.1f)
                // Top-left
                cs.moveTo(m - 4f, sheetH - m); cs.lineTo(m - 4f + len, sheetH - m)
                cs.moveTo(m, sheetH - m + 4f); cs.lineTo(m, sheetH - m + 4f - len)
                // Top-right
                cs.moveTo(sheetW - m + 4f, sheetH - m); cs.lineTo(sheetW - m + 4f - len, sheetH - m)
                cs.moveTo(sheetW - m, sheetH - m + 4f); cs.lineTo(sheetW - m, sheetH - m + 4f - len)
                // Bottom-left
                cs.moveTo(m - 4f, m); cs.lineTo(m - 4f + len, m)
                cs.moveTo(m, m - 4f); cs.lineTo(m, m - 4f + len)
                // Bottom-right
                cs.moveTo(sheetW - m + 4f, m); cs.lineTo(sheetW - m + 4f - len, m)
                cs.moveTo(sheetW - m, m - 4f); cs.lineTo(sheetW - m, m - 4f + len)
                cs.stroke()
            }
            PaperDesignTemplate.OFFICIAL_BORDER -> {
                cs.setStrokingColor(r, g, b)
                cs.setLineWidth(2.6f)
                cs.addRect(16f, 16f, sheetW - 32f, sheetH - 32f)
                cs.stroke()
                cs.setStrokingColor(100, 116, 139)
                cs.setLineWidth(0.8f)
                cs.addRect(22f, 22f, sheetW - 44f, sheetH - 44f)
                cs.stroke()
            }
        }
    }

    private fun renderHeaderFooterStripBitmap(
        sheetW: Float,
        config: PrintPaperConfig,
        sheetIndex: Int,
        totalSheets: Int,
        isHeader: Boolean
    ): Bitmap? {
        val dateText = if (config.showDateStamp) {
            SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())
        } else ""

        if (isHeader) {
            val leftText = config.headerText.trim()
            if (leftText.isBlank() && config.template != PaperDesignTemplate.CLASSIC_LETTERHEAD) return null
            val bmpW = (sheetW * 2f).toInt().coerceAtLeast(300)
            val bmpH = 92
            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val text = leftText.ifBlank { "MAMO DOCUMENTS" }
            drawBidiText(
                canvas = canvas,
                text = text,
                x = 56f,
                y = 32f,
                maxWidth = bmpW - 112,
                colorArgb = config.accentColorArgb,
                textSizePx = 24f,
                bold = true
            )
            return bmp
        } else {
            val parts = buildList {
                if (config.footerText.isNotBlank()) add(config.footerText.trim())
                if (dateText.isNotBlank()) add(dateText)
                if (config.showPageNumbers) add("${sheetIndex + 1} / $totalSheets")
            }
            if (parts.isEmpty()) return null
            val line = parts.joinToString("   •   ")
            val bmpW = (sheetW * 2f).toInt().coerceAtLeast(300)
            val bmpH = 68
            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawBidiText(
                canvas = canvas,
                text = line,
                x = 56f,
                y = 18f,
                maxWidth = bmpW - 112,
                colorArgb = Color.parseColor("#475569"),
                textSizePx = 20f,
                bold = false,
                alignCenter = true
            )
            return bmp
        }
    }

    private fun drawDecorationsOnCanvas(
        canvas: Canvas,
        sheetW: Float,
        sheetH: Float,
        config: PrintPaperConfig
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = config.accentColorArgb }
        when (config.template) {
            PaperDesignTemplate.PLAIN_CLEAN -> Unit
            PaperDesignTemplate.CLASSIC_LETTERHEAD -> {
                p.style = Paint.Style.FILL
                canvas.drawRect(0f, 0f, sheetW, 12f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.2f
                canvas.drawLine(24f, 52f, sheetW - 24f, 52f, p)
            }
            PaperDesignTemplate.EXECUTIVE_DOUBLE_FRAME -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2f
                canvas.drawRect(18f, 18f, sheetW - 18f, sheetH - 18f, p)
                p.strokeWidth = 0.75f
                canvas.drawRect(23f, 23f, sheetW - 23f, sheetH - 23f, p)
            }
            PaperDesignTemplate.MINIMAL_ACCENT_HEADER -> {
                p.style = Paint.Style.FILL
                canvas.drawRect(24f, 13f, sheetW - 24f, 18f, p)
            }
            PaperDesignTemplate.LINED_NOTEBOOK -> {
                val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(215, 224, 236)
                    strokeWidth = 0.7f
                }
                var y = 40f
                while (y < sheetH - 40f) {
                    canvas.drawLine(24f, y, sheetW - 24f, y, lineP)
                    y += 22f
                }
                val marginP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(224, 122, 134)
                    strokeWidth = 1f
                }
                canvas.drawLine(46f, 24f, 46f, sheetH - 24f, marginP)
            }
            PaperDesignTemplate.DOTTED_GRID -> {
                val dotP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(195, 206, 220)
                    style = Paint.Style.FILL
                }
                var y = 26f
                while (y < sheetH - 24f) {
                    var x = 26f
                    while (x < sheetW - 24f) {
                        canvas.drawCircle(x, y, 0.9f, dotP)
                        x += 18f
                    }
                    y += 18f
                }
            }
            PaperDesignTemplate.CORNER_MARKS -> {
                val m = config.marginPreset.marginPt.coerceAtLeast(22f)
                val len = 14f
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.2f
                canvas.drawLine(m - 4f, m, m - 4f + len, m, p)
                canvas.drawLine(m, m - 4f, m, m - 4f + len, p)
                canvas.drawLine(sheetW - m + 4f, m, sheetW - m + 4f - len, m, p)
                canvas.drawLine(sheetW - m, m - 4f, sheetW - m, m - 4f + len, p)
                canvas.drawLine(m - 4f, sheetH - m, m - 4f + len, sheetH - m, p)
                canvas.drawLine(m, sheetH - m + 4f, m, sheetH - m + 4f - len, p)
                canvas.drawLine(sheetW - m + 4f, sheetH - m, sheetW - m + 4f - len, sheetH - m, p)
                canvas.drawLine(sheetW - m, sheetH - m + 4f, sheetW - m, sheetH - m + 4f - len, p)
            }
            PaperDesignTemplate.OFFICIAL_BORDER -> {
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2.6f
                canvas.drawRect(16f, 16f, sheetW - 16f, sheetH - 16f, p)
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(100, 116, 139)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.9f
                }
                canvas.drawRect(22f, 22f, sheetW - 22f, sheetH - 22f, inner)
            }
        }
    }

    private fun drawCellsOnCanvas(
        canvas: Canvas,
        bitmaps: List<Bitmap>,
        area: RectPt,
        config: PrintPaperConfig
    ) {
        val rects = computeMultiUpRects(area, canvas.width >= canvas.height, config.multiUp)
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        bitmaps.forEachIndexed { idx, bmp ->
            if (idx < rects.size) {
                val cell = rects[idx]
                val s = min(cell.width / bmp.width.coerceAtLeast(1), cell.height / bmp.height.coerceAtLeast(1))
                val drawW = bmp.width * s
                val drawH = bmp.height * s
                val dx = cell.left + (cell.width - drawW) / 2f
                val dy = cell.top + (cell.height - drawH) / 2f
                val dst = android.graphics.RectF(dx, dy, dx + drawW, dy + drawH)
                canvas.drawBitmap(bmp, null, dst, imgPaint)
            }
        }
    }

    private fun drawHeaderFooterOnCanvas(
        canvas: Canvas,
        sheetW: Float,
        sheetH: Float,
        config: PrintPaperConfig,
        sheetIndex: Int,
        totalSheets: Int
    ) {
        val headerTxt = config.headerText.trim().ifBlank {
            if (config.template == PaperDesignTemplate.CLASSIC_LETTERHEAD) "MAMO DOCUMENTS" else ""
        }
        if (headerTxt.isNotBlank()) {
            drawBidiText(
                canvas = canvas,
                text = headerTxt,
                x = 28f,
                y = 20f,
                maxWidth = (sheetW - 56f).toInt().coerceAtLeast(80),
                colorArgb = config.accentColorArgb,
                textSizePx = 12f,
                bold = true
            )
        }
        val dateText = if (config.showDateStamp) {
            SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())
        } else ""
        val parts = buildList {
            if (config.footerText.isNotBlank()) add(config.footerText.trim())
            if (dateText.isNotBlank()) add(dateText)
            if (config.showPageNumbers) add("${sheetIndex + 1} / $totalSheets")
        }
        if (parts.isNotEmpty()) {
            drawBidiText(
                canvas = canvas,
                text = parts.joinToString("   •   "),
                x = 28f,
                y = sheetH - 26f,
                maxWidth = (sheetW - 56f).toInt().coerceAtLeast(80),
                colorArgb = Color.parseColor("#475569"),
                textSizePx = 10f,
                bold = false,
                alignCenter = true
            )
        }
    }

    private fun drawBidiText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Int,
        colorArgb: Int,
        textSizePx: Float,
        bold: Boolean,
        alignCenter: Boolean = false
    ) {
        val typeface = runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_arabic) }.getOrNull()
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            textSize = textSizePx
            this.typeface = typeface
            isFakeBoldText = bold
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(40))
            .setAlignment(if (alignCenter) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun decodeScaledBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun renderPdfPages(pdfFile: File, maxPages: Int, targetWidth: Int): List<Bitmap> {
        val list = mutableListOf<Bitmap>()
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        try {
            val count = min(renderer.pageCount, maxPages)
            for (i in 0 until count) {
                renderer.openPage(i).use { page ->
                    val aspect = page.height.toFloat() / page.width.coerceAtLeast(1)
                    val w = targetWidth.coerceIn(480, 1800)
                    val h = (w * aspect).toInt().coerceIn(320, 2500)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    list.add(bmp)
                }
            }
        } finally {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
        return list
    }
}
