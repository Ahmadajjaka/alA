package com.example.ocr.languages

import com.example.storage.VaultStorageManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OcrLanguageManager(
    private val storageManager: VaultStorageManager
) {
    suspend fun ensureBundledLanguagesReady(): File = withContext(Dispatchers.IO) {
        storageManager.ensureTessDataInstalled()
    }

    fun areLanguagesInstalled(): Boolean {
        val dir = storageManager.tessDataDir
        return File(dir, "ara.traineddata").exists() && File(dir, "eng.traineddata").exists()
    }
}
