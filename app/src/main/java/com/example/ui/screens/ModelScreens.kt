package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.models.CompatibilityStatus
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.local.database.entities.ModelDownloadEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MamoTopBar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.viewmodel.AiViewModel
import com.example.utils.Formatters

@Composable
fun AiModelManagerScreen(
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    onOpenModelDetails: (String) -> Unit,
    onOpenDownloads: () -> Unit
) {
    val models by aiViewModel.models.collectAsStateWithLifecycle()
    val downloads by aiViewModel.downloads.collectAsStateWithLifecycle()
    val caps by aiViewModel.deviceCapabilities.collectAsStateWithLifecycle()
    val routerNotice by aiViewModel.routerNotice.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { aiViewModel.refreshCapabilities() }

    var pendingImportTier by remember { mutableStateOf("LITE") }
    var showTierChooser by remember { mutableStateOf(false) }

    val localModelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) aiViewModel.importLocalModel(uri, pendingImportTier)
    }

    val registryJsonPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) aiViewModel.importRegistryJson(uri)
    }

    val downloadMap = remember(downloads) { downloads.associateBy { it.modelId } }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = stringResource(R.string.ai_model_manager_title),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = onOpenDownloads,
                        modifier = Modifier.testTag("open_downloads_btn")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = stringResource(R.string.ai_download_manager_title))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.storage_ram_info, caps.availRamMb, caps.totalRamMb),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "ABIs: ${caps.supportedAbis.joinToString()} • Free: ${Formatters.formatBytes(caps.freeStorageBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showTierChooser = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.ai_btn_import_local), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { registryJsonPicker.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.ai_btn_import_registry), maxLines = 1)
                            }
                        }
                        routerNotice?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            listOf("LITE" to R.string.ai_tier_lite, "MEDIUM" to R.string.ai_tier_medium, "STRONG" to R.string.ai_tier_strong)
                .forEach { (tier, tierRes) ->
                    val tierModels = models.filter { it.tier == tier }
                    if (tierModels.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(tierRes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(tierModels, key = { it.id }) { model ->
                            val dl = downloadMap[model.id]
                            val report = aiViewModel.evaluateModel(model)
                            ModelListCard(
                                model = model,
                                download = dl,
                                compatStatus = report.status,
                                onClick = { onOpenModelDetails(model.id) }
                            )
                        }
                    }
                }
        }
    }

    if (showTierChooser) {
        AlertDialog(
            onDismissRequest = { showTierChooser = false },
            title = { Text(stringResource(R.string.ai_btn_import_local)) },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("LITE", "MEDIUM", "STRONG").forEach { t ->
                        FilterChip(
                            selected = pendingImportTier == t,
                            onClick = { pendingImportTier = t },
                            label = { Text(t) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showTierChooser = false
                    localModelPicker.launch(arrayOf("*/*"))
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showTierChooser = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun ModelListCard(
    model: AiModelEntity,
    download: ModelDownloadEntity?,
    compatStatus: CompatibilityStatus,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("model_card_${model.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (model.isActive) EmeraldSuccess else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(model.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (model.isDefault) {
                    Icon(Icons.Default.Star, contentDescription = "Default", tint = AmberWarning, modifier = Modifier.size(18.dp))
                }
            }
            Text(
                text = "${model.developer} • ${Formatters.formatBytes(model.sizeBytes)} • Min ${model.minRamMb} MB RAM",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${model.format} • ${model.supportedLanguages}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val statusLabel = when {
                    model.isActive -> stringResource(R.string.ai_status_loaded)
                    model.isInstalled -> stringResource(R.string.ai_status_installed)
                    compatStatus == CompatibilityStatus.INCOMPATIBLE_RAM ||
                        compatStatus == CompatibilityStatus.INCOMPATIBLE_ABI ->
                        stringResource(R.string.ai_status_incompatible)
                    else -> stringResource(R.string.ai_status_not_installed)
                }
                val statusColor = when {
                    model.isActive -> EmeraldSuccess
                    model.isInstalled -> MaterialTheme.colorScheme.primary
                    compatStatus == CompatibilityStatus.INCOMPATIBLE_RAM ||
                        compatStatus == CompatibilityStatus.INCOMPATIBLE_ABI -> CoralError
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(statusLabel, style = MaterialTheme.typography.labelMedium, color = statusColor)
            }

            if (download != null && download.status == "DOWNLOADING" && download.totalBytes > 0) {
                LinearProgressIndicator(
                    progress = { (download.downloadedBytes.toFloat() / download.totalBytes.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ModelDetailsScreen(
    modelId: String,
    aiViewModel: AiViewModel,
    onBack: () -> Unit
) {
    val model by aiViewModel.observeModel(modelId).collectAsStateWithLifecycle(initialValue = null)
    val download by aiViewModel.observeDownload(modelId).collectAsStateWithLifecycle(initialValue = null)
    val testResult by aiViewModel.modelTestResult.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { aiViewModel.clearTestResult() }

    Scaffold(
        topBar = { MamoTopBar(title = model?.name ?: stringResource(R.string.ai_model_details_title), onBack = onBack) }
    ) { padding ->
        val m = model
        if (m == null) {
            BoxInfo(padding)
        } else {
            val report = aiViewModel.evaluateModel(m)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailRow("Developer", m.developer)
                        DetailRow("Family / Tier", "${m.family} • ${m.tier}")
                        DetailRow("Format", m.format)
                        DetailRow("Size", Formatters.formatBytes(m.sizeBytes))
                        DetailRow("Min RAM", "${m.minRamMb} MB")
                        DetailRow("Context Length", "${m.contextLength} tokens")
                        DetailRow("Languages", m.supportedLanguages)
                        DetailRow("Tasks", m.supportedTasks)
                        DetailRow("ABIs", m.supportedAbis)
                        DetailRow("License", "${m.licenseName}: ${m.licenseTerms}")
                        if (m.sha256.isNotBlank()) DetailRow("SHA-256", m.sha256)
                        DetailRow("Compatibility", report.reason)
                    }
                }

                if (report.status == CompatibilityStatus.LOW_RAM_WARNING ||
                    report.status == CompatibilityStatus.INCOMPATIBLE_RAM
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(report.reason, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                val dlStatus = download?.status ?: "IDLE"
                if (dlStatus == "DOWNLOADING" || dlStatus == "PAUSED" || dlStatus == "VERIFYING") {
                    val total = (download?.totalBytes ?: m.sizeBytes).coerceAtLeast(1L)
                    val done = download?.downloadedBytes ?: 0L
                    LinearProgressIndicator(
                        progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "$dlStatus: ${Formatters.formatBytes(done)} / ${Formatters.formatBytes(total)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (!m.isInstalled && m.downloadUrl.isNotBlank()) {
                    when (dlStatus) {
                        "DOWNLOADING" -> Button(
                            onClick = { aiViewModel.pauseDownload(m.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ai_btn_pause))
                        }
                        "PAUSED", "FAILED" -> Button(
                            onClick = { aiViewModel.startOrResumeDownload(m) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ai_btn_resume))
                        }
                        else -> Button(
                            onClick = { aiViewModel.startOrResumeDownload(m) },
                            enabled = report.status != CompatibilityStatus.INCOMPATIBLE_ABI,
                            modifier = Modifier.fillMaxWidth().testTag("model_download_btn")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.ai_btn_download))
                        }
                    }
                }

                if (m.isInstalled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (m.isActive) {
                            OutlinedButton(
                                onClick = { aiViewModel.unloadModel() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.ai_btn_unload))
                            }
                        } else {
                            Button(
                                onClick = { aiViewModel.loadModel(m) },
                                modifier = Modifier.weight(1f).testTag("model_load_btn")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.ai_btn_load))
                            }
                        }
                        OutlinedButton(
                            onClick = { aiViewModel.setDefaultModel(m.id) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.ai_btn_set_default), maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { aiViewModel.testModel(m) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Science, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.ai_btn_test))
                        }
                        OutlinedButton(
                            onClick = { aiViewModel.deleteModel(m) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.ai_btn_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                testResult?.let { res ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(res, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadManagerScreen(
    aiViewModel: AiViewModel,
    onBack: () -> Unit
) {
    val models by aiViewModel.models.collectAsStateWithLifecycle()
    val downloads by aiViewModel.downloads.collectAsStateWithLifecycle()
    val caps by aiViewModel.deviceCapabilities.collectAsStateWithLifecycle()

    val modelMap = remember(models) { models.associateBy { it.id } }
    val activeOrRecorded = remember(downloads) { downloads.filter { it.status != "IDLE" } }

    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.ai_download_manager_title), onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = "${stringResource(R.string.storage_free_space)}: ${Formatters.formatBytes(caps.freeStorageBytes)}",
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
            if (activeOrRecorded.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Default.CloudDownload,
                        message = stringResource(R.string.ai_status_not_installed)
                    )
                }
            } else {
                items(activeOrRecorded, key = { it.modelId }) { dl ->
                    val m = modelMap[dl.modelId]
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(m?.name ?: dl.modelId, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${dl.status} • ${Formatters.formatBytes(dl.downloadedBytes)} / ${Formatters.formatBytes(dl.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (dl.totalBytes > 0) {
                                LinearProgressIndicator(
                                    progress = { (dl.downloadedBytes.toFloat() / dl.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            dl.errorMessage?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            if (m != null && dl.status != "COMPLETED") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (dl.status == "DOWNLOADING") {
                                        OutlinedButton(onClick = { aiViewModel.pauseDownload(m.id) }) {
                                            Text(stringResource(R.string.ai_btn_pause))
                                        }
                                    } else {
                                        Button(onClick = { aiViewModel.startOrResumeDownload(m) }) {
                                            Text(stringResource(R.string.ai_btn_resume))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BoxInfo(padding: PaddingValues) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(48.dp))
    }
}
