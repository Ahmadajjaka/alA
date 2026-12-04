package com.example.scanner.idcard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.scanner.crop.DocumentQuad
import com.example.scanner.crop.EdgeDetector
import com.example.scanner.crop.PerspectiveCorrector
import com.example.scanner.filters.DocumentFilters
import com.example.scanner.filters.ScanFilterMode
import kotlin.math.min
import kotlin.math.roundToInt

enum class IdCardLayoutStyle {
    VERTICAL_STACKED,
    SIDE_BY_SIDE,
    ACTUAL_CARD_SIZE,
    ENLARGED_READABLE
}

/**
 * Composites BOTH Front Side and Back Side of an ID card cleanly onto ONE single A4 page,
 * ready for saving as PDF, OCR indexing, or direct printing.
 */
object IdCardCompositor {

    // A4 at ~200 DPI (210mm x 297mm)
    private const val A4_WIDTH = 1654
    private const val A4_HEIGHT = 2339

    // ISO/IEC 7810 ID-1 physical card dimensions in pixels at 200 DPI (85.6mm x 53.98mm)
    private const val ISO_CARD_W_200DPI = 674f
    private const val ISO_CARD_H_200DPI = 425f

    fun composeFrontAndBack(
        frontRaw: Bitmap,
        backRaw: Bitmap,
        frontQuad: DocumentQuad? = null,
        backQuad: DocumentQuad? = null,
        filterMode: ScanFilterMode = ScanFilterMode.SHADOW_CLEAN,
        brightness: Float = 0f,
        contrast: Float = 1f,
        sharpness: Float = 0.2f,
        layoutStyle: IdCardLayoutStyle = IdCardLayoutStyle.VERTICAL_STACKED,
        showCutGuides: Boolean = true,
        frontLabel: String = "",
        backLabel: String = ""
    ): Bitmap {
        val processedFront = processCardSide(
            raw = frontRaw,
            quad = frontQuad ?: EdgeDetector.defaultIdCardQuad(),
            filterMode = filterMode,
            brightness = brightness,
            contrast = contrast,
            sharpness = sharpness
        )
        val processedBack = processCardSide(
            raw = backRaw,
            quad = backQuad ?: EdgeDetector.defaultIdCardQuad(),
            filterMode = filterMode,
            brightness = brightness,
            contrast = contrast,
            sharpness = sharpness
        )

        val isLandscapeSheet = layoutStyle == IdCardLayoutStyle.SIDE_BY_SIDE
        val sheetW = if (isLandscapeSheet) A4_HEIGHT else A4_WIDTH
        val sheetH = if (isLandscapeSheet) A4_WIDTH else A4_HEIGHT

        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.WHITE)

        val cardAspect = 85.6f / 53.98f

        val (frontRect, backRect) = when (layoutStyle) {
            IdCardLayoutStyle.VERTICAL_STACKED -> {
                val cardW = sheetW * 0.66f
                val cardH = cardW / cardAspect
                val gap = 110f
                val totalH = cardH * 2 + gap
                val topY = (sheetH - totalH) / 2f
                val leftX = (sheetW - cardW) / 2f
                RectF(leftX, topY, leftX + cardW, topY + cardH) to
                    RectF(leftX, topY + cardH + gap, leftX + cardW, topY + cardH * 2 + gap)
            }

            IdCardLayoutStyle.SIDE_BY_SIDE -> {
                val gap = 90f
                val cardW = (sheetW - 220f - gap) / 2f
                val cardH = cardW / cardAspect
                val leftX = (sheetW - (cardW * 2 + gap)) / 2f
                val topY = (sheetH - cardH) / 2f
                RectF(leftX, topY, leftX + cardW, topY + cardH) to
                    RectF(leftX + cardW + gap, topY, leftX + cardW * 2 + gap, topY + cardH)
            }

            IdCardLayoutStyle.ACTUAL_CARD_SIZE -> {
                val cardW = ISO_CARD_W_200DPI
                val cardH = ISO_CARD_H_200DPI
                val gap = 120f
                val totalH = cardH * 2 + gap
                val topY = (sheetH - totalH) / 2f
                val leftX = (sheetW - cardW) / 2f
                RectF(leftX, topY, leftX + cardW, topY + cardH) to
                    RectF(leftX, topY + cardH + gap, leftX + cardW, topY + cardH * 2 + gap)
            }

            IdCardLayoutStyle.ENLARGED_READABLE -> {
                val cardW = sheetW * 0.80f
                val cardH = cardW / cardAspect
                val gap = 96f
                val totalH = cardH * 2 + gap
                val topY = (sheetH - totalH) / 2f
                val leftX = (sheetW - cardW) / 2f
                RectF(leftX, topY, leftX + cardW, topY + cardH) to
                    RectF(leftX, topY + cardH + gap, leftX + cardW, topY + cardH * 2 + gap)
            }
        }

        drawCardInRect(canvas, processedFront, frontRect, frontLabel, showCutGuides)
        drawCardInRect(canvas, processedBack, backRect, backLabel, showCutGuides)

        processedFront.recycle()
        processedBack.recycle()
        return sheet
    }

    private fun processCardSide(
        raw: Bitmap,
        quad: DocumentQuad,
        filterMode: ScanFilterMode,
        brightness: Float,
        contrast: Float,
        sharpness: Float
    ): Bitmap {
        var working = PerspectiveCorrector.warpPerspective(raw, quad)
        // ID cards are horizontal by standard; if warped taller than wide, auto-orient horizontally
        if (working.height > working.width * 1.15f) {
            val rotated = PerspectiveCorrector.rotateBitmap(working, 90)
            if (rotated !== working) {
                working.recycle()
                working = rotated
            }
        }
        val filtered = DocumentFilters.applyFilterWithAdjustments(
            source = working,
            mode = filterMode,
            brightness = brightness,
            contrast = contrast,
            sharpness = sharpness
        )
        if (filtered !== working) {
            working.recycle()
            working = filtered
        }
        return working
    }

    private fun drawCardInRect(
        canvas: Canvas,
        cardBmp: Bitmap,
        targetRect: RectF,
        label: String,
        showCutGuides: Boolean
    ) {
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Fit card bitmap cleanly inside targetRect preserving aspect ratio
        val scale = min(targetRect.width() / cardBmp.width, targetRect.height() / cardBmp.height)
        val drawW = (cardBmp.width * scale).roundToInt().toFloat()
        val drawH = (cardBmp.height * scale).roundToInt().toFloat()
        val dx = targetRect.left + (targetRect.width() - drawW) / 2f
        val dy = targetRect.top + (targetRect.height() - drawH) / 2f
        val fitted = RectF(dx, dy, dx + drawW, dy + drawH)

        // Subtle card shadow/elevation frame
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(24, 16, 28, 50)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(fitted.left + 6f, fitted.top + 8f, fitted.right + 6f, fitted.bottom + 8f),
            16f,
            16f,
            shadowPaint
        )

        canvas.drawBitmap(cardBmp, null, fitted, imgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawRect(fitted, borderPaint)

        if (showCutGuides) {
            val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                style = Paint.Style.STROKE
                strokeWidth = 2f
                pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
            }
            val guideRect = RectF(
                fitted.left - 16f,
                fitted.top - 16f,
                fitted.right + 16f,
                fitted.bottom + 16f
            )
            canvas.drawRect(guideRect, guidePaint)
        }

        if (label.isNotBlank()) {
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(label, fitted.left, fitted.top - 24f, labelPaint)
        }
    }
}
