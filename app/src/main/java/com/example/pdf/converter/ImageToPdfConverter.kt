package com.example.pdf.converter

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ImageToPdfConverter {

    /**
     * Converts ordered image files into a single PDF written atomically via temp file.
     * Never deletes or alters source images if conversion fails.
     */
    suspend fun convertImagesToPdf(
        imageFiles: List<File>,
        outputPdfFile: File,
        jpegQuality: Float = 0.88f
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageFiles.isNotEmpty()) { "No images supplied" }
            outputPdfFile.parentFile?.mkdirs()
            val tmpFile = File(outputPdfFile.parentFile, "${outputPdfFile.name}.tmp")
            if (tmpFile.exists()) tmpFile.delete()

            PDDocument().use { doc ->
                for (imgFile in imageFiles) {
                    val bmp = decodeScaledBitmap(imgFile, maxDim = 2200)
                        ?: error("Cannot decode image: ${imgFile.name}")
                    try {
                        val pageRect = PDRectangle(bmp.width.toFloat(), bmp.height.toFloat())
                        val page = PDPage(pageRect)
                        doc.addPage(page)
                        val pdImage = JPEGFactory.createFromImage(doc, bmp, jpegQuality)
                        PDPageContentStream(doc, page).use { cs ->
                            cs.drawImage(pdImage, 0f, 0f, pageRect.width, pageRect.height)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
                doc.save(tmpFile)
            }

            // Verify generated PDF before atomic commit
            PDDocument.load(tmpFile).use { verifyDoc ->
                check(verifyDoc.numberOfPages == imageFiles.size) { "PDF verification failed" }
            }
            if (outputPdfFile.exists()) outputPdfFile.delete()
            check(tmpFile.renameTo(outputPdfFile)) { "Atomic PDF commit failed" }
            outputPdfFile
        }
    }

    private fun decodeScaledBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }
}
