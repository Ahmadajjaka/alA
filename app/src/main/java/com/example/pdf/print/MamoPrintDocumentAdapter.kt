package com.example.pdf.print

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Direct Android PrintManager integration streaming MAMO's styled PDFs cleanly
 * to any system printer or "Save as PDF" print service without external servers.
 */
class MamoPrintDocumentAdapter(
    private val pdfFile: File,
    private val jobTitle: String
) : PrintDocumentAdapter() {

    private var cachedPageCount: Int = PrintDocumentInfo.PAGE_COUNT_UNKNOWN

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onLayoutCancelled()
            return
        }
        cachedPageCount = runCatching {
            PDDocument.load(pdfFile).use { it.numberOfPages }
        }.getOrDefault(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)

        val info = PrintDocumentInfo.Builder(jobTitle.ifBlank { "MAMO Document" })
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(cachedPageCount)
            .build()
        callback?.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?
    ) {
        if (destination == null) {
            callback?.onWriteFailed("Missing print destination")
            return
        }
        try {
            FileInputStream(pdfFile).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        if (cancellationSignal?.isCanceled == true) {
                            callback?.onWriteCancelled()
                            return
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback?.onWriteFailed(e.localizedMessage ?: "Print write error")
        }
    }

    companion object {
        private tailrec fun findActivity(ctx: Context): android.app.Activity? = when (ctx) {
            is android.app.Activity -> ctx
            is android.content.ContextWrapper -> findActivity(ctx.baseContext)
            else -> null
        }

        fun launchAndroidPrint(context: Context, pdfFile: File, jobTitle: String) {
            val hostContext = findActivity(context) ?: context
            val printManager = hostContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
            printManager.print(
                jobTitle.ifBlank { "MAMO Print" },
                MamoPrintDocumentAdapter(pdfFile, jobTitle),
                PrintAttributes.Builder()
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .build()
            )
        }
    }
}
