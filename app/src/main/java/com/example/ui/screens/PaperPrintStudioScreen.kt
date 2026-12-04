package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.pdf.design.MarginPreset
import com.example.pdf.design.MultiUpLayout
import com.example.pdf.design.PaperDesignTemplate
import com.example.pdf.design.PaperOrientation
import com.example.pdf.design.PaperSizePreset
import com.example.ui.components.MamoTopBar
import com.example.ui.theme.CyanAccent
import com.example.ui.viewmodel.PdfStudioViewModel
import com.example.ui.viewmodel.ScannerViewModel

@Composable
fun PaperPrintStudioScreen(
    initialDocId: String?,
    fromScannerSession: Boolean,
    pdfViewModel: PdfStudioViewModel,
    scannerViewModel: ScannerViewModel,
    onBack: () -> Unit,
    onSavedPdf: (String) -> Unit
) {
    val context = LocalContext.current
    val config by pdfViewModel.paperConfig.collectAsStateWithLifecycle()
    val previewBmp by pdfViewModel.previewSheetBitmap.collectAsStateWithLifecycle()
    val designTitle by pdfViewModel.designTitle.collectAsStateWithLifecycle()
    val sourceCount by pdfViewModel.designPageCount.collectAsStateWithLifecycle()
    val isBusy by pdfViewModel.isBusy.collectAsStateWithLifecycle()
    val opMsg by pdfViewModel.operationMessage.collectAsStateWithLifecycle()

    LaunchedEffect(initialDocId, fromScannerSession) {
        if (fromScannerSession) {
            val files = scannerViewModel.exportProcessedPageFiles()
            pdfViewModel.loadDesignSourceFromImages(files, "MAMO_Scan_${System.currentTimeMillis() / 1000}")
        } else if (initialDocId != null) {
            pdfViewModel.loadDesignSourceFromDocument(initialDocId)
        }
    }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = stringResource(R.string.print_studio_title),
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            pdfViewModel.saveStyledPdfToVault(designTitle) { newDocId ->
                                onSavedPdf(newDocId)
                            }
                        },
                        enabled = !isBusy && sourceCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("print_save_styled_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.print_save_styled_pdf), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            pdfViewModel.printStyledPdfNow(
                                activityContext = context,
                                jobTitle = designTitle
                            )
                        },
                        enabled = !isBusy && sourceCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("print_now_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.print_now), maxLines = 1)
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            opMsg?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.print_saved_msg, msg),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Live WYSIWYG Sheet Preview Card
            Text(
                text = stringResource(R.string.print_live_preview),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = MaterialTheme.shapes.large,
                color = Color(0xFF0E1728),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    previewBmp?.let { bmp ->
                        Surface(
                            shadowElevation = 10.dp,
                            shape = RoundedCornerShape(4.dp),
                            color = Color.White
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = stringResource(R.string.print_live_preview),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1))
                            )
                        }
                    }
                    if (isBusy) {
                        CircularProgressIndicator(color = CyanAccent)
                    }
                }
            }

            OutlinedTextField(
                value = designTitle,
                onValueChange = { pdfViewModel.updateDesignTitle(it) },
                label = { Text(stringResource(R.string.editor_doc_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // 1. Paper Size Presets
            SectionLabel(stringResource(R.string.print_paper_size))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val sizes = listOf(
                    PaperSizePreset.A4 to R.string.print_size_a4,
                    PaperSizePreset.LETTER to R.string.print_size_letter,
                    PaperSizePreset.LEGAL to R.string.print_size_legal,
                    PaperSizePreset.A5 to R.string.print_size_a5,
                    PaperSizePreset.RECEIPT to R.string.print_size_receipt,
                    PaperSizePreset.AUTO to R.string.print_size_auto
                )
                items(sizes) { (size, res) ->
                    FilterChip(
                        selected = config.paperSize == size,
                        onClick = { pdfViewModel.updatePaperConfig { it.copy(paperSize = size) } },
                        label = { Text(stringResource(res)) }
                    )
                }
            }

            // 2. Orientation & Multi-Up
            SectionLabel(stringResource(R.string.print_orientation))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val orientations = listOf(
                    PaperOrientation.AUTO to R.string.print_orient_auto,
                    PaperOrientation.PORTRAIT to R.string.print_orient_portrait,
                    PaperOrientation.LANDSCAPE to R.string.print_orient_landscape
                )
                items(orientations) { (orient, res) ->
                    FilterChip(
                        selected = config.orientation == orient,
                        onClick = { pdfViewModel.updatePaperConfig { it.copy(orientation = orient) } },
                        label = { Text(stringResource(res)) }
                    )
                }
            }

            SectionLabel(stringResource(R.string.print_multi_up))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val multiUps = listOf(
                    MultiUpLayout.ONE_UP to R.string.print_up_1,
                    MultiUpLayout.TWO_UP to R.string.print_up_2,
                    MultiUpLayout.FOUR_UP to R.string.print_up_4
                )
                items(multiUps) { (layout, res) ->
                    FilterChip(
                        selected = config.multiUp == layout,
                        onClick = { pdfViewModel.updatePaperConfig { it.copy(multiUp = layout) } },
                        label = { Text(stringResource(res)) }
                    )
                }
            }

            // 3. Margins
            SectionLabel(stringResource(R.string.print_margins))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val margins = listOf(
                    MarginPreset.NONE to R.string.print_margin_none,
                    MarginPreset.COMPACT to R.string.print_margin_compact,
                    MarginPreset.STANDARD to R.string.print_margin_standard,
                    MarginPreset.WIDE to R.string.print_margin_wide
                )
                items(margins) { (m, res) ->
                    FilterChip(
                        selected = config.marginPreset == m,
                        onClick = { pdfViewModel.updatePaperConfig { it.copy(marginPreset = m) } },
                        label = { Text(stringResource(res)) }
                    )
                }
            }

            // 4. Decorative Paper & Print Templates (8 Visual Cards)
            SectionLabel(stringResource(R.string.print_template))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val templates = listOf(
                    PaperDesignTemplate.PLAIN_CLEAN to R.string.print_tpl_plain,
                    PaperDesignTemplate.CLASSIC_LETTERHEAD to R.string.print_tpl_letterhead,
                    PaperDesignTemplate.EXECUTIVE_DOUBLE_FRAME to R.string.print_tpl_executive,
                    PaperDesignTemplate.MINIMAL_ACCENT_HEADER to R.string.print_tpl_minimal,
                    PaperDesignTemplate.LINED_NOTEBOOK to R.string.print_tpl_lined,
                    PaperDesignTemplate.DOTTED_GRID to R.string.print_tpl_dotted,
                    PaperDesignTemplate.CORNER_MARKS to R.string.print_tpl_corner_marks,
                    PaperDesignTemplate.OFFICIAL_BORDER to R.string.print_tpl_official
                )
                items(templates) { (tpl, res) ->
                    val selected = config.template == tpl
                    TemplateThumbnailCard(
                        template = tpl,
                        label = stringResource(res),
                        accentColor = Color(config.accentColorArgb),
                        selected = selected,
                        onClick = { pdfViewModel.updatePaperConfig { it.copy(template = tpl) } }
                    )
                }
            }

            // 5. Accent Color Swatches
            SectionLabel(stringResource(R.string.print_accent_color))
            val accentSwatches = listOf(
                AndroidColor.parseColor("#172945"),
                AndroidColor.parseColor("#101C32"),
                AndroidColor.parseColor("#0EA5E9"),
                AndroidColor.parseColor("#10B981"),
                AndroidColor.parseColor("#8B1E3F"),
                AndroidColor.parseColor("#B45309")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(accentSwatches) { argb ->
                    val selected = config.accentColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .clickable { pdfViewModel.updatePaperConfig { it.copy(accentColorArgb = argb) } },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // 6. Custom Header, Footer & Stamps
            OutlinedTextField(
                value = config.headerText,
                onValueChange = { txt -> pdfViewModel.updatePaperConfig { it.copy(headerText = txt) } },
                label = { Text(stringResource(R.string.print_header_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = config.footerText,
                onValueChange = { txt -> pdfViewModel.updatePaperConfig { it.copy(footerText = txt) } },
                label = { Text(stringResource(R.string.print_footer_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.print_page_numbers), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = config.showPageNumbers,
                    onCheckedChange = { checked -> pdfViewModel.updatePaperConfig { it.copy(showPageNumbers = checked) } }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.print_date_stamp), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = config.showDateStamp,
                    onCheckedChange = { checked -> pdfViewModel.updatePaperConfig { it.copy(showDateStamp = checked) } }
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun TemplateThumbnailCard(
    template: PaperDesignTemplate,
    label: String,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(102.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("print_tpl_${template.name.lowercase()}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) CyanAccent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp, 74.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    when (template) {
                        PaperDesignTemplate.PLAIN_CLEAN -> Unit
                        PaperDesignTemplate.CLASSIC_LETTERHEAD -> {
                            drawRect(accentColor, Offset.Zero, Size(size.width, 6f))
                            drawLine(accentColor, Offset(6f, 16f), Offset(size.width - 6f, 16f), 2f)
                        }
                        PaperDesignTemplate.EXECUTIVE_DOUBLE_FRAME -> {
                            drawRect(accentColor, Offset(5f, 5f), Size(size.width - 10f, size.height - 10f), style = Stroke(2f))
                            drawRect(accentColor, Offset(9f, 9f), Size(size.width - 18f, size.height - 18f), style = Stroke(1f))
                        }
                        PaperDesignTemplate.MINIMAL_ACCENT_HEADER -> {
                            drawRect(accentColor, Offset(8f, 6f), Size(size.width - 16f, 4f))
                        }
                        PaperDesignTemplate.LINED_NOTEBOOK -> {
                            var y = 14f
                            while (y < size.height - 8f) {
                                drawLine(Color(0xFFD7E0EC), Offset(6f, y), Offset(size.width - 6f, y), 1f)
                                y += 9f
                            }
                            drawLine(Color(0xFFE07A86), Offset(13f, 6f), Offset(13f, size.height - 6f), 1.5f)
                        }
                        PaperDesignTemplate.DOTTED_GRID -> {
                            var y = 10f
                            while (y < size.height - 8f) {
                                var x = 10f
                                while (x < size.width - 8f) {
                                    drawCircle(Color(0xFFB8C4D4), 1.4f, Offset(x, y))
                                    x += 9f
                                }
                                y += 9f
                            }
                        }
                        PaperDesignTemplate.CORNER_MARKS -> {
                            drawLine(accentColor, Offset(6f, 8f), Offset(14f, 8f), 2f)
                            drawLine(accentColor, Offset(8f, 6f), Offset(8f, 14f), 2f)
                            drawLine(accentColor, Offset(size.width - 6f, size.height - 8f), Offset(size.width - 14f, size.height - 8f), 2f)
                            drawLine(accentColor, Offset(size.width - 8f, size.height - 6f), Offset(size.width - 8f, size.height - 14f), 2f)
                        }
                        PaperDesignTemplate.OFFICIAL_BORDER -> {
                            drawRect(accentColor, Offset(4f, 4f), Size(size.width - 8f, size.height - 8f), style = Stroke(3f))
                            drawRect(Color.Gray, Offset(8f, 8f), Size(size.width - 16f, size.height - 16f), style = Stroke(1f))
                        }
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
