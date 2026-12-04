package com.example.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "mamo_local_tasks"
    }

    init {
        createChannel()
    }

    private fun createChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)
    }

    fun notifyModelDownloadCompleted(modelName: String) {
        post(
            id = modelName.hashCode(),
            title = context.getString(R.string.notif_model_done_title),
            body = context.getString(R.string.notif_model_done_body, modelName)
        )
    }

    fun notifyModelDownloadFailed(modelName: String) {
        post(
            id = modelName.hashCode() + 1,
            title = context.getString(R.string.notif_model_fail_title),
            body = context.getString(R.string.notif_model_fail_body, modelName)
        )
    }

    fun notifyDocumentProcessed(docTitle: String) {
        post(
            id = docTitle.hashCode() + 2,
            title = context.getString(R.string.notif_doc_done_title),
            body = context.getString(R.string.notif_doc_done_body, docTitle)
        )
    }

    fun notifyPdfExported(fileName: String) {
        post(
            id = fileName.hashCode() + 3,
            title = context.getString(R.string.notif_pdf_done_title),
            body = context.getString(R.string.notif_pdf_done_body, fileName)
        )
    }

    fun notifyLowStorage() {
        post(
            id = 9001,
            title = context.getString(R.string.notif_low_storage_title),
            body = context.getString(R.string.notif_low_storage_body)
        )
    }

    fun notifyInvalidFile(fileName: String) {
        post(
            id = 9002 + fileName.hashCode(),
            title = context.getString(R.string.notif_invalid_file_title),
            body = context.getString(R.string.notif_invalid_file_body, fileName)
        )
    }

    private fun post(id: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }
}
