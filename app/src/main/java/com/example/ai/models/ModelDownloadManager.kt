package com.example.ai.models

import android.content.Context
import android.net.Uri
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.local.database.entities.ModelDownloadEntity
import com.example.data.repositories.AiRepository
import com.example.security.VaultCryptoManager
import com.example.storage.VaultStorageManager
import com.example.utils.NotificationHelper
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class ModelDownloadManager(
    private val context: Context,
    private val aiRepository: AiRepository,
    private val storageManager: VaultStorageManager,
    private val cryptoManager: VaultCryptoManager,
    private val capabilityInspector: DeviceCapabilityInspector,
    private val notificationHelper: NotificationHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun startOrResumeDownload(model: AiModelEntity) {
        if (activeJobs[model.id]?.isActive == true) return
        if (model.downloadUrl.isBlank()) return

        val report = capabilityInspector.evaluateModel(model)
        if (report.status == CompatibilityStatus.INCOMPATIBLE_ABI ||
            report.status == CompatibilityStatus.UNSUPPORTED_FORMAT ||
            report.status == CompatibilityStatus.INCOMPATIBLE_ABI
        ) {
            scope.launch {
                aiRepository.updateDownloadState(
                    ModelDownloadEntity(model.id, "FAILED", 0L, model.sizeBytes, report.reason)
                )
            }
            return
        }

        val job = scope.launch {
            val partFile = File(storageManager.modelsDir, "${model.fileName}.part")
            val finalFile = File(storageManager.modelsDir, model.fileName)
            var existingBytes = if (partFile.exists()) partFile.length() else 0L

            val remainingNeeded = (model.sizeBytes - existingBytes).coerceAtLeast(0L)
            if (!storageManager.hasEnoughSpaceForDownload(remainingNeeded)) {
                notificationHelper.notifyLowStorage()
                aiRepository.updateDownloadState(
                    ModelDownloadEntity(
                        modelId = model.id,
                        status = "FAILED",
                        downloadedBytes = existingBytes,
                        totalBytes = model.sizeBytes,
                        errorMessage = "Insufficient device storage"
                    )
                )
                return@launch
            }

            try {
                aiRepository.updateDownloadState(
                    ModelDownloadEntity(model.id, "DOWNLOADING", existingBytes, model.sizeBytes)
                )

                val requestBuilder = Request.Builder().url(model.downloadUrl)
                if (existingBytes > 0L) {
                    requestBuilder.addHeader("Range", "bytes=$existingBytes-")
                }

                val response = client.newCall(requestBuilder.build()).execute()
                if (!response.isSuccessful && response.code != 206) {
                    if (response.code == 416 && partFile.exists()) {
                        // Partial file already complete or mismatched, restart cleanly
                        partFile.delete()
                        existingBytes = 0L
                    } else {
                        val msg = when (response.code) {
                            401, 403 -> "Repository requires authorization or license acceptance (${response.code})"
                            else -> "HTTP ${response.code}: ${response.message}"
                        }
                        response.close()
                        notificationHelper.notifyModelDownloadFailed(model.name)
                        aiRepository.updateDownloadState(
                            ModelDownloadEntity(model.id, "FAILED", existingBytes, model.sizeBytes, msg)
                        )
                        return@launch
                    }
                }

                val body = response.body ?: error("Empty response body")
                val isPartial = response.code == 206
                if (!isPartial && existingBytes > 0L) {
                    partFile.delete()
                    existingBytes = 0L
                }

                val contentLen = body.contentLength()
                val totalBytes = when {
                    isPartial && contentLen > 0 -> existingBytes + contentLen
                    contentLen > 0 -> contentLen
                    else -> model.sizeBytes
                }

                var downloaded = existingBytes
                var lastUiUpdateMs = 0L

                body.byteStream().use { input ->
                    RandomAccessFile(partFile, "rw").use { raf ->
                        raf.seek(existingBytes)
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastUiUpdateMs > 300L) {
                                lastUiUpdateMs = now
                                aiRepository.updateDownloadState(
                                    ModelDownloadEntity(model.id, "DOWNLOADING", downloaded, totalBytes)
                                )
                            }
                        }
                    }
                }
                response.close()

                // Verify integrity
                aiRepository.updateDownloadState(
                    ModelDownloadEntity(model.id, "VERIFYING", downloaded, totalBytes)
                )

                val validBundle = verifyModelBundleFile(partFile, model.sha256)
                if (!validBundle) {
                    partFile.delete()
                    notificationHelper.notifyInvalidFile(model.fileName)
                    aiRepository.updateDownloadState(
                        ModelDownloadEntity(
                            model.id,
                            "FAILED",
                            0L,
                            totalBytes,
                            "Integrity or SHA-256 verification failed."
                        )
                    )
                    return@launch
                }

                if (finalFile.exists()) finalFile.delete()
                check(partFile.renameTo(finalFile)) { "Failed to finalize downloaded model" }

                aiRepository.markInstalled(model.id, finalFile.absolutePath, finalFile.length())
                aiRepository.updateDownloadState(
                    ModelDownloadEntity(model.id, "COMPLETED", finalFile.length(), finalFile.length())
                )
                notificationHelper.notifyModelDownloadCompleted(model.name)
            } catch (_: CancellationException) {
                val bytesNow = if (partFile.exists()) partFile.length() else existingBytes
                aiRepository.updateDownloadState(
                    ModelDownloadEntity(model.id, "PAUSED", bytesNow, model.sizeBytes)
                )
            } catch (e: Exception) {
                val bytesNow = if (partFile.exists()) partFile.length() else existingBytes
                notificationHelper.notifyModelDownloadFailed(model.name)
                aiRepository.updateDownloadState(
                    ModelDownloadEntity(
                        modelId = model.id,
                        status = "FAILED",
                        downloadedBytes = bytesNow,
                        totalBytes = model.sizeBytes,
                        errorMessage = e.localizedMessage ?: "Network interrupted"
                    )
                )
            } finally {
                activeJobs.remove(model.id)
            }
        }
        activeJobs[model.id] = job
    }

    fun pauseDownload(modelId: String) {
        activeJobs[modelId]?.cancel()
    }

    suspend fun deleteModelFiles(model: AiModelEntity) = withContext(Dispatchers.IO) {
        activeJobs[model.id]?.cancel()
        model.localPath?.let { File(it).delete() }
        File(storageManager.modelsDir, model.fileName).delete()
        File(storageManager.modelsDir, "${model.fileName}.part").delete()
        aiRepository.markUninstalled(model.id)
    }

    suspend fun importLocalModelFromSaf(
        uri: Uri,
        displayName: String,
        tier: String
    ): Result<AiModelEntity> = withContext(Dispatchers.IO) {
        runCatching {
            require(displayName.endsWith(".litertlm", ignoreCase = true)) {
                "Only .litertlm bundles are supported by LiteRT-LM."
            }
            val dest = File(storageManager.modelsDir, displayName)
            val tmp = File(storageManager.modelsDir, "$displayName.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            } ?: error("Cannot read selected model file")

            if (!verifyModelBundleFile(tmp, expectedSha256 = "")) {
                tmp.delete()
                notificationHelper.notifyInvalidFile(displayName)
                error("Invalid or empty .litertlm file")
            }

            if (dest.exists()) dest.delete()
            check(tmp.renameTo(dest)) { "Could not commit imported model" }

            val sha = cryptoManager.sha256(dest)
            aiRepository.registerUserImportedModel(
                name = displayName.removeSuffix(".litertlm"),
                tier = tier,
                fileName = displayName,
                localPath = dest.absolutePath,
                sizeBytes = dest.length(),
                sha256 = sha
            )
        }
    }

    private fun verifyModelBundleFile(file: File, expectedSha256: String): Boolean {
        if (!file.exists() || file.length() < 1024L * 1024L) return false
        // Reject accidental HTML/text error responses saved as model
        val head = ByteArray(64)
        val read = file.inputStream().use { it.read(head) }
        val headStr = String(head, 0, read.coerceAtLeast(0), Charsets.UTF_8).lowercase()
        if (headStr.contains("<!doctype html") || headStr.contains("<html")) return false

        if (expectedSha256.isNotBlank()) {
            val actual = cryptoManager.sha256(file)
            if (!actual.equals(expectedSha256.trim(), ignoreCase = true)) return false
        }
        return true
    }
}
