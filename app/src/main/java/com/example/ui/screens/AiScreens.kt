package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.document.DocumentAssistantTool
import com.example.ai.engine.EngineLoadState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MamoTopBar
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.viewmodel.AiViewModel
import java.util.Locale

@Composable
fun AiChatScreen(
    initialDocId: String?,
    aiViewModel: AiViewModel,
    onOpenModelManager: () -> Unit,
    onOpenAssistant: (String?) -> Unit
) {
    val context = LocalContext.current
    val models by aiViewModel.models.collectAsStateWithLifecycle()
    val loadState by aiViewModel.engineLoadState.collectAsStateWithLifecycle()
    val conversations by aiViewModel.conversations.collectAsStateWithLifecycle()
    val messages by aiViewModel.activeMessages.collectAsStateWithLifecycle()
    val attachedDoc by aiViewModel.attachedDoc.collectAsStateWithLifecycle()
    val allDocs by aiViewModel.allDocuments.collectAsStateWithLifecycle()
    val streamingReply by aiViewModel.streamingReply.collectAsStateWithLifecycle()
    val isGenerating by aiViewModel.isGenerating.collectAsStateWithLifecycle()
    val routerNotice by aiViewModel.routerNotice.collectAsStateWithLifecycle()
    val manualModelId by aiViewModel.manualModelOverrideId.collectAsStateWithLifecycle()

    LaunchedEffect(initialDocId) {
        if (initialDocId != null) aiViewModel.attachDocument(initialDocId)
    }

    var inputText by remember { mutableStateOf("") }
    var showDocPicker by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }

    val installedModels = remember(models) { models.filter { it.isInstalled } }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = stringResource(R.string.ai_chat_title),
                actions = {
                    IconButton(onClick = { showHistoryDialog = true }) {
                        Icon(Icons.Default.History, contentDescription = "Conversations")
                    }
                    IconButton(onClick = { aiViewModel.startNewConversation() }) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.ai_new_chat))
                    }
                    IconButton(
                        onClick = onOpenModelManager,
                        modifier = Modifier.testTag("ai_open_models_btn")
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = stringResource(R.string.ai_model_manager_title))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Engine Status & Assistant shortcut bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showModelPicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val activeLabel = when (val st = loadState) {
                            is EngineLoadState.Ready -> "${st.model.name} (${st.backendLabel})"
                            is EngineLoadState.Loading -> "Loading ${st.modelName}…"
                            is EngineLoadState.Error -> st.message
                            EngineLoadState.Idle -> {
                                installedModels.firstOrNull { it.id == manualModelId }?.name
                                    ?: installedModels.firstOrNull()?.name
                                    ?: stringResource(R.string.ai_status_not_installed)
                            }
                        }
                        Icon(
                            Icons.Default.Memory,
                            contentDescription = null,
                            tint = if (loadState is EngineLoadState.Ready) EmeraldSuccess else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(activeLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.weight(1f))
                    }
                }
                OutlinedButton(
                    onClick = { onOpenAssistant(attachedDoc?.id) },
                    modifier = Modifier.testTag("ai_open_assistant_btn")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.ai_assistant_title), maxLines = 1)
                }
            }

            if (installedModels.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.ai_no_model_prompt), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = onOpenModelManager) {
                            Text(stringResource(R.string.ai_model_manager_title))
                        }
                    }
                }
            }

            routerNotice?.let { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (attachedDoc != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(attachedDoc!!.title, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { aiViewModel.attachDocument(null) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Messages List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty() && streamingReply.isBlank()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Default.AutoAwesome,
                            message = stringResource(R.string.ai_chat_title),
                            actionLabel = stringResource(R.string.ai_attach_doc),
                            onAction = { showDocPicker = true }
                        )
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        val isUser = msg.role == "USER"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(0.88f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = msg.content,
                                        color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (!isUser) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = msg.modelUsed.orEmpty(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            IconButton(
                                                onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("MAMO AI", msg.content))
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.action_copy), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (streamingReply.isNotBlank()) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            ) {
                                Text(
                                    text = streamingReply,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isGenerating) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Input Dock
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = { showDocPicker = true }) {
                    Icon(Icons.Default.AttachFile, contentDescription = stringResource(R.string.ai_attach_doc))
                }
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(stringResource(R.string.ai_chat_title)) },
                    maxLines = 4,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input")
                )
                if (isGenerating) {
                    IconButton(onClick = { aiViewModel.stopGeneration() }) {
                        Icon(Icons.Default.Stop, contentDescription = stringResource(R.string.ai_stop_gen), tint = MaterialTheme.colorScheme.error)
                    }
                } else {
                    IconButton(
                        onClick = {
                            val txt = inputText
                            inputText = ""
                            aiViewModel.sendChatMessage(txt)
                        },
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier.testTag("ai_chat_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    if (showDocPicker) {
        AlertDialog(
            onDismissRequest = { showDocPicker = false },
            title = { Text(stringResource(R.string.ai_attach_doc)) },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allDocs, key = { it.id }) { doc ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    aiViewModel.attachDocument(doc.id)
                                    showDocPicker = false
                                }
                        ) {
                            Text(doc.title, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDocPicker = false }) { Text(stringResource(R.string.action_close)) } }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Saved Conversations") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(conversations, key = { it.id }) { conv ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    aiViewModel.selectConversation(conv.id)
                                    showHistoryDialog = false
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(conv.title, modifier = Modifier.weight(1f), maxLines = 1)
                            IconButton(onClick = { aiViewModel.deleteConversation(conv.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text(stringResource(R.string.action_close)) } }
        )
    }

    if (showModelPicker) {
        AlertDialog(
            onDismissRequest = { showModelPicker = false },
            title = { Text(stringResource(R.string.ai_model_manager_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = {
                            aiViewModel.selectManualModel(null)
                            showModelPicker = false
                        },
                        label = { Text("Auto (AI Task Router)") }
                    )
                    installedModels.forEach { m ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    aiViewModel.selectManualModel(m.id)
                                    showModelPicker = false
                                }
                        ) {
                            Text("${m.name} [${m.tier}]", modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showModelPicker = false
                    onOpenModelManager()
                }) { Text(stringResource(R.string.ai_model_manager_title)) }
            }
        )
    }
}

