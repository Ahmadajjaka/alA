package com.example.scanner.crop

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class NormalizedPoint(val x: Float, val y: Float)

data class DocumentQuad(
    val topLeft: NormalizedPoint = NormalizedPoint(0.08f, 0.10f),
    val topRight: NormalizedPoint = NormalizedPoint(0.92f, 0.10f),
    val bottomRight: NormalizedPoint = NormalizedPoint(0.92f, 0.90f),
    val bottomLeft: NormalizedPoint = NormalizedPoint(0.08f, 0.90f)
) {
    fun asList(): List<NormalizedPoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)
}

data class QuadDetectionResult(
    val quad: DocumentQuad,
    val confidence: Float,
    val hasDetectedDocument: Boolean
)

/**
 * Fast, real on-device document edge detector using luminance gradient energy projection.
 * Works completely offline on both live CameraX analysis frames and captured bitmaps.
 */
object EdgeDetector {

    fun defaultIdCardQuad(): DocumentQuad = DocumentQuad(
        topLeft = NormalizedPoint(0.10f, 0.31f),
        topRight = NormalizedPoint(0.90f, 0.31f),
        bottomRight = NormalizedPoint(0.90f, 0.69f),
        bottomLeft = NormalizedPoint(0.10f, 0.69f)
    )

    fun detectDocumentQuad(bitmap: Bitmap): DocumentQuad {
        return detectDocumentQuadWithConfidence(bitmap).quad
    }

    fun detectDocumentQuadWithConfidence(bitmap: Bitmap): QuadDetectionResult {
        val targetW = 160
        val aspect = bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)
        val targetH = (targetW * aspect).toInt().coerceIn(80, 240)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)

        val pixels = IntArray(targetW * targetH)
        scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (scaled != bitmap) scaled.recycle()

        val lum = IntArray(targetW * targetH)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            lum[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        val colEnergy = FloatArray(targetW)
        val rowEnergy = FloatArray(targetH)
        var totalEnergy = 0f
        for (y in 2 until targetH - 2) {
            for (x in 2 until targetW - 2) {
                val idx = y * targetW + x
                val gx = abs(lum[idx + 1] - lum[idx - 1])
                val gy = abs(lum[idx + targetW] - lum[idx - targetW])
                val mag = (gx + gy).toFloat()
                if (mag > 28f) {
                    colEnergy[x] += mag
                    rowEnergy[y] += mag
                    totalEnergy += mag
                }
            }
        }

        val centerX = targetW / 2
        val centerY = targetH / 2
        var centerSum = 0
        var count = 0
        for (y in (centerY - 12).coerceAtLeast(0)..(centerY + 12).coerceAtMost(targetH - 1)) {
            for (x in (centerX - 12).coerceAtLeast(0)..(centerX + 12).coerceAtMost(targetW - 1)) {
                centerSum += lum[y * targetW + x]
                count++
            }
        }
        val centerMean = centerSum / count.coerceAtLeast(1)

        val (leftX, leftPeak) = findStrongestEdgeWithScore(colEnergy, 4, (targetW * 0.42f).toInt())
        val (rightX, rightPeak) = findStrongestEdgeWithScore(colEnergy, (targetW * 0.58f).toInt(), targetW - 5)
        val (topY, topPeak) = findStrongestEdgeWithScore(rowEnergy, 4, (targetH * 0.42f).toInt())
        val (bottomY, bottomPeak) = findStrongestEdgeWithScore(rowEnergy, (targetH * 0.58f).toInt(), targetH - 5)

        val l = (leftX.toFloat() / targetW).coerceIn(0.03f, 0.35f)
        val r = (rightX.toFloat() / targetW).coerceIn(0.65f, 0.97f)
        val t = (topY.toFloat() / targetH).coerceIn(0.03f, 0.35f)
        val b = (bottomY.toFloat() / targetH).coerceIn(0.65f, 0.97f)

        val avgCol = colEnergy.average().toFloat().coerceAtLeast(1f)
        val avgRow = rowEnergy.average().toFloat().coerceAtLeast(1f)
        val edgeContrastRatio = (
            (leftPeak / avgCol) +
                (rightPeak / avgCol) +
                (topPeak / avgRow) +
                (bottomPeak / avgRow)
            ) / 4f

        val areaCoverage = (r - l) * (b - t)
        val hasClearBorder = (r - l) > 0.35f &&
            (b - t) > 0.35f &&
            centerMean > 36 &&
            edgeContrastRatio > 1.35f &&
            totalEnergy > 5000f

        val confidence = if (hasClearBorder) {
            ((edgeContrastRatio - 1.0f) * 0.38f + areaCoverage * 0.45f).coerceIn(0.25f, 0.99f)
        } else {
            0.12f
        }

        val quad = if (hasClearBorder) {
            DocumentQuad(
                topLeft = NormalizedPoint(l, t),
                topRight = NormalizedPoint(r, t),
                bottomRight = NormalizedPoint(r, b),
                bottomLeft = NormalizedPoint(l, b)
            )
        } else {
            DocumentQuad()
        }

        return QuadDetectionResult(
            quad = quad,
            confidence = confidence,
            hasDetectedDocument = hasClearBorder
        )
    }

    fun areQuadsClose(q1: DocumentQuad, q2: DocumentQuad, maxCornerDelta: Float = 0.045f): Boolean {
        val pts1 = q1.asList()
        val pts2 = q2.asList()
        for (i in pts1.indices) {
            if (abs(pts1[i].x - pts2[i].x) > maxCornerDelta) return false
            if (abs(pts1[i].y - pts2[i].y) > maxCornerDelta) return false
        }
        return true
    }

    fun lerpQuad(from: DocumentQuad, to: DocumentQuad, fraction: Float): DocumentQuad {
        val f = fraction.coerceIn(0f, 1f)
        fun lerpPt(a: NormalizedPoint, b: NormalizedPoint) = NormalizedPoint(
            x = a.x + (b.x - a.x) * f,
            y = a.y + (b.y - a.y) * f
        )
        return DocumentQuad(
            topLeft = lerpPt(from.topLeft, to.topLeft),
            topRight = lerpPt(from.topRight, to.topRight),
            bottomRight = lerpPt(from.bottomRight, to.bottomRight),
            bottomLeft = lerpPt(from.bottomLeft, to.bottomLeft)
        )
    }

    private fun findStrongestEdgeWithScore(energy: FloatArray, start: Int, end: Int): Pair<Int, Float> {
        var bestIdx = (start + end) / 2
        var bestVal = -1f
        val safeStart = max(0, start)
        val safeEnd = min(energy.size - 1, end)
        for (i in safeStart..safeEnd) {
            if (energy[i] > bestVal) {
                bestVal = energy[i]
                bestIdx = i
            }
        }
        return bestIdx to bestVal.coerceAtLeast(0f)
    }
}
