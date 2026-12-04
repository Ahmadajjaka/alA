package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.MamoTopBar
import com.example.ui.theme.CyanAccent
import com.example.ui.viewmodel.MainViewModel
import com.example.utils.Formatters

@Composable
fun SettingsHubScreen(
    onOpenStorage: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenAbout: () -> Unit
) {
    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.settings_title)) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { SettingsRow(stringResource(R.string.security_title), Icons.Default.Lock, onOpenSecurity, "settings_security_row") }
            item { SettingsRow(stringResource(R.string.language_title), Icons.Default.Language, onOpenLanguage, "settings_language_row") }
            item { SettingsRow(stringResource(R.string.appearance_title), Icons.Default.Palette, onOpenAppearance, "settings_appearance_row") }
            item { SettingsRow(stringResource(R.string.storage_title), Icons.Default.Storage, onOpenStorage, "settings_storage_row") }
            item { SettingsRow(stringResource(R.string.ai_model_manager_title), Icons.Default.Memory, onOpenModels, "settings_models_row") }
            item { SettingsRow(stringResource(R.string.ai_download_manager_title), Icons.Default.CloudDownload, onOpenDownloads, "settings_downloads_row") }
            item { SettingsRow(stringResource(R.string.trash_title), Icons.Default.Delete, onOpenTrash, "settings_trash_row") }
            item { SettingsRow(stringResource(R.string.about_title), Icons.Default.Info, onOpenAbout, "settings_about_row") }
        }
    }
}

@Composable
private fun SettingsRow(title: String, icon: ImageVector, onClick: () -> Unit, tag: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun StorageManagerScreen(
    mainViewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenModelManager: () -> Unit
) {
    val stats by mainViewModel.storageStats.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { mainViewModel.refreshStorageStats() }

    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.storage_title), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val usedTotal = (stats.documentsBytes + stats.modelsBytes + stats.cacheBytes).coerceAtLeast(1L)
            StorageCard(
                label = stringResource(R.string.storage_docs_size),
                bytes = stats.documentsBytes,
                fraction = stats.documentsBytes.toFloat() / usedTotal.toFloat()
            )
            StorageCard(
                label = stringResource(R.string.storage_models_size),
                bytes = stats.modelsBytes,
                fraction = stats.modelsBytes.toFloat() / usedTotal.toFloat()
            )
            StorageCard(
                label = stringResource(R.string.storage_free_space),
                bytes = stats.freeDeviceBytes,
                fraction = (stats.freeDeviceBytes.toFloat() / stats.totalDeviceBytes.coerceAtLeast(1L).toFloat())
            )
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = stringResource(R.string.storage_ram_info, stats.freeRamMb, stats.totalRamMb),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { mainViewModel.clearTempCache() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Temp (${Formatters.formatBytes(stats.cacheBytes)})")
                }
                Button(onClick = onOpenModelManager, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.ai_model_manager_title), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StorageCard(label: String, bytes: Long, fraction: Float) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(Formatters.formatBytes(bytes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(progress = { fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun SecuritySettingsScreen(
    mainViewModel: MainViewModel,
    onBack: () -> Unit
) {
    val sec by mainViewModel.securitySettings.collectAsStateWithLifecycle()
    var showPinDialog by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }

    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.security_title), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ToggleCard(
                title = stringResource(R.string.security_pin_toggle),
                checked = sec.pinEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) showPinDialog = true else mainViewModel.disablePin()
                }
            )
            if (sec.pinEnabled) {
                OutlinedButton(onClick = { showPinDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.security_set_pin))
                }
            }
            ToggleCard(
                title = stringResource(R.string.security_biometric_toggle),
                checked = sec.biometricEnabled,
                enabled = sec.pinEnabled,
                onCheckedChange = { mainViewModel.setBiometricEnabled(it) }
            )
            ToggleCard(
                title = stringResource(R.string.security_encrypt_new),
                checked = sec.encryptNewDocuments,
                onCheckedChange = { mainViewModel.setEncryptNewDocuments(it) }
            )

            Text(stringResource(R.string.security_auto_lock), style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "0s", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (secs, label) ->
                    FilterChip(
                        selected = sec.autoLockSeconds == secs,
                        onClick = { mainViewModel.setAutoLockSeconds(secs) },
                        label = { Text(label) }
                    )
                }
            }

            if (sec.pinEnabled) {
                Button(
                    onClick = { mainViewModel.appLockManager.lockNow() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Lock Vault Now")
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(stringResource(R.string.security_set_pin)) },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                    label = { Text("4-6 digits") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPin.length >= 4) {
                            mainViewModel.setPinCode(newPin)
                            newPin = ""
                            showPinDialog = false
                        }
                    },
                    enabled = newPin.length >= 4
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun ToggleCard(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        }
    }
}

@Composable
fun LanguageSettingsScreen(
    mainViewModel: MainViewModel,
    onBack: () -> Unit
) {
    val settings by mainViewModel.appSettings.collectAsStateWithLifecycle()
    val options = listOf(
        "system" to R.string.language_system,
        "ar" to R.string.language_arabic,
        "en" to R.string.language_english
    )
    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.language_title), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            options.forEach { (code, labelRes) ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (settings.languageCode == code) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { mainViewModel.setLanguage(code) }
                        .testTag("lang_option_$code")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = settings.languageCode == code, onClick = { mainViewModel.setLanguage(code) })
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(labelRes), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun AppearanceSettingsScreen(
    mainViewModel: MainViewModel,
    onBack: () -> Unit
) {
    val settings by mainViewModel.appSettings.collectAsStateWithLifecycle()
    val options = listOf(
        "DARK" to R.string.appearance_dark,
        "LIGHT" to R.string.appearance_light,
        "SYSTEM" to R.string.appearance_system
    )
    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.appearance_title), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            options.forEach { (mode, labelRes) ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (settings.themeMode == mode) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { mainViewModel.setThemeMode(mode) }
                        .testTag("theme_option_$mode")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = settings.themeMode == mode, onClick = { mainViewModel.setThemeMode(mode) })
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(labelRes), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun AboutMamoScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.about_title), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Shield, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(64.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.brand_tagline), style = MaterialTheme.typography.titleSmall, color = CyanAccent)
            Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium)
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = stringResource(R.string.about_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(20.dp)
                )
            }
        }
    }
}
