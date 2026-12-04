package com.example.scanner.crop

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Performs true 4-point projective perspective transformation, rotation, and book spread spine splitting.
 */
object PerspectiveCorrector {

    fun warpPerspective(source: Bitmap, quad: DocumentQuad): Bitmap {
        val w = source.width.toFloat()
        val h = source.height.toFloat()

        val srcPoints = floatArrayOf(
            quad.topLeft.x * w, quad.topLeft.y * h,
            quad.topRight.x * w, quad.topRight.y * h,
            quad.bottomRight.x * w, quad.bottomRight.y * h,
            quad.bottomLeft.x * w, quad.bottomLeft.y * h
        )

        val widthTop = hypot(srcPoints[2] - srcPoints[0], srcPoints[3] - srcPoints[1])
        val widthBottom = hypot(srcPoints[4] - srcPoints[6], srcPoints[5] - srcPoints[7])
        val destW = max(widthTop, widthBottom).roundToInt().coerceIn(200, 3200)

        val heightLeft = hypot(srcPoints[6] - srcPoints[0], srcPoints[7] - srcPoints[1])
        val heightRight = hypot(srcPoints[4] - srcPoints[2], srcPoints[5] - srcPoints[3])
        val destH = max(heightLeft, heightRight).roundToInt().coerceIn(200, 4200)

        val dstPoints = floatArrayOf(
            0f, 0f,
            destW.toFloat(), 0f,
            destW.toFloat(), destH.toFloat(),
            0f, destH.toFloat()
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPoints, 0, dstPoints, 0, 4)
        if (!ok) return source

        val output = Bitmap.createBitmap(destW, destH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    /**
     * Splits a two-page open book spread cleanly down the central spine into two independent page bitmaps.
     * Supports Arabic RTL reading order (right page first, left page second) as well as LTR.
     */
    fun splitBookSpread(source: Bitmap, isRtlBook: Boolean): Pair<Bitmap, Bitmap> {
        val w = source.width.coerceAtLeast(4)
        val h = source.height.coerceAtLeast(2)
        val spineGutterTrim = (w * 0.012f).roundToInt().coerceAtLeast(1)
        val leftWidth = (w / 2 - spineGutterTrim).coerceAtLeast(1)
        val rightStart = (w / 2 + spineGutterTrim).coerceAtMost(w - 1)
        val rightWidth = (w - rightStart).coerceAtLeast(1)

        val leftPage = Bitmap.createBitmap(source, 0, 0, leftWidth, h)
        val rightPage = Bitmap.createBitmap(source, rightStart, 0, rightWidth, h)
        return if (isRtlBook) {
            rightPage to leftPage
        } else {
            leftPage to rightPage
        }
    }

    fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return source
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }
}
