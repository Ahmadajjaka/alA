package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.database.entities.FolderEntity
import com.example.pdf.reader.PdfReaderEngine
import com.example.ui.components.DocumentRowCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MamoTopBar
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.viewmodel.DocSortOrder
import com.example.ui.viewmodel.DocTypeFilter
import com.example.ui.viewmodel.DocumentViewModel
import com.example.utils.Formatters
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun DocumentsArchiveScreen(
    initialCategoryId: String?,
    documentViewModel: DocumentViewModel,
    onOpenDocument: (String) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenScanner: () -> Unit,
    onImageToScan: () -> Unit
) {
    val context = LocalContext.current
    val docs by documentViewModel.filteredDocuments.collectAsStateWithLifecycle()
    val folders by documentViewModel.folders.collectAsStateWithLifecycle()
    val categories by documentViewModel.categories.collectAsStateWithLifecycle()
    val favIds by documentViewModel.favoriteIds.collectAsStateWithLifecycle()
    val sortOrder by documentViewModel.sortOrder.collectAsStateWithLifecycle()
    val typeFilter by documentViewModel.typeFilter.collectAsStateWithLifecycle()
    val selectedCategory by documentViewModel.selectedCategoryId.collectAsStateWithLifecycle()
    val isArabic = Locale.getDefault().language == "ar"

    LaunchedEffect(initialCategoryId) {
        if (initialCategoryId != null) {
            documentViewModel.setSelectedCategory(initialCategoryId)
        }
    }

    var sortMenuOpen by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    val selectedDocIds = remember { mutableStateListOf<String>() }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = if (selectionMode) stringResource(R.string.archive_selected_count, selectedDocIds.size)
                else stringResource(R.string.archive_title),
                actions = {
                    IconButton(
                        onClick = onImageToScan,
                        modifier = Modifier.testTag("archive_image_to_scan_btn")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = stringResource(R.string.quick_image_to_scan))
                    }
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.smart_search_title))
                    }
                    IconButton(onClick = {
                        selectionMode = !selectionMode
                        if (!selectionMode) selectedDocIds.clear()
                    }) {
                        Icon(Icons.Default.SelectAll, contentDescription = "Select")
                    }
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.Default.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            listOf(
                                DocSortOrder.NEWEST to R.string.sort_newest,
                                DocSortOrder.OLDEST to R.string.sort_oldest,
                                DocSortOrder.NAME to R.string.sort_name,
                                DocSortOrder.SIZE to R.string.sort_size
                            ).forEach { (ord, res) ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(res)) },
                                    onClick = {
                                        documentViewModel.setSortOrder(ord)
                                        sortMenuOpen = false
                                    },
                                    trailingIcon = {
                                        if (sortOrder == ord) Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showNewFolderDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_new_folder))
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Batch action bar
            if (selectionMode && selectedDocIds.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showMoveFolderDialog = true }) {
                            Icon(Icons.Default.DriveFileMove, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_move))
                        }
                        TextButton(onClick = {
                            selectedDocIds.toList().forEach { documentViewModel.moveToTrash(it) }
                            selectedDocIds.clear()
                            selectionMode = false
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Type Filters
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val filters = listOf(
                    DocTypeFilter.ALL to R.string.filter_all,
                    DocTypeFilter.PDF to R.string.filter_pdf,
                    DocTypeFilter.IMAGE to R.string.filter_image,
                    DocTypeFilter.ENCRYPTED to R.string.filter_encrypted
                )
                items(filters) { (filter, res) ->
                    FilterChip(
                        selected = typeFilter == filter,
                        onClick = { documentViewModel.setTypeFilter(filter) },
                        label = { Text(stringResource(res)) }
                    )
                }
            }

            // Category Filter Pills
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { documentViewModel.setSelectedCategory(null) },
                        label = { Text(stringResource(R.string.archive_all_docs)) }
                    )
                }
                items(categories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.id,
                        onClick = { documentViewModel.setSelectedCategory(cat.id) },
                        label = { Text(if (isArabic) cat.nameAr else cat.nameEn) }
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (folders.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.archive_folders),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(folders, key = { it.id }) { folder ->
                                Surface(
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onOpenFolder(folder.id) },
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.Folder, contentDescription = null, tint = Color(folder.colorHex))
                                        Text(folder.name, style = MaterialTheme.typography.titleSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                if (docs.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Default.Folder,
                            message = stringResource(R.string.archive_empty),
                            actionLabel = stringResource(R.string.quick_scan),
                            onAction = onOpenScanner
                        )
                    }
                } else {
                    items(docs, key = { it.id }) { doc ->
                        val isSelected = doc.id in selectedDocIds
                        DocumentRowCard(
                            doc = doc,
                            isFavorite = doc.id in favIds,
                            selectionMode = selectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (selectionMode) {
                                    if (isSelected) selectedDocIds.remove(doc.id) else selectedDocIds.add(doc.id)
                                } else {
                                    onOpenDocument(doc.id)
                                }
                            },
                            onToggleFavorite = { documentViewModel.toggleFavorite(doc.id) }
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(stringResource(R.string.action_new_folder)) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text(stringResource(R.string.archive_folders)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    documentViewModel.createFolder(newFolderName, selectedCategory)
                    newFolderName = ""
                    showNewFolderDialog = false
                }) { Text(stringResource(R.string.action_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    if (showMoveFolderDialog) {
        MoveToFolderDialog(
            folders = folders,
            onDismiss = { showMoveFolderDialog = false },
            onSelect = { folder ->
                selectedDocIds.toList().forEach {
                    documentViewModel.moveDocument(it, folder.id, folder.categoryId)
                }
                selectedDocIds.clear()
                selectionMode = false
                showMoveFolderDialog = false
            }
        )
    }
}

@Composable
fun FolderDetailsScreen(
    folderId: String,
    documentViewModel: DocumentViewModel,
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit
) {
    val folder by documentViewModel.observeFolder(folderId).collectAsStateWithLifecycle(initialValue = null)
    val docs by documentViewModel.observeDocumentsInFolder(folderId).collectAsStateWithLifecycle(initialValue = emptyList())
    val favIds by documentViewModel.favoriteIds.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            MamoTopBar(
                title = folder?.name ?: stringResource(R.string.folder_details_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        documentViewModel.deleteFolder(folderId)
                        onBack()
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            )
        }
    ) { padding ->
        if (docs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyStatePanel(
                    icon = Icons.Default.Folder,
                    message = stringResource(R.string.archive_empty)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(docs, key = { it.id }) { doc ->
                    DocumentRowCard(
                        doc = doc,
                        isFavorite = doc.id in favIds,
                        onClick = { onOpenDocument(doc.id) },
                        onToggleFavorite = { documentViewModel.toggleFavorite(doc.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentViewerScreen(
    docId: String,
    documentViewModel: DocumentViewModel,
    onBack: () -> Unit,
    onOpenOcr: (String) -> Unit,
    onOpenPdfStudio: (String) -> Unit,
    onOpenPrintStudio: (String) -> Unit,
    onSendToAi: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val doc by documentViewModel.observeDocument(docId).collectAsStateWithLifecycle(initialValue = null)
    val extracted by documentViewModel.observeExtractedText(docId).collectAsStateWithLifecycle(initialValue = null)
    val keywords by documentViewModel.observeKeywords(docId).collectAsStateWithLifecycle(initialValue = emptyList())
    val categories by documentViewModel.categories.collectAsStateWithLifecycle()
    val folders by documentViewModel.folders.collectAsStateWithLifecycle()
    val favIds by documentViewModel.favoriteIds.collectAsStateWithLifecycle()
    val isArabic = Locale.getDefault().language == "ar"

    LaunchedEffect(docId) { documentViewModel.markOpened(docId) }

    var activeTab by remember { mutableIntStateOf(0) }
    var previewBmp by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }

    val exportSafLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(doc?.mimeType ?: "application/octet-stream")
    ) { uri ->
        if (uri != null) {
            documentViewModel.exportToSaf(docId, uri) { }
        }
    }

    LaunchedEffect(doc?.filePath, doc?.isEncrypted) {
        val current = doc ?: return@LaunchedEffect
        val readable = documentViewModel.prepareReadableFile(current.filePath)
        previewBmp = if (current.docType == "PDF" || current.mimeType == "application/pdf") {
            PdfReaderEngine().renderPage(readable, 0, targetWidthPx = 1200).getOrNull()
        } else {
            android.graphics.BitmapFactory.decodeFile(readable.absolutePath)
        }
    }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = doc?.title ?: stringResource(R.string.viewer_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = { documentViewModel.toggleFavorite(docId) }) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = stringResource(R.string.action_favorite),
                            tint = if (docId in favIds) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        val current = doc ?: return@IconButton
                        scope.launch {
                            val readable = documentViewModel.prepareReadableFile(current.filePath)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                readable
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = current.mimeType
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, current.title))
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.action_share))
                    }
                }
            )
        }
    ) { padding ->
        val currentDoc = doc
        if (currentDoc == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.archive_empty))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                TabRow(selectedTabIndex = activeTab) {
                    Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text(stringResource(R.string.viewer_tab_preview)) })
                    Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text(stringResource(R.string.viewer_tab_ocr)) })
                    Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text(stringResource(R.string.viewer_tab_details)) })
                }

                when (activeTab) {
                    0 -> {
                        val transState = rememberTransformableState { zoomChange, panChange, _ ->
                            scale = (scale * zoomChange).coerceIn(1f, 4f)
                            offset += panChange
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.large)
                                    .background(Color.Black)
                                    .transformable(transState),
                                contentAlignment = Alignment.Center
                            ) {
                                previewBmp?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = currentDoc.title,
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
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onOpenOcr(docId) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.TextFields, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.ocr_title), maxLines = 1)
                                }
                                if (currentDoc.docType == "PDF" || currentDoc.mimeType == "application/pdf") {
                                    OutlinedButton(
                                        onClick = { onOpenPdfStudio(docId) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.viewer_open_pdf_studio), maxLines = 1)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onSendToAi(docId) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.quick_ai), maxLines = 1)
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { onOpenPrintStudio(docId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("viewer_print_studio_btn")
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.editor_design_print_paper))
                            }
                        }
                    }

                    1 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    text = extracted?.fullText?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.ocr_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(16.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onOpenOcr(docId) }, modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.ocr_run))
                                }
                                OutlinedButton(onClick = { onSendToAi(docId) }, modifier = Modifier.weight(1f)) {
                                    Text(stringResource(R.string.ocr_send_ai))
                                }
                            }
                        }
                    }

                    else -> {
                        var titleEdit by remember(currentDoc.title) { mutableStateOf(currentDoc.title) }
                        var dateEdit by remember(currentDoc.documentDate) { mutableStateOf(currentDoc.documentDate.orEmpty()) }
                        var notesEdit by remember(currentDoc.notes) { mutableStateOf(currentDoc.notes) }
                        var kwEdit by remember(keywords) { mutableStateOf(keywords.joinToString(", ") { it.keyword }) }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(
                                            if (currentDoc.isEncrypted) Icons.Default.Lock else Icons.Default.LockOpen,
                                            contentDescription = null,
                                            tint = if (currentDoc.isEncrypted) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            if (currentDoc.isEncrypted) stringResource(R.string.badge_encrypted)
                                            else stringResource(R.string.badge_unencrypted),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                    TextButton(onClick = { documentViewModel.toggleEncryption(docId) }) {
                                        Text(
                                            if (currentDoc.isEncrypted) stringResource(R.string.action_decrypt)
                                            else stringResource(R.string.action_encrypt)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = titleEdit,
                                onValueChange = { titleEdit = it },
                                label = { Text(stringResource(R.string.editor_doc_name_label)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = dateEdit,
                                onValueChange = { dateEdit = it },
                                label = { Text(stringResource(R.string.viewer_doc_date_label)) },
                                placeholder = { Text("2026-12-04") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = kwEdit,
                                onValueChange = { kwEdit = it },
                                label = { Text(stringResource(R.string.viewer_keywords_label)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = notesEdit,
                                onValueChange = { notesEdit = it },
                                label = { Text(stringResource(R.string.viewer_notes_label)) },
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    documentViewModel.updateMetadata(
                                        docId = docId,
                                        title = titleEdit,
                                        categoryId = currentDoc.categoryId,
                                        folderId = currentDoc.folderId,
                                        docDate = dateEdit,
                                        notes = notesEdit,
                                        keywordsCsv = kwEdit
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.action_save))
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showMoveDialog = true }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.DriveFileMove, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_move), maxLines = 1)
                                }
                                OutlinedButton(onClick = { documentViewModel.duplicateDocument(docId) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_duplicate), maxLines = 1)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val ext = if (currentDoc.mimeType == "application/pdf") ".pdf" else ".jpg"
                                        exportSafLauncher.launch("${Formatters.sanitizeFileName(currentDoc.title)}$ext")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.SaveAlt, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_export_saf), maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        documentViewModel.moveToTrash(docId)
                                        onBack()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMoveDialog) {
        MoveToFolderDialog(
            folders = folders,
            onDismiss = { showMoveDialog = false },
            onSelect = { folder ->
                documentViewModel.moveDocument(docId, folder.id, folder.categoryId)
                showMoveDialog = false
            }
        )
    }
}

@Composable
fun FavoritesScreen(
    documentViewModel: DocumentViewModel,
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit
) {
    val favs by documentViewModel.favoriteDocs.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.favorites_title), onBack = onBack) }
    ) { padding ->
        if (favs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyStatePanel(Icons.Default.Star, stringResource(R.string.favorites_empty))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(favs, key = { it.id }) { doc ->
                    DocumentRowCard(
                        doc = doc,
                        isFavorite = true,
                        onClick = { onOpenDocument(doc.id) },
                        onToggleFavorite = { documentViewModel.toggleFavorite(doc.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun TrashScreen(
    documentViewModel: DocumentViewModel,
    onBack: () -> Unit
) {
    val trashed by documentViewModel.trashedDocs.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            MamoTopBar(
                title = stringResource(R.string.trash_title),
                onBack = onBack,
                actions = {
                    if (trashed.isNotEmpty()) {
                        TextButton(onClick = { documentViewModel.emptyTrash() }) {
                            Text(stringResource(R.string.trash_empty_all), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (trashed.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyStatePanel(Icons.Default.Delete, stringResource(R.string.trash_empty))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(trashed, key = { it.id }) { doc ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${doc.docType} • ${Formatters.formatBytes(doc.fileSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { documentViewModel.restoreFromTrash(doc.id) }) {
                                Icon(Icons.Default.RestoreFromTrash, contentDescription = stringResource(R.string.trash_restore), tint = EmeraldSuccess)
                            }
                            IconButton(onClick = { documentViewModel.deletePermanently(doc.id) }) {
                                Icon(Icons.Default.DeleteForever, contentDescription = stringResource(R.string.trash_delete_forever), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SmartSearchScreen(
    documentViewModel: DocumentViewModel,
    onBack: () -> Unit,
    onOpenDocument: (String) -> Unit
) {
    val query by documentViewModel.searchQuery.collectAsStateWithLifecycle()
    val results by documentViewModel.searchResults.collectAsStateWithLifecycle()
    val favIds by documentViewModel.favoriteIds.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { MamoTopBar(title = stringResource(R.string.smart_search_title), onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { documentViewModel.setSearchQuery(it) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_search_input")
            )
            Text(
                text = stringResource(R.string.smart_search_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(results, key = { it.id }) { doc ->
                    DocumentRowCard(
                        doc = doc,
                        isFavorite = doc.id in favIds,
                        onClick = { onOpenDocument(doc.id) },
                        onToggleFavorite = { documentViewModel.toggleFavorite(doc.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MoveToFolderDialog(
    folders: List<FolderEntity>,
    onDismiss: () -> Unit,
    onSelect: (FolderEntity) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.action_move)) },
        text = {
            if (folders.isEmpty()) {
                Text(stringResource(R.string.archive_empty))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelect(folder) },
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null)
                                Text(folder.name)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    )
}
