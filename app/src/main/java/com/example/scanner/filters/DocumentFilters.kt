package com.example.scanner.filters

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.max
import kotlin.math.min

enum class ScanFilterMode {
    ORIGINAL,
    ENHANCED_COLOR,
    SHADOW_CLEAN,
    SUPER_CLEAR,
    CRISP_BW,
    GRAYSCALE,
    SEPIA_ARCHIVE
}

object DocumentFilters {

    fun applyFilter(source: Bitmap, mode: ScanFilterMode): Bitmap {
        return when (mode) {
            ScanFilterMode.ORIGINAL -> source
            ScanFilterMode.ENHANCED_COLOR -> enhanceColor(source)
            ScanFilterMode.SHADOW_CLEAN -> removeShadowsAndEnhance(source)
            ScanFilterMode.SUPER_CLEAR -> superClearDocument(source)
            ScanFilterMode.CRISP_BW -> crispBlackAndWhite(source)
            ScanFilterMode.GRAYSCALE -> crispGrayscale(source)
            ScanFilterMode.SEPIA_ARCHIVE -> sepiaArchive(source)
        }
    }

    fun applyFilterWithAdjustments(
        source: Bitmap,
        mode: ScanFilterMode,
        brightness: Float = 0f,
        contrast: Float = 1f,
        sharpness: Float = 0f
    ): Bitmap {
        var current = applyFilter(source, mode)
        val needsToneAdj = brightness !in -0.01f..0.01f || contrast !in 0.99f..1.01f
        if (needsToneAdj) {
            val toned = applyBrightnessContrast(current, brightness.coerceIn(-0.4f, 0.4f), contrast.coerceIn(0.6f, 1.8f))
            if (current !== source) current.recycle()
            current = toned
        }
        if (sharpness > 0.05f) {
            val sharpened = applySharpen(current, sharpness.coerceIn(0f, 1f))
            if (current !== source) current.recycle()
            current = sharpened
        }
        return current
    }

    private fun applyBrightnessContrast(source: Bitmap, brightness: Float, contrast: Float): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val translate = (-0.5f * contrast + 0.5f + brightness) * 255f
        val matrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    private fun applySharpen(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 3 || h < 3) return source.copy(Bitmap.Config.ARGB_8888, false)
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val out = src.clone()
        val k = amount * 0.65f

