package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.ui.navigation.MamoAppRoot
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.DocumentViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PdfStudioViewModel
import com.example.ui.viewmodel.ScannerViewModel

class MainActivity : FragmentActivity() {

    private val appContainer by lazy { (application as MamoApplication).container }

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext, appContainer)
    }
    private val documentViewModel: DocumentViewModel by viewModels {
        DocumentViewModel.Factory(appContainer)
    }
    private val scannerViewModel: ScannerViewModel by viewModels {
        ScannerViewModel.Factory(applicationContext, appContainer)
    }
    private val pdfViewModel: PdfStudioViewModel by viewModels {
        PdfStudioViewModel.Factory(applicationContext, appContainer)
    }
    private val aiViewModel: AiViewModel by viewModels {
        AiViewModel.Factory(applicationContext, appContainer)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MamoAppRoot(
                mainViewModel = mainViewModel,
                documentViewModel = documentViewModel,
                scannerViewModel = scannerViewModel,
                pdfViewModel = pdfViewModel,
                aiViewModel = aiViewModel,
                storageManager = appContainer.storageManager,
                onRequestBiometricUnlock = ::launchBiometricPrompt
            )
        }
    }

    private fun launchBiometricPrompt() {
        val biometricManager = BiometricManager.from(this)
        val canAuth = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) return

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    appContainer.appLockManager.unlock()
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.app_name))
            .setSubtitle(getString(R.string.security_enter_pin))
            .setNegativeButtonText(getString(R.string.action_cancel))
            .build()
        prompt.authenticate(promptInfo)
    }
}
