package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MamoTopBar
import com.example.ui.components.SignaturePadDialog
import com.example.ui.theme.CyanAccent
import com.example.ui.viewmodel.PdfStudioViewModel
import com.example.utils.Formatters

@Composable
fun PdfStudioScreen(
    initialDocId: String?,
    pdfViewModel: PdfStudioViewModel,
    onBack: () -> Unit,
    onOpenTools: (String?) -> Unit,
    onOpenPrintStudio: (String?) -> Unit
) {
    val activeDoc by pdfViewModel.activeDoc.collectAsStateWithLifecycle()
    val allDocs by pdfViewModel.pdfDocuments.collectAsStateWithLifecycle()
    val pageCount by pdfViewModel.pageCount.collectAsStateWithLifecycle()
    val currentPageIdx by pdfViewModel.currentPageIndex.collectAsStateWithLifecycle()
    val pageBmp by pdfViewModel.currentPageBitmap.collectAsStateWithLifecycle()
    val searchHits by pdfViewModel.searchHits.collectAsStateWithLifecycle()
    val isBusy by pdfViewModel.isBusy.collectAsStateWithLifecycle()
    val opMsg by pdfViewModel.operationMessage.collectAsStateWithLifecycle()

    val pdfOnly = remember(allDocs) {
        allDocs.filter { it.docType == "PDF" || it.mimeType == "application/pdf" }
    }

    LaunchedEffect(initialDocId) {
        if (initialDocId != null) {
            pdfViewModel.openDocument(initialDocId)
        } else if (activeDoc == null && pdfOnly.isNotEmpty()) {
            pdfViewModel.openDocument(pdfOnly.first().id)
        }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var searchQuery by remember { mutableStateOf("") }
    var jumpInput by remember { mutableStateOf("") }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showPickerDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            pdfViewModel.exportActivePdfToSaf(uri) { }
        }
    }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = activeDoc?.title ?: stringResource(R.string.pdf_studio_title),
                onBack = onBack,
                actions = {
                    if (activeDoc != null) {
                        IconButton(
                            onClick = { onOpenPrintStudio(activeDoc?.id) },
                            modifier = Modifier.testTag("pdf_open_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = stringResource(R.string.print_studio_title))
                        }
                        IconButton(onClick = {
                            exportLauncher.launch("${Formatters.sanitizeFileName(activeDoc!!.title)}.pdf")
                        }) {
                            Icon(Icons.Default.SaveAlt, contentDescription = stringResource(R.string.action_export_saf))
                        }
                    }
                    IconButton(
                        onClick = { onOpenTools(activeDoc?.id) },
                        modifier = Modifier.testTag("pdf_open_tools_btn")
                    ) {
                        Icon(Icons.Default.Build, contentDescription = stringResource(R.string.pdf_tools_title))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            opMsg?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.pdf_operation_success, msg), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pdfViewModel.clearMessage() }) { Text(stringResource(R.string.action_close)) }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showPickerDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pdf_select_file), maxLines = 1)
                }
                Button(
                    onClick = { onOpenTools(activeDoc?.id) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Build, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pdf_tools_title), maxLines = 1)
                }
            }

            if (activeDoc == null || pageCount == 0) {
                EmptyStatePanel(
                    icon = Icons.Default.PictureAsPdf,
                    message = stringResource(R.string.pdf_select_file),
                    actionLabel = stringResource(R.string.pdf_tools_title),
                    onAction = { onOpenTools(null) }
                )
            } else {
                // In-PDF Text Search
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.pdf_search_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { pdfViewModel.searchInActivePdf(searchQuery) }) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.smart_search_title))
                    }
                }

                if (searchHits.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(searchHits) { hit ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.clickable { pdfViewModel.jumpToPage(hit.pageNumber) }
                            ) {
                                Text(
                                    text = "P.${hit.pageNumber}: ${hit.snippet.take(24)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Zoomable PDF Page Canvas
                val transState = rememberTransformableState { zoomChange, panChange, _ ->
                    scale = (scale * zoomChange).coerceIn(1f, 4f)
                    offset += panChange
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(MaterialTheme.shapes.large)
                        .background(Color(0xFF0A1220))
                        .transformable(transState),
                    contentAlignment = Alignment.Center
                ) {
                    pageBmp?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF Page ${currentPageIdx + 1}",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                ),
                            contentScale = ContentScale.Fit
                        )
                    }
                    if (isBusy) {
                        CircularProgressIndicator(color = CyanAccent)
                    }
                }

                // Page Navigator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { pdfViewModel.jumpToPage(currentPageIdx) },
                        enabled = currentPageIdx > 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous")
                    }
                    TextButton(onClick = { showJumpDialog = true }) {
                        Text(
                            stringResource(R.string.pdf_page_indicator, currentPageIdx + 1, pageCount),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    IconButton(
                        onClick = { pdfViewModel.jumpToPage(currentPageIdx + 2) },
                        enabled = currentPageIdx + 1 < pageCount
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next")
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text(stringResource(R.string.pdf_jump_page)) },
            text = {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { if (it.all(Char::isDigit)) jumpInput = it },
                    label = { Text("1 - $pageCount") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    jumpInput.toIntOrNull()?.let { pdfViewModel.jumpToPage(it) }
                    jumpInput = ""
                    showJumpDialog = false
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showPickerDialog) {
        AlertDialog(
            onDismissRequest = { showPickerDialog = false },
            title = { Text(stringResource(R.string.pdf_select_file)) },
            text = {
                if (pdfOnly.isEmpty()) {
                    Text(stringResource(R.string.archive_empty))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pdfOnly, key = { it.id }) { doc ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        pdfViewModel.openDocument(doc.id)
                                        showPickerDialog = false
                                    }
                            ) {
                                Text(
                                    "${doc.title} (${doc.pageCount}p)",
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPickerDialog = false }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }
}

@Composable
fun PdfToolsScreen(
    initialDocId: String?,
    pdfViewModel: PdfStudioViewModel,
    onBack: () -> Unit,
    onOpenPdfStudio: (String) -> Unit
) {
    val activeDoc by pdfViewModel.activeDoc.collectAsStateWithLifecycle()
    val allDocs by pdfViewModel.pdfDocuments.collectAsStateWithLifecycle()
    val pageCount by pdfViewModel.pageCount.collectAsStateWithLifecycle()
    val currentPageIdx by pdfViewModel.currentPageIndex.collectAsStateWithLifecycle()
    val isBusy by pdfViewModel.isBusy.collectAsStateWithLifecycle()
    val opMsg by pdfViewModel.operationMessage.collectAsStateWithLifecycle()

    LaunchedEffect(initialDocId) {
        if (initialDocId != null && activeDoc?.id != initialDocId) {
            pdfViewModel.openDocument(initialDocId)
        }
    }

    val pdfOnly = remember(allDocs) {
        allDocs.filter { it.docType == "PDF" || it.mimeType == "application/pdf" }
    }

    var showMergeDialog by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var showPagesInputDialog by remember { mutableStateOf<String?>(null) } // "EXTRACT", "DELETE", "ROTATE", "REORDER"
    var showTextInputDialog by remember { mutableStateOf<String?>(null) } // "TEXT", "WATERMARK"
    var showSignaturePad by remember { mutableStateOf(false) }

    val imagesToPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            pdfViewModel.convertUrisToPdf(uris, "Images_${System.currentTimeMillis() / 1000}") { newId ->
                onOpenPdfStudio(newId)
            }
        }
    }

    val imageOverlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && activeDoc != null) {
            pdfViewModel.addImageOverlayToActive(
                pageOneBased = currentPageIdx + 1,
                imageUri = uri,
                outputTitle = "${activeDoc!!.title} (Stamped)"
            )
        }
    }

    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.pdf_tools_title), onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isBusy) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }
            opMsg?.let { msg ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            stringResource(R.string.pdf_operation_success, msg),
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            item {
                Text(
                    text = activeDoc?.let { "${it.title} ($pageCount pages)" }
                        ?: stringResource(R.string.pdf_select_file),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val tools = listOf(
                Triple(R.string.pdf_tool_merge, Icons.Default.MergeType) { showMergeDialog = true },
                Triple(R.string.pdf_tool_images_to_pdf, Icons.Default.AddPhotoAlternate) {
                    imagesToPdfLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                Triple(R.string.pdf_tool_split, Icons.Default.CallSplit) { if (activeDoc != null) showSplitDialog = true },
                Triple(R.string.pdf_tool_extract, Icons.Default.ContentCut) { if (activeDoc != null) showPagesInputDialog = "EXTRACT" },
                Triple(R.string.pdf_tool_delete_pages, Icons.Default.DeleteSweep) { if (activeDoc != null) showPagesInputDialog = "DELETE" },
                Triple(R.string.pdf_tool_rotate, Icons.Default.RotateRight) { if (activeDoc != null) showPagesInputDialog = "ROTATE" },
                Triple(R.string.pdf_tool_reorder, Icons.Default.SwapVert) { if (activeDoc != null) showPagesInputDialog = "REORDER" },
                Triple(R.string.pdf_tool_add_image, Icons.Default.AddPhotoAlternate) {
                    if (activeDoc != null) {
                        imageOverlayLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                },
                Triple(R.string.pdf_tool_add_text, Icons.Default.TextFields) { if (activeDoc != null) showTextInputDialog = "TEXT" },
                Triple(R.string.pdf_tool_signature, Icons.Default.Draw) { if (activeDoc != null) showSignaturePad = true },
                Triple(R.string.pdf_tool_watermark, Icons.Default.WaterDrop) { if (activeDoc != null) showTextInputDialog = "WATERMARK" },
                Triple(R.string.pdf_tool_page_numbers, Icons.Default.FormatListNumbered) {
                    val d = activeDoc
                    if (d != null) pdfViewModel.addPageNumbersToActive("${d.title} (Numbered)")
                },
                Triple(R.string.pdf_tool_compress, Icons.Default.Compress) {
                    val d = activeDoc
                    if (d != null) pdfViewModel.compressActivePdf("${d.title} (Compressed)")
                }
            )

            items(tools) { (titleRes, icon, action) ->
                PdfToolRow(
                    title = stringResource(titleRes),
                    icon = icon,
                    enabled = titleRes == R.string.pdf_tool_merge || titleRes == R.string.pdf_tool_images_to_pdf || activeDoc != null,
                    onClick = action
                )
            }
        }
    }

    if (showMergeDialog) {
        val selectedIds = remember { mutableStateListOf<String>() }
        var mergeTitle by remember { mutableStateOf("Merged_${System.currentTimeMillis() / 1000}") }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = { Text(stringResource(R.string.pdf_tool_merge)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mergeTitle,
                        onValueChange = { mergeTitle = it },
                        label = { Text(stringResource(R.string.editor_doc_name_label)) },
                        singleLine = true
                    )
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(pdfOnly, key = { it.id }) { doc ->
                            val checked = doc.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (checked) selectedIds.remove(doc.id) else selectedIds.add(doc.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    if (checked) selectedIds.remove(doc.id) else selectedIds.add(doc.id)
                                })
                                Text("${doc.title} (${doc.pageCount}p)", maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pdfViewModel.mergeDocuments(selectedIds.toList(), mergeTitle)
                        showMergeDialog = false
                    },
                    enabled = selectedIds.size >= 2
                ) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { showMergeDialog = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (showSplitDialog && activeDoc != null) {
        var pagesPerPart by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showSplitDialog = false },
            title = { Text(stringResource(R.string.pdf_tool_split)) },
            text = {
                OutlinedTextField(
                    value = pagesPerPart,
                    onValueChange = { if (it.all(Char::isDigit)) pagesPerPart = it },
                    label = { Text("Pages per split file (1-$pageCount)") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    val count = (pagesPerPart.toIntOrNull() ?: 1).coerceIn(1, pageCount.coerceAtLeast(1))
                    pdfViewModel.splitActivePdf(count)
                    showSplitDialog = false
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { showSplitDialog = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (showPagesInputDialog != null && activeDoc != null) {
        val mode = showPagesInputDialog!!
        var pagesInput by remember {
            mutableStateOf(
                if (mode == "REORDER") (1..pageCount).reversed().joinToString(",")
                else "1"
            )
        }
        AlertDialog(
            onDismissRequest = { showPagesInputDialog = null },
            title = {
                Text(
                    when (mode) {
                        "EXTRACT" -> stringResource(R.string.pdf_tool_extract)
                        "DELETE" -> stringResource(R.string.pdf_tool_delete_pages)
                        "ROTATE" -> stringResource(R.string.pdf_tool_rotate)
                        else -> stringResource(R.string.pdf_tool_reorder)
                    }
                )
            },
            text = {
                OutlinedTextField(
                    value = pagesInput,
                    onValueChange = { pagesInput = it },
                    label = { Text("Pages (e.g. 1,2,3 out of $pageCount)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = pagesInput.split(",", " ").mapNotNull { it.trim().toIntOrNull() }
                        .filter { it in 1..pageCount }
                    if (parsed.isNotEmpty()) {
                        when (mode) {
                            "EXTRACT" -> pdfViewModel.extractPagesFromActive(parsed, "${activeDoc!!.title} (Extracted)")
                            "DELETE" -> pdfViewModel.deletePagesFromActive(parsed.toSet(), "${activeDoc!!.title} (Trimmed)")
                            "ROTATE" -> pdfViewModel.rotatePagesInActive(parsed.toSet(), 90, "${activeDoc!!.title} (Rotated)")
                            "REORDER" -> pdfViewModel.reorderPagesInActive(parsed, "${activeDoc!!.title} (Reordered)")
                        }
                    }
                    showPagesInputDialog = null
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { showPagesInputDialog = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (showTextInputDialog != null && activeDoc != null) {
        val mode = showTextInputDialog!!
        var txt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextInputDialog = null },
            title = {
                Text(
                    if (mode == "WATERMARK") stringResource(R.string.pdf_tool_watermark)
                    else stringResource(R.string.pdf_tool_add_text)
                )
            },
            text = {
                OutlinedTextField(
                    value = txt,
                    onValueChange = { txt = it },
                    label = { Text("Text (Arabic / English)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (txt.isNotBlank()) {
                        if (mode == "WATERMARK") {
                            pdfViewModel.addWatermarkToActive(txt, "${activeDoc!!.title} (Watermarked)")
                        } else {
                            pdfViewModel.addTextNoteToActive(currentPageIdx + 1, txt, "${activeDoc!!.title} (Annotated)")
                        }
                    }
                    showTextInputDialog = null
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = { TextButton(onClick = { showTextInputDialog = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }

    if (showSignaturePad && activeDoc != null) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onConfirm = { strokes, w, h ->
                pdfViewModel.addSignatureToActive(
                    pageOneBased = currentPageIdx + 1,
                    strokes = strokes,
                    canvasW = w,
                    canvasH = h,
                    outputTitle = "${activeDoc!!.title} (Signed)"
                )
                showSignaturePad = false
            }
        )
    }
}

@Composable
private fun PdfToolRow(
    title: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (enabled) 1f else 0.45f),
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