        for (y in 1 until h - 1) {
            val rowOffset = y * w
            for (x in 1 until w - 1) {
                val idx = rowOffset + x
                val c = src[idx]
                val up = src[idx - w]
                val down = src[idx + w]
                val left = src[idx - 1]
                val right = src[idx + 1]

                val rC = (c shr 16) and 0xFF
                val gC = (c shr 8) and 0xFF
                val bC = c and 0xFF

                val rBlur = (((up shr 16) and 0xFF) + ((down shr 16) and 0xFF) +
                    ((left shr 16) and 0xFF) + ((right shr 16) and 0xFF)) shr 2
                val gBlur = (((up shr 8) and 0xFF) + ((down shr 8) and 0xFF) +
                    ((left shr 8) and 0xFF) + ((right shr 8) and 0xFF)) shr 2
                val bBlur = ((up and 0xFF) + (down and 0xFF) + (left and 0xFF) + (right and 0xFF)) shr 2

                val rOut = (rC + (rC - rBlur) * k).toInt().coerceIn(0, 255)
                val gOut = (gC + (gC - gBlur) * k).toInt().coerceIn(0, 255)
                val bOut = (bC + (bC - bBlur) * k).toInt().coerceIn(0, 255)

                out[idx] = (0xFF shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun enhanceColor(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val contrast = 1.28f
        val brightness = -22f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, brightness,
                0f, contrast, 0f, 0f, brightness,
                0f, 0f, contrast, 0f, brightness,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val satMatrix = ColorMatrix().apply { setSaturation(1.15f) }
        contrastMatrix.postConcat(satMatrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(contrastMatrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    private fun superClearDocument(source: Bitmap): Bitmap {
        val leveled = removeShadowsAndEnhance(source)
        val sharpened = applySharpen(leveled, 0.55f)
        leveled.recycle()
        val w = sharpened.width
        val h = sharpened.height
        val pixels = IntArray(w * h)
        sharpened.getPixels(pixels, 0, w, 0, 0, w, h)
        sharpened.recycle()

        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val lum = (r * 77 + g * 150 + b * 29) shr 8
            if (lum > 218) {
                pixels[i] = 0xFFFFFFFF.toInt()
            } else if (lum < 95) {
                val nr = (r * 0.78f).toInt().coerceIn(0, 255)
                val ng = (g * 0.78f).toInt().coerceIn(0, 255)
                val nb = (b * 0.78f).toInt().coerceIn(0, 255)
                pixels[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun crispGrayscale(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.24f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val tone = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(tone)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    private fun sepiaArchive(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val sepia = ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 6f,
                0.349f, 0.686f, 0.168f, 0f, 2f,
                0.272f, 0.534f, 0.131f, 0f, -8f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(sepia)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    /**
     * Estimates uneven illumination (shadows) via downscaled blur and normalizes paper background to clean white.
     */
    private fun removeShadowsAndEnhance(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val bgW = (w / 24).coerceIn(16, 128)
        val bgH = (h / 24).coerceIn(16, 128)
        val small = Bitmap.createScaledBitmap(source, bgW, bgH, true)
        val bgUp = Bitmap.createScaledBitmap(small, w, h, true)
        small.recycle()

        val srcPixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        bgUp.getPixels(bgPixels, 0, w, 0, 0, w, h)
        bgUp.recycle()

        val outPixels = IntArray(w * h)
        for (i in srcPixels.indices) {
            val sp = srcPixels[i]
            val bp = bgPixels[i]

            val sr = (sp shr 16) and 0xFF
            val sg = (sp shr 8) and 0xFF
            val sb = sp and 0xFF

            val br = max(48, (bp shr 16) and 0xFF)
            val bg = max(48, (bp shr 8) and 0xFF)
            val bb = max(48, bp and 0xFF)

            val nr = min(255, (sr * 245) / br)
            val ng = min(255, (sg * 245) / bg)
            val nb = min(255, (sb * 245) / bb)

            val cr = ((nr - 128) * 1.18f + 128f).toInt().coerceIn(0, 255)
            val cg = ((ng - 128) * 1.18f + 128f).toInt().coerceIn(0, 255)
            val cb = ((nb - 128) * 1.18f + 128f).toInt().coerceIn(0, 255)

            outPixels[i] = (0xFF shl 24) or (cr shl 16) or (cg shl 8) or cb
        }
        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Adaptive local-mean binarization using an integral image for crisp text regardless of shadows.
     */
    private fun crispBlackAndWhite(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val gray = IntArray(w * h)
        val integral = LongArray((w + 1) * (h + 1))

        for (y in 0 until h) {
            var rowSum = 0L
            for (x in 0 until w) {
                val c = pixels[y * w + x]
                val lum = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                gray[y * w + x] = lum
                rowSum += lum
                integral[(y + 1) * (w + 1) + (x + 1)] = integral[y * (w + 1) + (x + 1)] + rowSum
            }
        }

        val radius = max(12, min(w, h) / 28)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y1 = max(0, y - radius)
            val y2 = min(h - 1, y + radius)
            for (x in 0 until w) {
                val x1 = max(0, x - radius)
                val x2 = min(w - 1, x + radius)
                val area = ((x2 - x1 + 1) * (y2 - y1 + 1)).toLong()
                val sum = integral[(y2 + 1) * (w + 1) + (x2 + 1)] -
                    integral[y1 * (w + 1) + (x2 + 1)] -
                    integral[(y2 + 1) * (w + 1) + x1] +
                    integral[y1 * (w + 1) + x1]
                val localMean = sum / area
                val lum = gray[y * w + x]
                out[y * w + x] = if (lum < localMean * 0.88) 0xFF0A0A0A.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
