package com.example

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.di.AppContainer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MamoApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        container = AppContainer(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(container.appLockManager)

        appScope.launch {
            container.documentRepository.ensureSeeded()
            container.settingsRepository.ensureInitialized()
            container.aiRepository.syncRegistryFromAssets()
            container.ocrLanguageManager.ensureBundledLanguagesReady()
            val sec = container.settingsRepository.securitySettings.first()
            container.appLockManager.lockOnColdStartIfEnabled(sec.pinEnabled)
        }
    }
}
