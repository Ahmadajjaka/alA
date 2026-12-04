package com.example.ocr.processing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.max

object ImageOcrPreprocessor {

    /**
     * Enhances grayscale contrast and scales small images up slightly to improve Arabic diacritic/character recognition.
     */
    fun prepareForOcr(source: Bitmap): Bitmap {
        val minDim = minOf(source.width, source.height)
        val working = if (minDim in 1..900) {
            val scale = (1200f / minDim).coerceAtMost(2.0f)
            Bitmap.createScaledBitmap(
                source,
                max(1, (source.width * scale).toInt()),
                max(1, (source.height * scale).toInt()),
                true
            )
        } else {
            source
        }

        val out = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.35f
        val shift = -30f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, shift,
                0f, contrast, 0f, 0f, shift,
                0f, 0f, contrast, 0f, shift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        grayMatrix.postConcat(contrastMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(grayMatrix)
        }
        canvas.drawBitmap(working, 0f, 0f, paint)
        if (working != source) working.recycle()
        return out
    }
}