@Composable
fun AiDocumentAssistantScreen(
    initialDocId: String?,
    aiViewModel: AiViewModel,
    onBack: () -> Unit,
    onOpenModelManager: () -> Unit
) {
    val context = LocalContext.current
    val attachedOcr by aiViewModel.attachedOcrText.collectAsStateWithLifecycle()
    val output by aiViewModel.assistantOutput.collectAsStateWithLifecycle()
    val chunkStatus by aiViewModel.chunkProgressText.collectAsStateWithLifecycle()
    val isGenerating by aiViewModel.isGenerating.collectAsStateWithLifecycle()
    val routerNotice by aiViewModel.routerNotice.collectAsStateWithLifecycle()

    LaunchedEffect(initialDocId) {
        if (initialDocId != null) aiViewModel.attachDocument(initialDocId)
    }

    var primaryText by remember(attachedOcr) { mutableStateOf(attachedOcr) }
    var secondaryText by remember { mutableStateOf("") }
    var selectedTool by remember { mutableStateOf(DocumentAssistantTool.SUMMARIZE) }
    var outputArabic by remember { mutableStateOf(Locale.getDefault().language == "ar") }

    val toolList = listOf(
        DocumentAssistantTool.SUMMARIZE to R.string.ai_tool_summarize,
        DocumentAssistantTool.EXPLAIN to R.string.ai_tool_explain,
        DocumentAssistantTool.EXTRACT_DATA to R.string.ai_tool_extract_data,
        DocumentAssistantTool.EXTRACT_NAMES_DATES to R.string.ai_tool_names_dates,
        DocumentAssistantTool.COMPARE_DOCUMENTS to R.string.ai_tool_compare,
        DocumentAssistantTool.TRANSLATE_AR_EN to R.string.ai_tool_translate,
        DocumentAssistantTool.REWRITE_TEXT to R.string.ai_tool_rewrite,
        DocumentAssistantTool.CORRECT_GRAMMAR to R.string.ai_tool_grammar,
        DocumentAssistantTool.CREATE_OFFICIAL_LETTER to R.string.ai_tool_official_letter,
        DocumentAssistantTool.GENERATE_REPORT to R.string.ai_tool_report
    )

    Scaffold(
        topBar = {
            MamoTopBar(
                title = stringResource(R.string.ai_assistant_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenModelManager) {
                        Icon(Icons.Default.Memory, contentDescription = stringResource(R.string.ai_model_manager_title))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(toolList) { (tool, labelRes) ->
                    FilterChip(
                        selected = selectedTool == tool,
                        onClick = { selectedTool = tool },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.ocr_lang_ar), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = outputArabic, onCheckedChange = { outputArabic = it })
            }

            OutlinedTextField(
                value = primaryText,
                onValueChange = { primaryText = it },
                label = { Text("Document / Source Text") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedTool == DocumentAssistantTool.COMPARE_DOCUMENTS) {
                OutlinedTextField(
                    value = secondaryText,
                    onValueChange = { secondaryText = it },
                    label = { Text("Second Document Text") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { aiViewModel.runAssistantTool(selectedTool, primaryText, secondaryText, outputArabic) },
                    enabled = primaryText.isNotBlank() && !isGenerating,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(toolList.first { it.first == selectedTool }.second), maxLines = 1)
                }
                if (isGenerating) {
                    OutlinedButton(onClick = { aiViewModel.stopGeneration() }) {
                        Text(stringResource(R.string.ai_stop_gen))
                    }
                }
            }

            routerNotice?.let {
                Text(stringResource(R.string.ai_router_label, it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            chunkStatus?.let {
                Text(stringResource(R.string.ai_chunk_notice, it.substringAfter("/").trim().toIntOrNull() ?: 1), style = MaterialTheme.typography.labelSmall)
            }
            if (isGenerating) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

            if (output.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Result", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("MAMO Assistant", output))
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.action_copy))
                            }
                        }
                        Text(output, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
