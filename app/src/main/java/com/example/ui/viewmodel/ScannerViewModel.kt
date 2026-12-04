package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.local.database.entities.DocumentPageEntity
import com.example.data.repositories.DocumentRepository
import com.example.data.repositories.SettingsRepository
import com.example.di.AppContainer
import com.example.ocr.engine.OcrEngine
import com.example.ocr.engine.OcrLanguage
import com.example.pdf.converter.ImageToPdfConverter
import com.example.scanner.crop.DocumentQuad
import com.example.scanner.crop.EdgeDetector
import com.example.scanner.crop.PerspectiveCorrector
import com.example.scanner.crop.QuadDetectionResult
import com.example.scanner.filters.DocumentFilters
import com.example.scanner.filters.ScanFilterMode
import com.example.scanner.idcard.IdCardCompositor
import com.example.scanner.idcard.IdCardLayoutStyle
import com.example.storage.VaultStorageManager
import com.example.utils.Formatters
import com.example.utils.NotificationHelper
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ScannerCaptureMode {
    SINGLE,
    BATCH,
    ID_CARD,
    BOOK_SPLIT,
    AUTO_CAPTURE
}

enum class IdCardStep {
    CAPTURE_FRONT,
    CAPTURE_BACK,
    COMPLETED
}

data class IdCardSessionState(
    val step: IdCardStep = IdCardStep.CAPTURE_FRONT,
    val frontRawPath: String? = null,
    val backRawPath: String? = null,
    val frontQuad: DocumentQuad = EdgeDetector.defaultIdCardQuad(),
    val backQuad: DocumentQuad = EdgeDetector.defaultIdCardQuad(),
    val layoutStyle: IdCardLayoutStyle = IdCardLayoutStyle.VERTICAL_STACKED,
    val showCutGuides: Boolean = true
)

data class ScannedPageDraft(
    val id: String = UUID.randomUUID().toString(),
    val originalPath: String,
    val processedPath: String,
    val quad: DocumentQuad = DocumentQuad(),
    val filterMode: ScanFilterMode = ScanFilterMode.SHADOW_CLEAN,
    val rotationDegrees: Int = 0,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val sharpness: Float = 0.15f,
    val isIdComposite: Boolean = false
)

