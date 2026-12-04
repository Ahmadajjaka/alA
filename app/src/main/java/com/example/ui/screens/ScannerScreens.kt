package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.database.entities.CategoryEntity
import com.example.ocr.engine.OcrLanguage
import com.example.scanner.camera.CameraFlashMode
import com.example.scanner.camera.CameraScannerController
import com.example.scanner.crop.DocumentQuad
import com.example.scanner.crop.NormalizedPoint
import com.example.scanner.filters.ScanFilterMode
import com.example.scanner.idcard.IdCardLayoutStyle
import com.example.ui.components.MamoTopBar
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MidnightBlue
import com.example.ui.viewmodel.DocumentViewModel
import com.example.ui.viewmodel.IdCardStep
import com.example.ui.viewmodel.ScannerCaptureMode
import com.example.ui.viewmodel.ScannerViewModel
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun ScannerCameraScreen(
    scannerViewModel: ScannerViewModel,
    tempCaptureDir: File,
    onBack: () -> Unit,
    onProceedToEditor: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val pages by scannerViewModel.pages.collectAsStateWithLifecycle()
    val liveQuad by scannerViewModel.liveQuad.collectAsStateWithLifecycle()
    val captureMode by scannerViewModel.captureMode.collectAsStateWithLifecycle()
    val idCardSession by scannerViewModel.idCardSession.collectAsStateWithLifecycle()
    val bookRtlOrder by scannerViewModel.bookRtlOrder.collectAsStateWithLifecycle()
    val autoProgress by scannerViewModel.autoCaptureProgress.collectAsStateWithLifecycle()

    val idFrontLabel = stringResource(R.string.scanner_id_front_label)
    val idBackLabel = stringResource(R.string.scanner_id_back_label)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scannerViewModel.addGalleryUris(uris) {
                onProceedToEditor()
            }
        }
    }

    var flashMode by remember { mutableStateOf(CameraFlashMode.OFF) }
    var showGrid by remember { mutableStateOf(true) }
    var capturing by remember { mutableStateOf(false) }
    var shutterFlashAlpha by remember { mutableFloatStateOf(0f) }
    var focusReticle by remember { mutableStateOf<Offset?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var isDeviceLevel by remember { mutableStateOf(false) }

    val controller = remember { CameraScannerController(context) }

    DisposableEffect(Unit) {
        onDispose { controller.shutdown() }
    }

    // Accelerometer spirit-level indicator
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values.getOrNull(0) ?: 0f
                val y = event.values.getOrNull(1) ?: 0f
                isDeviceLevel = abs(x) < 1.2f && (abs(y) < 1.2f || abs(y - 9.8f) < 1.4f)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sm != null && accel != null) {
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sm?.unregisterListener(listener) }
    }

    fun triggerCapture() {
        if (capturing) return
        capturing = true
        scope.launch {
            shutterFlashAlpha = 0.65f
            launch {
                delay(120)
                shutterFlashAlpha = 0f
            }
            runCatching {
                val raw = controller.capturePageToFile(tempCaptureDir)
                scannerViewModel.handleCameraCapture(
                    rawFile = raw,
                    frontLabel = idFrontLabel,
                    backLabel = idBackLabel,
                    onAutoNavigateToEditor = onProceedToEditor
                )
            }.onFailure { err -> cameraError = err.localizedMessage }
            capturing = false
        }
    }

    // Auto-capture trigger listener
    LaunchedEffect(Unit) {
        scannerViewModel.autoCaptureTrigger.collectLatest {
            if (hasCameraPermission && !capturing) {
                triggerCapture()
            }
        }
    }

    // Focus reticle auto-hide
    LaunchedEffect(focusReticle) {
        if (focusReticle != null) {
            delay(900)
            focusReticle = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy)
            .safeDrawingPadding()
    ) {
        if (!hasCameraPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.scanner_permission_needed),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.testTag("grant_camera_btn")
                ) {
                    Text(stringResource(R.string.scanner_grant_permission))
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Text(stringResource(R.string.quick_image_to_scan))
                }
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onBack) { Text(stringResource(R.string.action_close)) }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }.also { pv ->
                        previewViewRef = pv
                        controller.bindCamera(
                            lifecycleOwner = lifecycleOwner,
                            previewView = pv,
                            onQuadResult = { result -> scannerViewModel.onLiveQuadResult(result) },
                            onError = { err -> cameraError = err.localizedMessage }
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            focusReticle = offset
                            previewViewRef?.let { pv -> controller.focusAt(pv, offset.x, offset.y) }
                        }
                    }
            )

            // Mode-specific viewfinder overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (showGrid) {
                    val gridColor = Color.White.copy(alpha = 0.22f)
                    drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeWidth = 1.5f)
                    drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeWidth = 1.5f)
                    drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeWidth = 1.5f)
                    drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeWidth = 1.5f)
                }

                when (captureMode) {
                    ScannerCaptureMode.ID_CARD -> {
                        val cardW = size.width * 0.82f
                        val cardH = cardW / (85.6f / 53.98f)
                        val left = (size.width - cardW) / 2f
                        val top = (size.height - cardH) / 2.25f

                        // Dim exterior outside ID frame
                        drawRect(Color.Black.copy(alpha = 0.48f))
                        drawRoundRect(
                            color = Color.Transparent,
                            topLeft = Offset(left, top),
                            size = Size(cardW, cardH),
                            cornerRadius = CornerRadius(24f, 24f),
                            blendMode = BlendMode.Clear
                        )
                        drawRoundRect(
                            color = CyanAccent,
                            topLeft = Offset(left, top),
                            size = Size(cardW, cardH),
                            cornerRadius = CornerRadius(24f, 24f),
                            style = Stroke(width = 5f)
                        )
                    }
                    ScannerCaptureMode.BOOK_SPLIT -> {
                        val spineX = size.width / 2f
                        drawLine(
                            color = CyanAccent,
                            start = Offset(spineX, size.height * 0.14f),
                            end = Offset(spineX, size.height * 0.72f),
                            strokeWidth = 4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                        )
                    }
                    else -> {
                        val pts = listOf(
                            Offset(liveQuad.topLeft.x * size.width, liveQuad.topLeft.y * size.height),
                            Offset(liveQuad.topRight.x * size.width, liveQuad.topRight.y * size.height),
                            Offset(liveQuad.bottomRight.x * size.width, liveQuad.bottomRight.y * size.height),
                            Offset(liveQuad.bottomLeft.x * size.width, liveQuad.bottomLeft.y * size.height)
                        )
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            lineTo(pts[1].x, pts[1].y)
                            lineTo(pts[2].x, pts[2].y)
                            lineTo(pts[3].x, pts[3].y)
                            close()
                        }
                        drawPath(path, CyanAccent.copy(alpha = 0.14f))
                        drawPath(path, CyanAccent, style = Stroke(width = 5f))
                        pts.forEach { pt -> drawCircle(CyanAccent, radius = 12f, center = pt) }
                    }
                }

                focusReticle?.let { center ->
                    drawCircle(CyanAccent, radius = 44f, center = center, style = Stroke(width = 3f))
                    drawCircle(CyanAccent.copy(alpha = 0.5f), radius = 12f, center = center)
                }
            }

            if (shutterFlashAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = shutterFlashAlpha))
                )
            }

            // Top HUD bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_close), tint = Color.White)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.58f),
                            border = if (isDeviceLevel) BorderStroke(1.dp, EmeraldSuccess) else null
                        ) {
                            Text(
                                text = when (captureMode) {
                                    ScannerCaptureMode.ID_CARD ->
                                        if (idCardSession.step == IdCardStep.CAPTURE_FRONT) stringResource(R.string.scanner_id_step_front)
                                        else stringResource(R.string.scanner_id_step_back)
                                    ScannerCaptureMode.BOOK_SPLIT -> stringResource(R.string.scanner_book_spine_hint)
                                    ScannerCaptureMode.AUTO_CAPTURE ->
                                        if (autoProgress > 0.2f) stringResource(R.string.scanner_auto_steady)
                                        else stringResource(R.string.scanner_auto_searching)
                                    else -> stringResource(R.string.scanner_auto_edge_on)
                                },
                                color = if (isDeviceLevel) EmeraldSuccess else CyanAccent,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { showGrid = !showGrid },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.58f))
                        ) {
                            Icon(
                                Icons.Default.GridOn,
                                contentDescription = stringResource(R.string.scanner_grid),
                                tint = if (showGrid) CyanAccent else Color.White
                            )
                        }
                        IconButton(
                            onClick = {
                                flashMode = when (flashMode) {
                                    CameraFlashMode.OFF -> CameraFlashMode.ON
                                    CameraFlashMode.ON -> CameraFlashMode.AUTO
                                    CameraFlashMode.AUTO -> CameraFlashMode.OFF
                                }
                                controller.setFlashMode(flashMode)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.58f))
                        ) {
                            Icon(
                                imageVector = when (flashMode) {
                                    CameraFlashMode.OFF -> Icons.Default.FlashOff
                                    CameraFlashMode.ON -> Icons.Default.FlashOn
                                    CameraFlashMode.AUTO -> Icons.Default.FlashAuto
                                },
                                contentDescription = stringResource(R.string.scanner_flash),
                                tint = if (flashMode == CameraFlashMode.ON) CyanAccent else Color.White
                            )
                        }
                    }
                }

                if (captureMode == ScannerCaptureMode.BOOK_SPLIT) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.clickable { scannerViewModel.toggleBookRtlOrder() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.MenuBook, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (bookRtlOrder) stringResource(R.string.scanner_book_order_rtl)
                                else stringResource(R.string.scanner_book_order_ltr),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                if (captureMode == ScannerCaptureMode.AUTO_CAPTURE && autoProgress > 0f) {
                    val animProgress by animateFloatAsState(targetValue = autoProgress, label = "auto_progress")
                    CircularProgressIndicator(
                        progress = { animProgress },
                        color = EmeraldSuccess,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.size(44.dp),
                        strokeWidth = 4.dp
                    )
                }
            }

            // Bottom Capture Studio Dock (ID tray + 5 mode selector + Shutter row)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
                color = DeepNavy.copy(alpha = 0.92f)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (cameraError != null) {
                        Text(
                            text = cameraError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    // Dual-Side Single-Page ID Card Guided Tray
                    AnimatedVisibility(visible = captureMode == ScannerCaptureMode.ID_CARD) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.scanner_id_guide_hint),
                                color = CyanAccent,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IdSlotChip(
                                    label = stringResource(R.string.scanner_id_front_label),
                                    retakeLabel = stringResource(R.string.scanner_id_retake_front),
                                    rawPath = idCardSession.frontRawPath,
                                    isActive = idCardSession.step == IdCardStep.CAPTURE_FRONT,
                                    onRetake = { scannerViewModel.retakeIdFront() },
                                    modifier = Modifier.weight(1f)
                                )
                                IdSlotChip(
                                    label = stringResource(R.string.scanner_id_back_label),
                                    retakeLabel = stringResource(R.string.scanner_id_retake_back),
                                    rawPath = idCardSession.backRawPath,
                                    isActive = idCardSession.step == IdCardStep.CAPTURE_BACK,
                                    onRetake = { scannerViewModel.retakeIdBack() },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 5 Capture Mode Carousel
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        val modes = listOf(
                            ScannerCaptureMode.SINGLE to R.string.scanner_mode_single,
                            ScannerCaptureMode.BATCH to R.string.scanner_mode_batch,
                            ScannerCaptureMode.ID_CARD to R.string.scanner_mode_id,
                            ScannerCaptureMode.BOOK_SPLIT to R.string.scanner_mode_book,
                            ScannerCaptureMode.AUTO_CAPTURE to R.string.scanner_mode_auto
                        )
                        itemsIndexed(modes) { _, (mode, labelRes) ->
                            val selected = captureMode == mode
                            Surface(
                                shape = CircleShape,
                                color = if (selected) CyanAccent else MidnightBlue,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { scannerViewModel.setCaptureMode(mode) }
                                    .testTag("scanner_mode_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    color = if (selected) DeepNavy else Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("scanner_gallery_btn")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = stringResource(R.string.scanner_import_gallery), tint = Color.White)
                        }

                        Surface(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !capturing) { triggerCapture() }
                                .testTag("scanner_shutter_btn"),
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(4.dp, CyanAccent)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (capturing) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = DeepNavy)
                                } else {
                                    Icon(
                                        imageVector = if (captureMode == ScannerCaptureMode.ID_CARD) Icons.Default.Badge else Icons.Default.CameraAlt,
                                        contentDescription = stringResource(R.string.scanner_capture),
                                        tint = DeepNavy
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onProceedToEditor,
                            enabled = pages.isNotEmpty(),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("scanner_review_btn")
                        ) {
                            Text(
                                if (pages.isEmpty()) stringResource(R.string.scanner_review)
                                else "${pages.size} • ${stringResource(R.string.scanner_review)}"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IdSlotChip(
    label: String,
    retakeLabel: String,
    rawPath: String?,
    isActive: Boolean,
    onRetake: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = rawPath != null) { onRetake() },
        shape = RoundedCornerShape(12.dp),
        color = MidnightBlue.copy(alpha = 0.88f),
        border = BorderStroke(
            width = if (isActive) 2.dp else 1.dp,
            color = when {
                rawPath != null -> EmeraldSuccess
                isActive -> CyanAccent
                else -> Color.White.copy(alpha = 0.25f)
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (rawPath != null) {
                AsyncImage(
                    model = File(rawPath),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp, 28.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp, 28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Badge, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (rawPath != null) {
                    Text(
                        text = retakeLabel,
                        color = CyanAccent,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun ScannerEditorScreen(
    scannerViewModel: ScannerViewModel,
    categories: List<CategoryEntity>,
    onBack: () -> Unit,
    onRetakeMore: () -> Unit,
    onOpenPaperDesignStudio: () -> Unit,
    onSaved: (docId: String, hasOcr: Boolean) -> Unit
) {
    val pages by scannerViewModel.pages.collectAsStateWithLifecycle()
    val selectedIndex by scannerViewModel.selectedIndex.collectAsStateWithLifecycle()
    val idCardSession by scannerViewModel.idCardSession.collectAsStateWithLifecycle()
    val isBusy by scannerViewModel.isBusy.collectAsStateWithLifecycle()
    val isArabic = Locale.getDefault().language == "ar"

    val frontLabel = stringResource(R.string.scanner_id_front_label)
    val backLabel = stringResource(R.string.scanner_id_back_label)

    val currentDraft = pages.getOrNull(selectedIndex)
    var docTitle by remember { mutableStateOf("Scan_${System.currentTimeMillis() / 1000}") }
    var selectedCategoryId by remember { mutableStateOf(categories.firstOrNull()?.id ?: "cat_other") }
    var autoOcr by remember { mutableStateOf(true) }
    var cropMode by remember { mutableStateOf(false) }
    var showAdjustments by remember { mutableStateOf(false) }

    var editableQuad by remember(currentDraft?.id) {
        mutableStateOf(currentDraft?.quad ?: DocumentQuad())
    }
    var brightnessSlider by remember(currentDraft?.id) { mutableFloatStateOf(currentDraft?.brightness ?: 0f) }
    var contrastSlider by remember(currentDraft?.id) { mutableFloatStateOf(currentDraft?.contrast ?: 1f) }
    var sharpnessSlider by remember(currentDraft?.id) { mutableFloatStateOf(currentDraft?.sharpness ?: 0.15f) }

    var previewBoxSize by remember { mutableStateOf(IntSize(1, 1)) }
    var activeCornerIdx by remember { mutableIntStateOf(-1) }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = stringResource(R.string.editor_title),
                onBack = onBack,
                actions = {
                    TextButton(onClick = onRetakeMore) {
                        Text(stringResource(R.string.scanner_capture))
                    }
                }
            )
        }
    ) { padding ->
        if (currentDraft == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Button(onClick = onRetakeMore) { Text(stringResource(R.string.scanner_capture)) }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Preview Box + Crop Overlay + Corner Magnifier Loupe
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(Color.Black)
                        .onSizeChanged { previewBoxSize = it }
                        .then(
                            if (cropMode) {
                                Modifier.pointerInput(currentDraft.id) {
                                    detectDragGestures(
                                        onDragStart = { pos ->
                                            val w = previewBoxSize.width.coerceAtLeast(1).toFloat()
                                            val h = previewBoxSize.height.coerceAtLeast(1).toFloat()
                                            val nx = pos.x / w
                                            val ny = pos.y / h
                                            val corners = editableQuad.asList()
                                            activeCornerIdx = corners.indices.minByOrNull { i ->
                                                val dx = corners[i].x - nx
                                                val dy = corners[i].y - ny
                                                dx * dx + dy * dy
                                            } ?: -1
                                        },
                                        onDragEnd = { activeCornerIdx = -1 },
                                        onDragCancel = { activeCornerIdx = -1 },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val w = previewBoxSize.width.coerceAtLeast(1).toFloat()
                                            val h = previewBoxSize.height.coerceAtLeast(1).toFloat()
                                            val dx = dragAmount.x / w
                                            val dy = dragAmount.y / h
                                            editableQuad = when (activeCornerIdx) {
                                                0 -> editableQuad.copy(
                                                    topLeft = NormalizedPoint(
                                                        (editableQuad.topLeft.x + dx).coerceIn(0.02f, 0.48f),
                                                        (editableQuad.topLeft.y + dy).coerceIn(0.02f, 0.48f)
                                                    )
                                                )
                                                1 -> editableQuad.copy(
                                                    topRight = NormalizedPoint(
                                                        (editableQuad.topRight.x + dx).coerceIn(0.52f, 0.98f),
                                                        (editableQuad.topRight.y + dy).coerceIn(0.02f, 0.48f)
                                                    )
                                                )
                                                2 -> editableQuad.copy(
                                                    bottomRight = NormalizedPoint(
                                                        (editableQuad.bottomRight.x + dx).coerceIn(0.52f, 0.98f),
                                                        (editableQuad.bottomRight.y + dy).coerceIn(0.52f, 0.98f)
                                                    )
                                                )
                                                3 -> editableQuad.copy(
                                                    bottomLeft = NormalizedPoint(
                                                        (editableQuad.bottomLeft.x + dx).coerceIn(0.02f, 0.48f),
                                                        (editableQuad.bottomLeft.y + dy).coerceIn(0.52f, 0.98f)
                                                    )
                                                )
                                                else -> editableQuad
                                            }
                                        }
                                    )
                                }
                            } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val fileToShow = if (cropMode) currentDraft.originalPath else currentDraft.processedPath
                    val bmp = remember(fileToShow) { BitmapFactory.decodeFile(fileToShow) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.editor_title),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                    if (cropMode) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pts = editableQuad.asList().map {
                                Offset(it.x * size.width, it.y * size.height)
                            }
                            val p = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                lineTo(pts[1].x, pts[1].y)
                                lineTo(pts[2].x, pts[2].y)
                                lineTo(pts[3].x, pts[3].y)
                                close()
                            }
                            drawPath(p, CyanAccent, style = Stroke(width = 4f))
                            pts.forEachIndexed { i, pt ->
                                drawCircle(
                                    color = if (i == activeCornerIdx) EmeraldSuccess else CyanAccent,
                                    radius = if (i == activeCornerIdx) 24f else 18f,
                                    center = pt
                                )
                            }
                        }

                        // Precision corner loupe when dragging a corner
                        if (activeCornerIdx in 0..3 && bmp != null) {
                            val corner = editableQuad.asList()[activeCornerIdx]
                            val loupeBmp = remember(corner, bmp) {
                                val cx = (corner.x * bmp.width).toInt().coerceIn(20, (bmp.width - 21).coerceAtLeast(20))
                                val cy = (corner.y * bmp.height).toInt().coerceIn(20, (bmp.height - 21).coerceAtLeast(20))
                                val half = (minOf(bmp.width, bmp.height) / 8).coerceIn(32, 160)
                                val sx = (cx - half).coerceIn(0, (bmp.width - 1).coerceAtLeast(0))
                                val sy = (cy - half).coerceIn(0, (bmp.height - 1).coerceAtLeast(0))
                                val sw = (half * 2).coerceAtMost(bmp.width - sx).coerceAtLeast(1)
                                val sh = (half * 2).coerceAtMost(bmp.height - sy).coerceAtLeast(1)
                                android.graphics.Bitmap.createBitmap(bmp, sx, sy, sw, sh)
                            }
                            val alignLoupe = if (corner.x < 0.5f) Alignment.TopEnd else Alignment.TopStart
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(2.5.dp, CyanAccent),
                                modifier = Modifier
                                    .align(alignLoupe)
                                    .padding(12.dp)
                                    .size(92.dp)
                            ) {
                                Box {
                                    Image(
                                        bitmap = loupeBmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawLine(CyanAccent, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 2f)
                                        drawLine(CyanAccent, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 2f)
                                    }
                                }
                            }
                        }
                    }
                    if (isBusy) {
                        CircularProgressIndicator(color = CyanAccent)
                    }
                }

                // Dual-Side Single-Page ID Card Layout Controls
                if (currentDraft.isIdComposite) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.scanner_id_combined_ready),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val layouts = listOf(
                                    IdCardLayoutStyle.VERTICAL_STACKED to R.string.scanner_id_layout_vertical,
                                    IdCardLayoutStyle.SIDE_BY_SIDE to R.string.scanner_id_layout_side_by_side,
                                    IdCardLayoutStyle.ACTUAL_CARD_SIZE to R.string.scanner_id_layout_actual,
                                    IdCardLayoutStyle.ENLARGED_READABLE to R.string.scanner_id_layout_enlarged
                                )
                                itemsIndexed(layouts) { _, (style, res) ->
                                    FilterChip(
                                        selected = idCardSession.layoutStyle == style,
                                        onClick = {
                                            scannerViewModel.updateIdCardLayout(
                                                layoutStyle = style,
                                                showCutGuides = idCardSession.showCutGuides,
                                                frontLabel = frontLabel,
                                                backLabel = backLabel
                                            )
                                        },
                                        label = { Text(stringResource(res)) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.scanner_id_cut_guides), style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = idCardSession.showCutGuides,
                                    onCheckedChange = { checked ->
                                        scannerViewModel.updateIdCardLayout(
                                            layoutStyle = idCardSession.layoutStyle,
                                            showCutGuides = checked,
                                            frontLabel = frontLabel,
                                            backLabel = backLabel
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Multi-page thumbnail strip & reorder
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(pages) { idx, draft ->
                        Surface(
                            modifier = Modifier
                                .size(64.dp, 84.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { scannerViewModel.selectPage(idx) },
                            border = BorderStroke(
                                width = if (idx == selectedIndex) 2.5.dp else 1.dp,
                                color = if (idx == selectedIndex) CyanAccent else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Box {
                                AsyncImage(
                                    model = File(draft.processedPath),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = DeepNavy.copy(alpha = 0.78f),
                                    shape = RoundedCornerShape(bottomEnd = 8.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Page Action Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { scannerViewModel.rotatePage90(selectedIndex) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.editor_rotate), maxLines = 1)
                    }
                    if (!currentDraft.isIdComposite) {
                        OutlinedButton(
                            onClick = {
                                if (cropMode) {
                                    scannerViewModel.updateQuadAndApply(selectedIndex, editableQuad)
                                    cropMode = false
                                } else {
                                    cropMode = true
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (cropMode) stringResource(R.string.action_confirm)
                                else stringResource(R.string.editor_crop_apply),
                                maxLines = 1
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showAdjustments = !showAdjustments },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.editor_adjustments), maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { scannerViewModel.movePage(selectedIndex, -1) },
                        enabled = selectedIndex > 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.editor_move_left))
                    }
                    IconButton(
                        onClick = { scannerViewModel.movePage(selectedIndex, 1) },
                        enabled = selectedIndex < pages.lastIndex
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.editor_move_right))
                    }
                    IconButton(onClick = { scannerViewModel.duplicatePage(selectedIndex) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.action_duplicate))
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { scannerViewModel.deletePage(selectedIndex) }) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.editor_delete_page), color = MaterialTheme.colorScheme.error)
                    }
                }

                // 7 Pro Filter Chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val modes = listOf(
                        ScanFilterMode.ORIGINAL to R.string.editor_filter_original,
                        ScanFilterMode.ENHANCED_COLOR to R.string.editor_filter_color,
                        ScanFilterMode.SHADOW_CLEAN to R.string.editor_filter_shadow,
                        ScanFilterMode.SUPER_CLEAR to R.string.editor_filter_super_clear,
                        ScanFilterMode.CRISP_BW to R.string.editor_filter_bw,
                        ScanFilterMode.GRAYSCALE to R.string.editor_filter_grayscale,
                        ScanFilterMode.SEPIA_ARCHIVE to R.string.editor_filter_sepia
                    )
                    itemsIndexed(modes) { _, (mode, labelRes) ->
                        FilterChip(
                            selected = currentDraft.filterMode == mode,
                            onClick = { scannerViewModel.applyFilter(selectedIndex, mode) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }

                // Fine Brightness / Contrast / Sharpness Sliders
                AnimatedVisibility(visible = showAdjustments) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(stringResource(R.string.editor_brightness), style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = brightnessSlider,
                                onValueChange = { brightnessSlider = it },
                                onValueChangeFinished = {
                                    scannerViewModel.applyAdjustments(selectedIndex, brightnessSlider, contrastSlider, sharpnessSlider)
                                },
                                valueRange = -0.35f..0.35f
                            )
                            Text(stringResource(R.string.editor_contrast), style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = contrastSlider,
                                onValueChange = { contrastSlider = it },
                                onValueChangeFinished = {
                                    scannerViewModel.applyAdjustments(selectedIndex, brightnessSlider, contrastSlider, sharpnessSlider)
                                },
                                valueRange = 0.65f..1.75f
                            )
                            Text(stringResource(R.string.editor_sharpness), style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = sharpnessSlider,
                                onValueChange = { sharpnessSlider = it },
                                onValueChangeFinished = {
                                    scannerViewModel.applyAdjustments(selectedIndex, brightnessSlider, contrastSlider, sharpnessSlider)
                                },
                                valueRange = 0f..1f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = {
                                    brightnessSlider = 0f
                                    contrastSlider = 1f
                                    sharpnessSlider = 0.15f
                                    scannerViewModel.resetAdjustments(selectedIndex)
                                }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.editor_reset_adj))
                                }
                                if (pages.size > 1) {
                                    TextButton(onClick = { scannerViewModel.applyFilterAndAdjustmentsToAll(selectedIndex) }) {
                                        Text(stringResource(R.string.editor_apply_all))
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = docTitle,
                    onValueChange = { docTitle = it },
                    label = { Text(stringResource(R.string.editor_doc_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(categories) { _, cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(if (isArabic) cat.nameAr else cat.nameEn) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.editor_auto_ocr), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoOcr, onCheckedChange = { autoOcr = it })
                }

                Button(
                    onClick = {
                        scannerViewModel.saveSession(
                            title = docTitle,
                            categoryId = selectedCategoryId,
                            folderId = null,
                            saveAsPdf = true,
                            runOcr = autoOcr,
                            onSaved = onSaved
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("editor_save_pdf_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.editor_save_pdf))
                }

                OutlinedButton(
                    onClick = onOpenPaperDesignStudio,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("editor_print_design_btn")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.editor_design_print_paper))
                }

                OutlinedButton(
                    onClick = {
                        scannerViewModel.saveSession(
                            title = docTitle,
                            categoryId = selectedCategoryId,
                            folderId = null,
                            saveAsPdf = false,
                            runOcr = autoOcr,
                            onSaved = onSaved
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.editor_save_images))
                }
            }
        }
    }
}

@Composable
fun OcrResultsScreen(
    docId: String,
    documentViewModel: DocumentViewModel,
    onBack: () -> Unit,
    onSendToAi: (title: String, text: String) -> Unit
) {
    val context = LocalContext.current
    val doc by documentViewModel.observeDocument(docId).collectAsStateWithLifecycle(initialValue = null)
    val extracted by documentViewModel.observeExtractedText(docId).collectAsStateWithLifecycle(initialValue = null)
    val isRunning by documentViewModel.ocrRunning.collectAsStateWithLifecycle()
    val ocrError by documentViewModel.ocrError.collectAsStateWithLifecycle()

    var selectedLang by remember { mutableStateOf(OcrLanguage.ARABIC_AND_ENGLISH) }
    var editableText by remember { mutableStateOf("") }
    var searchWithin by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(extracted?.fullText) {
        if (extracted != null) {
            editableText = extracted!!.fullText
        }
    }

    Scaffold(
        topBar = {
            MamoTopBar(
                title = stringResource(R.string.ocr_title),
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("MAMO OCR", editableText))
                            statusMsg = context.getString(R.string.ocr_copied)
                        }
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.ocr_copy))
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val langs = listOf(
                    OcrLanguage.ARABIC_AND_ENGLISH to R.string.ocr_lang_both,
                    OcrLanguage.ARABIC_ONLY to R.string.ocr_lang_ar,
                    OcrLanguage.ENGLISH_ONLY to R.string.ocr_lang_en
                )
                itemsIndexed(langs) { _, (lang, labelRes) ->
                    FilterChip(
                        selected = selectedLang == lang,
                        onClick = { selectedLang = lang },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { documentViewModel.runOcrForDocument(docId, selectedLang) },
                    enabled = !isRunning,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ocr_extract_btn")
                ) {
                    Icon(Icons.Default.TextFields, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ocr_run))
                }
                OutlinedButton(
                    onClick = {
                        documentViewModel.saveOcrText(docId, editableText)
                        statusMsg = context.getString(R.string.ocr_saved)
                    },
                    enabled = editableText.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.ocr_save))
                }
            }

            if (isRunning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.ocr_running), style = MaterialTheme.typography.bodyMedium)
                }
            }

            ocrError?.let { err ->
                Text(stringResource(R.string.ocr_error, err), color = MaterialTheme.colorScheme.error)
            }
            statusMsg?.let { msg ->
                Text(msg, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = searchWithin,
                onValueChange = { searchWithin = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.ocr_search_in_text)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (searchWithin.isNotBlank() && editableText.isNotBlank()) {
                val matches = editableText.lines().filter { it.contains(searchWithin, ignoreCase = true) }
                Text(
                    text = "${matches.size} matching lines",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = editableText,
                onValueChange = { editableText = it },
                placeholder = { Text(stringResource(R.string.ocr_empty)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("ocr_text_editor")
            )

            Button(
                onClick = { onSendToAi(doc?.title ?: "OCR Document", editableText) },
                enabled = editableText.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ocr_send_ai_btn")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ocr_send_ai))
            }
        }
    }
}
