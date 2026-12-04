package com.example.storage

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.example.security.VaultCryptoManager
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StorageStats(
    val documentsBytes: Long,
    val modelsBytes: Long,
    val cacheBytes: Long,
    val freeDeviceBytes: Long,
    val totalDeviceBytes: Long,
    val freeRamMb: Long,
    val totalRamMb: Long
)

class VaultStorageManager(
    private val context: Context,
    private val cryptoManager: VaultCryptoManager
) {
    val rootDir: File get() = context.filesDir
    val documentsDir: File get() = File(rootDir, "documents").apply { mkdirs() }
    val pagesDir: File get() = File(rootDir, "pages").apply { mkdirs() }
    val thumbnailsDir: File get() = File(rootDir, "thumbnails").apply { mkdirs() }
    val modelsDir: File get() = File(rootDir, "models").apply { mkdirs() }
    val exportsDir: File get() = File(rootDir, "exports").apply { mkdirs() }
    val tessDataRootDir: File get() = File(rootDir, "tesseract").apply { mkdirs() }
    val tessDataDir: File get() = File(tessDataRootDir, "tessdata").apply { mkdirs() }
    val tempDir: File get() = File(context.cacheDir, "mamo_tmp").apply { mkdirs() }

    suspend fun ensureTessDataInstalled(): File = withContext(Dispatchers.IO) {
        val dir = tessDataDir
        listOf("ara.traineddata", "eng.traineddata").forEach { fileName ->
            val target = File(dir, fileName)
            if (!target.exists() || target.length() < 10_000L) {
                val tmp = File(dir, "$fileName.tmp")
                context.assets.open("tessdata/$fileName").use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            }
        }
        tessDataRootDir
    }

    suspend fun importFromSafUri(
        uri: Uri,
        targetName: String,
        encrypt: Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = "${UUID.randomUUID()}_$targetName"
            val dest = File(documentsDir, safeName)
            val tmp = File(tempDir, "$safeName.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            } ?: error("Cannot open selected URI")

            if (encrypt) {
                cryptoManager.encryptFileAtomically(tmp, dest)
                tmp.delete()
            } else {
                if (dest.exists()) dest.delete()
                check(tmp.renameTo(dest)) { "Failed to store imported file" }
            }
            dest
        }
    }

    suspend fun saveFileAtomically(
        sourceTempFile: File,
        targetFileName: String,
        encrypt: Boolean,
        targetDir: File = documentsDir
    ): File = withContext(Dispatchers.IO) {
        val dest = File(targetDir, targetFileName)
        if (encrypt) {
            cryptoManager.encryptFileAtomically(sourceTempFile, dest)
        } else {
            val tmp = File(targetDir, "$targetFileName.tmp")
            sourceTempFile.copyTo(tmp, overwrite = true)
            if (dest.exists()) dest.delete()
            check(tmp.renameTo(dest)) { "Atomic file save failed" }
        }
        dest
    }

    suspend fun exportToSafUri(sourceFile: File, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = cryptoManager.readDecryptedBytes(sourceFile)
            context.contentResolver.openOutputStream(destUri)?.use { output ->
                output.write(bytes)
                output.flush()
            } ?: error("Cannot open export destination")
        }
    }

    /**
     * Returns a decrypted readable file (creating a temporary decrypted copy in cache only when encrypted).
     */
    suspend fun prepareReadableFile(storedFile: File): File = withContext(Dispatchers.IO) {
        if (!cryptoManager.isEncryptedFile(storedFile)) return@withContext storedFile
        val tmp = File(tempDir, "dec_${storedFile.name}")
        val plain = cryptoManager.readDecryptedBytes(storedFile)
        tmp.writeBytes(plain)
        tmp
    }

    fun hasEnoughSpaceForDownload(requiredBytes: Long, safetyBufferBytes: Long = 150L * 1024 * 1024): Boolean {
        val free = getAvailableInternalBytes()
        return free >= (requiredBytes + safetyBufferBytes)
    }

    fun getAvailableInternalBytes(): Long {
        val stat = StatFs(rootDir.absolutePath)
        return stat.availableBytes
    }

    fun getStorageStats(): StorageStats {
        val docsSize = directorySize(documentsDir) + directorySize(pagesDir) + directorySize(thumbnailsDir)
        val modelsSize = directorySize(modelsDir)
        val cacheSize = directorySize(tempDir)
        val stat = StatFs(rootDir.absolutePath)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        return StorageStats(
            documentsBytes = docsSize,
            modelsBytes = modelsSize,
            cacheBytes = cacheSize,
            freeDeviceBytes = stat.availableBytes,
            totalDeviceBytes = stat.totalBytes,
            freeRamMb = memInfo.availMem / (1024L * 1024L),
            totalRamMb = memInfo.totalMem / (1024L * 1024L)
        )
    }

    fun clearTempCache() {
        tempDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }
}