class ScannerViewModel(
    private val context: Context,
    private val docRepo: DocumentRepository,
    private val settingsRepo: SettingsRepository,
    private val storageManager: VaultStorageManager,
    private val ocrEngine: OcrEngine,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    private val _pages = MutableStateFlow<List<ScannedPageDraft>>(emptyList())
    val pages: StateFlow<List<ScannedPageDraft>> = _pages.asStateFlow()

    private val _selectedIndex = MutableStateFlow(0)
    val selectedIndex: StateFlow<Int> = _selectedIndex.asStateFlow()

    private val _captureMode = MutableStateFlow(ScannerCaptureMode.BATCH)
    val captureMode: StateFlow<ScannerCaptureMode> = _captureMode.asStateFlow()

    private val _idCardSession = MutableStateFlow(IdCardSessionState())
    val idCardSession: StateFlow<IdCardSessionState> = _idCardSession.asStateFlow()

    private val _bookRtlOrder = MutableStateFlow(Locale.getDefault().language == "ar")
    val bookRtlOrder: StateFlow<Boolean> = _bookRtlOrder.asStateFlow()

    private val _liveQuad = MutableStateFlow(DocumentQuad())
    val liveQuad: StateFlow<DocumentQuad> = _liveQuad.asStateFlow()

    private val _liveConfidence = MutableStateFlow(0f)
    val liveConfidence: StateFlow<Float> = _liveConfidence.asStateFlow()

    private val _autoCaptureProgress = MutableStateFlow(0f)
    val autoCaptureProgress: StateFlow<Float> = _autoCaptureProgress.asStateFlow()

    private val _autoCaptureTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val autoCaptureTrigger: SharedFlow<Unit> = _autoCaptureTrigger.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private var lastStableQuad: DocumentQuad? = null
    private var stableFrameCount = 0
    private var lastAutoTriggerMs = 0L

    fun setCaptureMode(mode: ScannerCaptureMode) {
        _captureMode.value = mode
        _autoCaptureProgress.value = 0f
        stableFrameCount = 0
        if (mode == ScannerCaptureMode.ID_CARD && _idCardSession.value.step == IdCardStep.COMPLETED) {
            _idCardSession.value = IdCardSessionState()
        }
    }

    fun toggleBookRtlOrder() {
        _bookRtlOrder.value = !_bookRtlOrder.value
    }

    fun onLiveQuadResult(result: QuadDetectionResult) {
        _liveQuad.value = EdgeDetector.lerpQuad(_liveQuad.value, result.quad, 0.45f)
        _liveConfidence.value = result.confidence

        if (_captureMode.value == ScannerCaptureMode.AUTO_CAPTURE) {
            val now = System.currentTimeMillis()
            val canTrigger = now - lastAutoTriggerMs > 2400L
            val prev = lastStableQuad
            if (canTrigger && result.hasDetectedDocument && prev != null && EdgeDetector.areQuadsClose(prev, result.quad)) {
                stableFrameCount++
                val progress = (stableFrameCount / 4f).coerceIn(0f, 1f)
                _autoCaptureProgress.value = progress
                if (stableFrameCount >= 4) {
                    stableFrameCount = 0
                    _autoCaptureProgress.value = 0f
                    lastAutoTriggerMs = now
                    _autoCaptureTrigger.tryEmit(Unit)
                }
            } else {
                stableFrameCount = if (result.hasDetectedDocument) 1 else 0
                _autoCaptureProgress.value = if (result.hasDetectedDocument) 0.25f else 0f
            }
            lastStableQuad = result.quad
        } else {
            _autoCaptureProgress.value = 0f
            stableFrameCount = 0
        }
    }

    fun handleCameraCapture(
        rawFile: File,
        frontLabel: String = "",
        backLabel: String = "",
        onAutoNavigateToEditor: () -> Unit = {}
    ) {
        when (_captureMode.value) {
            ScannerCaptureMode.SINGLE -> {
                addCapturedFileInternal(rawFile) {
                    onAutoNavigateToEditor()
                }
            }
            ScannerCaptureMode.BATCH, ScannerCaptureMode.AUTO_CAPTURE -> {
                addCapturedFileInternal(rawFile)
            }
            ScannerCaptureMode.BOOK_SPLIT -> {
                processBookSpreadCapture(rawFile)
            }
            ScannerCaptureMode.ID_CARD -> {
                handleIdCardCapture(rawFile, frontLabel, backLabel, onAutoNavigateToEditor)
            }
        }
    }

    private fun handleIdCardCapture(
        rawFile: File,
        frontLabel: String,
        backLabel: String,
        onCompleted: () -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val bmp = BitmapFactory.decodeFile(rawFile.absolutePath)
                val detectedQuad = if (bmp != null) {
                    EdgeDetector.defaultIdCardQuad().also { bmp.recycle() }
                } else {
                    EdgeDetector.defaultIdCardQuad()
                }

                val current = _idCardSession.value
                when (current.step) {
                    IdCardStep.CAPTURE_FRONT -> {
                        _idCardSession.value = current.copy(
                            step = IdCardStep.CAPTURE_BACK,
                            frontRawPath = rawFile.absolutePath,
                            frontQuad = detectedQuad
                        )
                    }
                    IdCardStep.CAPTURE_BACK, IdCardStep.COMPLETED -> {
                        val updatedState = current.copy(
                            step = IdCardStep.COMPLETED,
                            backRawPath = rawFile.absolutePath,
                            backQuad = detectedQuad
                        )
                        _idCardSession.value = updatedState
                        val compositeDraft = buildIdCompositeDraft(updatedState, frontLabel, backLabel)
                        if (compositeDraft != null) {
                            val existingIdx = _pages.value.indexOfFirst { it.isIdComposite }
                            if (existingIdx >= 0) {
                                val mutable = _pages.value.toMutableList()
                                mutable[existingIdx] = compositeDraft
                                _pages.value = mutable
                                _selectedIndex.value = existingIdx
                            } else {
                                _pages.value = _pages.value + compositeDraft
                                _selectedIndex.value = (_pages.value.size - 1).coerceAtLeast(0)
                            }
                            withContext(Dispatchers.Main) { onCompleted() }
                        }
                    }
                }
            } catch (e: Exception) {
                _error.value = e.localizedMessage
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun retakeIdFront() {
        _idCardSession.value = _idCardSession.value.copy(
            step = IdCardStep.CAPTURE_FRONT,
            frontRawPath = null
        )
    }

    fun retakeIdBack() {
        _idCardSession.value = _idCardSession.value.copy(
            step = IdCardStep.CAPTURE_BACK,
            backRawPath = null
        )
    }

    fun updateIdCardLayout(
        layoutStyle: IdCardLayoutStyle,
        showCutGuides: Boolean,
        frontLabel: String = "",
        backLabel: String = ""
    ) {
        val updated = _idCardSession.value.copy(
            layoutStyle = layoutStyle,
            showCutGuides = showCutGuides
        )
        _idCardSession.value = updated
        if (updated.frontRawPath == null || updated.backRawPath == null) return

        viewModelScope.launch(Dispatchers.Default) {
            _isBusy.value = true
            try {
                val existingIdx = _pages.value.indexOfFirst { it.isIdComposite }
                val existing = if (existingIdx >= 0) _pages.value[existingIdx] else null
                val draft = buildIdCompositeDraft(
                    state = updated,
                    frontLabel = frontLabel,
                    backLabel = backLabel,
                    filterMode = existing?.filterMode ?: ScanFilterMode.SHADOW_CLEAN,
                    brightness = existing?.brightness ?: 0f,
                    contrast = existing?.contrast ?: 1f,
                    sharpness = existing?.sharpness ?: 0.2f
                )
                if (draft != null && existingIdx >= 0) {
                    val list = _pages.value.toMutableList()
                    list[existingIdx] = draft
                    _pages.value = list
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun buildIdCompositeDraft(
        state: IdCardSessionState,
        frontLabel: String,
        backLabel: String,
        filterMode: ScanFilterMode = ScanFilterMode.SHADOW_CLEAN,
        brightness: Float = 0f,
        contrast: Float = 1f,
        sharpness: Float = 0.2f
    ): ScannedPageDraft? {
        val frontPath = state.frontRawPath ?: return null
        val backPath = state.backRawPath ?: return null
        val frontBmp = BitmapFactory.decodeFile(frontPath) ?: return null
        val backBmp = BitmapFactory.decodeFile(backPath) ?: run {
            frontBmp.recycle()
            return null
        }

        return try {
            val composed = IdCardCompositor.composeFrontAndBack(
                frontRaw = frontBmp,
                backRaw = backBmp,
                frontQuad = state.frontQuad,
                backQuad = state.backQuad,
                filterMode = filterMode,
                brightness = brightness,
                contrast = contrast,
                sharpness = sharpness,
                layoutStyle = state.layoutStyle,
                showCutGuides = state.showCutGuides,
                frontLabel = frontLabel,
                backLabel = backLabel
            )
            val id = UUID.randomUUID().toString()
            val outFile = File(storageManager.tempDir, "id_combined_${id}.jpg")
            FileOutputStream(outFile).use { out ->
                composed.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            composed.recycle()

            ScannedPageDraft(
                id = id,
                originalPath = outFile.absolutePath,
                processedPath = outFile.absolutePath,
                quad = DocumentQuad(
                    topLeft = com.example.scanner.crop.NormalizedPoint(0f, 0f),
                    topRight = com.example.scanner.crop.NormalizedPoint(1f, 0f),
                    bottomRight = com.example.scanner.crop.NormalizedPoint(1f, 1f),
                    bottomLeft = com.example.scanner.crop.NormalizedPoint(0f, 1f)
                ),
                filterMode = filterMode,
                brightness = brightness,
                contrast = contrast,
                sharpness = sharpness,
                isIdComposite = true
            )
        } finally {
            frontBmp.recycle()
            backBmp.recycle()
        }
    }

    private fun processBookSpreadCapture(rawFile: File) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val src = BitmapFactory.decodeFile(rawFile.absolutePath) ?: return@launch
                val quad = EdgeDetector.detectDocumentQuad(src)
                val warped = PerspectiveCorrector.warpPerspective(src, quad)
                if (warped !== src) src.recycle()

                val (p1, p2) = PerspectiveCorrector.splitBookSpread(warped, _bookRtlOrder.value)
                warped.recycle()

                val newDrafts = listOf(p1, p2).map { pageBmp ->
                    val pageId = UUID.randomUUID().toString()
                    val origFile = File(storageManager.tempDir, "book_orig_${pageId}.jpg")
                    FileOutputStream(origFile).use { pageBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    pageBmp.recycle()

                    val baseDraft = ScannedPageDraft(
                        id = pageId,
                        originalPath = origFile.absolutePath,
                        processedPath = origFile.absolutePath,
                        quad = DocumentQuad(
                            topLeft = com.example.scanner.crop.NormalizedPoint(0.01f, 0.01f),
                            topRight = com.example.scanner.crop.NormalizedPoint(0.99f, 0.01f),
                            bottomRight = com.example.scanner.crop.NormalizedPoint(0.99f, 0.99f),
                            bottomLeft = com.example.scanner.crop.NormalizedPoint(0.01f, 0.99f)
                        ),
                        filterMode = ScanFilterMode.SHADOW_CLEAN
                    )
                    val rendered = renderDraftToFile(baseDraft)
                    baseDraft.copy(processedPath = rendered.absolutePath)
                }
                _pages.value = _pages.value + newDrafts
                _selectedIndex.value = (_pages.value.size - 1).coerceAtLeast(0)
            } catch (e: Exception) {
                _error.value = e.localizedMessage
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun addCapturedFile(rawFile: File) {
        addCapturedFileInternal(rawFile)
    }

    private fun addCapturedFileInternal(rawFile: File, onAddedMain: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = BitmapFactory.decodeFile(rawFile.absolutePath)
            val quad = if (bmp != null) {
                EdgeDetector.detectDocumentQuad(bmp).also { bmp.recycle() }
            } else DocumentQuad()

            val draft = ScannedPageDraft(
                originalPath = rawFile.absolutePath,
                processedPath = rawFile.absolutePath,
                quad = quad,
                filterMode = ScanFilterMode.SHADOW_CLEAN
            )
            val rendered = renderDraftToFile(draft)
            val updated = draft.copy(processedPath = rendered.absolutePath)
            _pages.value = _pages.value + updated
            _selectedIndex.value = (_pages.value.size - 1).coerceAtLeast(0)
            if (onAddedMain != null) {
                withContext(Dispatchers.Main) { onAddedMain() }
            }
        }
    }

    fun addGalleryUris(uris: List<Uri>, onFinishedMain: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                uris.forEach { uri ->
                    val tmp = File(storageManager.tempDir, "gal_${UUID.randomUUID()}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmp).use { output -> input.copyTo(output) }
                    }
                    if (tmp.exists() && tmp.length() > 0L) {
                        val bmp = BitmapFactory.decodeFile(tmp.absolutePath)
                        val quad = if (bmp != null) {
                            EdgeDetector.detectDocumentQuad(bmp).also { bmp.recycle() }
                        } else DocumentQuad()
                        val draft = ScannedPageDraft(
                            originalPath = tmp.absolutePath,
                            processedPath = tmp.absolutePath,
                            quad = quad,
                            filterMode = ScanFilterMode.SHADOW_CLEAN
                        )
                        val rendered = renderDraftToFile(draft)
                        _pages.value = _pages.value + draft.copy(processedPath = rendered.absolutePath)
                    }
                }
                _selectedIndex.value = (_pages.value.size - 1).coerceAtLeast(0)
                if (onFinishedMain != null && _pages.value.isNotEmpty()) {
                    withContext(Dispatchers.Main) { onFinishedMain() }
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun selectPage(index: Int) {
        if (index in _pages.value.indices) _selectedIndex.value = index
    }

    fun movePage(fromIndex: Int, delta: Int) {
        val list = _pages.value.toMutableList()
        val toIndex = fromIndex + delta
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _pages.value = list
        _selectedIndex.value = toIndex
    }

    fun duplicatePage(index: Int) {
        val list = _pages.value.toMutableList()
        val item = list.getOrNull(index) ?: return
        val copy = item.copy(id = UUID.randomUUID().toString())
        list.add(index + 1, copy)
        _pages.value = list
        _selectedIndex.value = index + 1
    }

    fun deletePage(index: Int) {
        val list = _pages.value.toMutableList()
        if (index !in list.indices) return
        val removed = list.removeAt(index)
        if (removed.isIdComposite) {
            _idCardSession.value = IdCardSessionState()
        }
        _pages.value = list
        _selectedIndex.value = (_selectedIndex.value).coerceAtMost((list.size - 1).coerceAtLeast(0))
    }

    fun updateQuadAndApply(index: Int, newQuad: DocumentQuad) {
        val current = _pages.value.getOrNull(index) ?: return
        reprocessPage(index, current.copy(quad = newQuad))
    }

    fun applyFilter(index: Int, mode: ScanFilterMode) {
        val current = _pages.value.getOrNull(index) ?: return
        reprocessPage(index, current.copy(filterMode = mode))
    }

    fun applyAdjustments(index: Int, brightness: Float, contrast: Float, sharpness: Float) {
        val current = _pages.value.getOrNull(index) ?: return
        reprocessPage(
            index,
            current.copy(
                brightness = brightness.coerceIn(-0.4f, 0.4f),
                contrast = contrast.coerceIn(0.6f, 1.8f),
                sharpness = sharpness.coerceIn(0f, 1f)
            )
        )
    }

    fun resetAdjustments(index: Int) {
        applyAdjustments(index, 0f, 1f, 0.15f)
    }

    fun applyFilterAndAdjustmentsToAll(sourceIndex: Int) {
        val template = _pages.value.getOrNull(sourceIndex) ?: return
        viewModelScope.launch(Dispatchers.Default) {
            _isBusy.value = true
            try {
                val updatedList = _pages.value.map { page ->
                    val next = page.copy(
                        filterMode = template.filterMode,
                        brightness = template.brightness,
                        contrast = template.contrast,
                        sharpness = template.sharpness
                    )
                    val out = renderDraftToFile(next)
                    next.copy(processedPath = out.absolutePath)
                }
                _pages.value = updatedList
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun rotatePage90(index: Int) {
        val current = _pages.value.getOrNull(index) ?: return
        val nextRot = (current.rotationDegrees + 90) % 360
        reprocessPage(index, current.copy(rotationDegrees = nextRot))
    }

    fun exportProcessedPageFiles(): List<File> {
        return _pages.value.map { File(it.processedPath) }.filter { it.exists() }
    }

    private fun reprocessPage(index: Int, updatedDraft: ScannedPageDraft) {
        viewModelScope.launch(Dispatchers.Default) {
            _isBusy.value = true
            try {
                val outFile = renderDraftToFile(updatedDraft)
                val finalDraft = updatedDraft.copy(processedPath = outFile.absolutePath)
                val list = _pages.value.toMutableList()
                if (index in list.indices) {
                    list[index] = finalDraft
                    _pages.value = list
                }
            } catch (e: Exception) {
                _error.value = e.localizedMessage
            } finally {
                _isBusy.value = false
            }
        }
    }

    private fun renderDraftToFile(draft: ScannedPageDraft): File {
        val src = BitmapFactory.decodeFile(draft.originalPath)
            ?: error("Missing source capture")
        var working = src
        if (!draft.isIdComposite) {
            val warped = PerspectiveCorrector.warpPerspective(working, draft.quad)
            if (warped !== working) {
                working.recycle()
                working = warped
            }
        }
        if (draft.rotationDegrees != 0) {
            val rotated = PerspectiveCorrector.rotateBitmap(working, draft.rotationDegrees)
            if (rotated !== working) {
                working.recycle()
                working = rotated
            }
        }
        val filtered = DocumentFilters.applyFilterWithAdjustments(
            source = working,
            mode = draft.filterMode,
            brightness = draft.brightness,
            contrast = draft.contrast,
            sharpness = draft.sharpness
        )
        if (filtered !== working) {
            working.recycle()
            working = filtered
        }

        val outFile = File(storageManager.tempDir, "proc_${draft.id}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { out ->
            working.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        working.recycle()
        return outFile
    }

    fun saveSession(
        title: String,
        categoryId: String?,
        folderId: String?,
        saveAsPdf: Boolean,
        runOcr: Boolean,
        onSaved: (docId: String, hasOcr: Boolean) -> Unit
    ) {
        val currentPages = _pages.value
        if (currentPages.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val docId = UUID.randomUUID().toString()
                val safeTitle = Formatters.sanitizeFileName(title, "Scan_${Formatters.formatShortDate(System.currentTimeMillis())}")
                val sec = settingsRepo.securitySettings.first()
                val encrypt = sec.encryptNewDocuments

                val pageFiles = currentPages.map { File(it.processedPath) }
                val storedMainFile: File
                val docType: String
                val mime: String

                if (saveAsPdf) {
                    val tmpPdf = File(storageManager.tempDir, "${docId}.pdf")
                    ImageToPdfConverter.convertImagesToPdf(pageFiles, tmpPdf).getOrThrow()
                    storedMainFile = storageManager.saveFileAtomically(tmpPdf, "${docId}_${safeTitle}.pdf", encrypt)
                    tmpPdf.delete()
                    docType = "PDF"
                    mime = "application/pdf"
                } else {
                    storedMainFile = storageManager.saveFileAtomically(pageFiles.first(), "${docId}_${safeTitle}.jpg", encrypt)
                    docType = "SCAN"
                    mime = "image/jpeg"
                }

                val thumbFile = File(storageManager.thumbnailsDir, "${docId}_thumb.jpg")
                createThumbnail(pageFiles.first(), thumbFile)

                val pageEntities = currentPages.mapIndexed { idx, draft ->
                    val pageDest = File(storageManager.pagesDir, "${docId}_p${idx + 1}.jpg")
                    File(draft.processedPath).copyTo(pageDest, overwrite = true)
                    DocumentPageEntity(
                        id = "${docId}_p${idx + 1}",
                        documentId = docId,
                        pageNumber = idx + 1,
                        imagePath = pageDest.absolutePath,
                        rotationDegrees = draft.rotationDegrees,
                        filterMode = draft.filterMode.name
                    )
                }

                var combinedOcr = ""
                if (runOcr) {
                    val lang = OcrLanguage.ARABIC_AND_ENGLISH
                    val ocrPieces = pageFiles.mapNotNull { file ->
                        ocrEngine.extractFromImageFile(file, lang).getOrNull()?.text?.takeIf { it.isNotBlank() }
                    }
                    combinedOcr = ocrPieces.joinToString("\n\n")
                }

                val docEntity = DocumentEntity(
                    id = docId,
                    title = title.ifBlank { safeTitle },
                    docType = docType,
                    mimeType = mime,
                    categoryId = categoryId ?: "cat_other",
                    folderId = folderId,
                    filePath = storedMainFile.absolutePath,
                    thumbnailPath = thumbFile.absolutePath,
                    fileSizeBytes = storedMainFile.length(),
                    pageCount = currentPages.size,
                    isEncrypted = encrypt
                )
                docRepo.saveDocumentWithDetails(docEntity, pageEntities, extractedText = combinedOcr)
                docRepo.markOpened(docId)
                notificationHelper.notifyDocumentProcessed(docEntity.title)
                _pages.value = emptyList()
                _idCardSession.value = IdCardSessionState()
                withContext(Dispatchers.Main) {
                    onSaved(docId, combinedOcr.isNotBlank())
                }
            } catch (e: Exception) {
                _error.value = e.localizedMessage
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun clearSession() {
        _pages.value = emptyList()
        _selectedIndex.value = 0
        _idCardSession.value = IdCardSessionState()
        _autoCaptureProgress.value = 0f
        stableFrameCount = 0
    }

    private fun createThumbnail(src: File, dest: File) {
        runCatching {
            val bmp = BitmapFactory.decodeFile(src.absolutePath) ?: return
            val w = 280
            val h = (w * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))).toInt().coerceIn(100, 420)
            val thumb = Bitmap.createScaledBitmap(bmp, w, h, true)
            bmp.recycle()
            FileOutputStream(dest).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            thumb.recycle()
        }
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(
                context = context.applicationContext,
                docRepo = container.documentRepository,
                settingsRepo = container.settingsRepository,
                storageManager = container.storageManager,
                ocrEngine = container.ocrEngine,
                notificationHelper = container.notificationHelper
            ) as T
        }
    }
}
