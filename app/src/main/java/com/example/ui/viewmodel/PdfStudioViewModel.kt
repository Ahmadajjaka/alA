package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.database.entities.DocumentEntity
import com.example.data.repositories.DocumentRepository
import com.example.data.repositories.SettingsRepository
import com.example.di.AppContainer
import com.example.pdf.converter.ImageToPdfConverter
import com.example.pdf.design.PrintPaperConfig
import com.example.pdf.design.StyledPdfGenerator
import com.example.pdf.print.MamoPrintDocumentAdapter
import com.example.pdf.reader.PdfReaderEngine
import com.example.pdf.reader.PdfSearchHit
import com.example.pdf.tools.PdfToolsManager
import com.example.storage.VaultStorageManager
import com.example.utils.Formatters
import com.example.utils.NotificationHelper
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PdfStudioViewModel(
    private val context: Context,
    private val docRepo: DocumentRepository,
    private val settingsRepo: SettingsRepository,
    private val storageManager: VaultStorageManager,
    private val pdfReader: PdfReaderEngine,
    private val pdfTools: PdfToolsManager,
    private val styledPdfGenerator: StyledPdfGenerator,
    private val notificationHelper: NotificationHelper
) : ViewModel() {

    val pdfDocuments: StateFlow<List<DocumentEntity>> = docRepo.allDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeDoc = MutableStateFlow<DocumentEntity?>(null)
    val activeDoc: StateFlow<DocumentEntity?> = _activeDoc.asStateFlow()

    private val _pageCount = MutableStateFlow(0)
    val pageCount: StateFlow<Int> = _pageCount.asStateFlow()

    private val _currentPageIndex = MutableStateFlow(0)
    val currentPageIndex: StateFlow<Int> = _currentPageIndex.asStateFlow()

    private val _currentPageBitmap = MutableStateFlow<Bitmap?>(null)
    val currentPageBitmap: StateFlow<Bitmap?> = _currentPageBitmap.asStateFlow()

    private val _searchHits = MutableStateFlow<List<PdfSearchHit>>(emptyList())
    val searchHits: StateFlow<List<PdfSearchHit>> = _searchHits.asStateFlow()

    private val _paperConfig = MutableStateFlow(PrintPaperConfig())
    val paperConfig: StateFlow<PrintPaperConfig> = _paperConfig.asStateFlow()

    private val _previewSheetBitmap = MutableStateFlow<Bitmap?>(null)
    val previewSheetBitmap: StateFlow<Bitmap?> = _previewSheetBitmap.asStateFlow()

    private val _designTitle = MutableStateFlow("MAMO_Designed_Document")
    val designTitle: StateFlow<String> = _designTitle.asStateFlow()

    private val _designPageCount = MutableStateFlow(0)
    val designPageCount: StateFlow<Int> = _designPageCount.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _operationMessage = MutableStateFlow<String?>(null)
    val operationMessage: StateFlow<String?> = _operationMessage.asStateFlow()

    private var workingReadablePdf: File? = null
    private var designSourceImages: List<File> = emptyList()
    private var designSourcePdf: File? = null

    fun clearMessage() { _operationMessage.value = null }

    fun openDocument(docId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val doc = docRepo.getDocument(docId) ?: return@launch
                _activeDoc.value = doc
                docRepo.markOpened(docId)
                val readable = storageManager.prepareReadableFile(File(doc.filePath))
                workingReadablePdf = readable
                val count = pdfReader.getPageCount(readable)
                _pageCount.value = count
                _currentPageIndex.value = 0
                _searchHits.value = emptyList()
                if (count > 0) renderPage(0)
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun loadDesignSourceFromDocument(docId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val doc = docRepo.getDocument(docId) ?: return@launch
                _activeDoc.value = doc
                _designTitle.value = "${doc.title} (Print)"
                val readable = storageManager.prepareReadableFile(File(doc.filePath))
                if (doc.docType == "PDF" || doc.mimeType == "application/pdf") {
                    designSourcePdf = readable
                    designSourceImages = emptyList()
                    _designPageCount.value = pdfReader.getPageCount(readable).coerceAtLeast(1)
                } else {
                    val pages = docRepo.getPagesSync(docId)
                    val imgs = if (pages.isNotEmpty()) {
                        pages.map { File(it.imagePath) }.filter { it.exists() }
                    } else {
                        listOf(readable)
                    }
                    designSourceImages = imgs
                    designSourcePdf = null
                    _designPageCount.value = imgs.size
                }
                refreshLiveSheetPreviewInternal()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun loadDesignSourceFromImages(imageFiles: List<File>, title: String) {
        viewModelScope.launch(Dispatchers.IO) {
            designSourceImages = imageFiles.filter { it.exists() }
            designSourcePdf = null
            _designTitle.value = title.ifBlank { "MAMO_Print_${System.currentTimeMillis() / 1000}" }
            _designPageCount.value = designSourceImages.size
            refreshLiveSheetPreviewInternal()
        }
    }

    fun updateDesignTitle(title: String) {
        _designTitle.value = title
    }

    fun updatePaperConfig(transform: (PrintPaperConfig) -> PrintPaperConfig) {
        _paperConfig.value = transform(_paperConfig.value)
        viewModelScope.launch(Dispatchers.IO) {
            refreshLiveSheetPreviewInternal()
        }
    }

    private suspend fun refreshLiveSheetPreviewInternal() {
        val bmp = styledPdfGenerator.renderFirstSheetPreview(
            sourceImages = designSourceImages,
            sourcePdf = designSourcePdf,
            config = _paperConfig.value
        )
        _previewSheetBitmap.value = bmp
    }

    fun saveStyledPdfToVault(outputTitle: String, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val tmp = File(storageManager.tempDir, "styled_${UUID.randomUUID()}.pdf")
                val generated = generateStyledPdfToTempFile(tmp)
                val finalTitle = outputTitle.ifBlank { _designTitle.value }
                val newId = saveNewPdfToArchive(generated, finalTitle)
                generated.delete()
                notificationHelper.notifyPdfExported(finalTitle)
                _operationMessage.value = finalTitle
                withContext(Dispatchers.Main) { onSaved(newId) }
            } catch (e: Exception) {
                _operationMessage.value = e.localizedMessage ?: "Failed to save styled PDF"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun printStyledPdfNow(activityContext: Context, jobTitle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val printTemp = File(storageManager.tempDir, "print_job_${UUID.randomUUID()}.pdf")
                val generated = generateStyledPdfToTempFile(printTemp)
                withContext(Dispatchers.Main) {
                    MamoPrintDocumentAdapter.launchAndroidPrint(
                        context = activityContext,
                        pdfFile = generated,
                        jobTitle = jobTitle.ifBlank { _designTitle.value }
                    )
                }
            } catch (e: Exception) {
                _operationMessage.value = e.localizedMessage ?: "Print failed"
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun generateStyledPdfToTempFile(dest: File): File {
        val imgs = designSourceImages
        val pdf = designSourcePdf
        return when {
            imgs.isNotEmpty() -> styledPdfGenerator.generateStyledPdfFromImages(imgs, _paperConfig.value, dest).getOrThrow()
            pdf != null -> styledPdfGenerator.generateStyledPdfFromPdf(pdf, _paperConfig.value, dest).getOrThrow()
            else -> error("No document selected for paper design")
        }
    }

    fun jumpToPage(oneBasedPage: Int) {
        val count = _pageCount.value
        if (count <= 0) return
        val idx = (oneBasedPage - 1).coerceIn(0, count - 1)
        _currentPageIndex.value = idx
        renderPage(idx)
    }

    private fun renderPage(index: Int) {
        val file = workingReadablePdf ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = pdfReader.renderPage(file, index, targetWidthPx = 1400).getOrNull()
            _currentPageBitmap.value = bmp
        }
    }

    suspend fun renderThumbnail(index: Int): Bitmap? {
        val file = workingReadablePdf ?: return null
        return pdfReader.renderThumbnail(file, index)
    }

    fun searchInActivePdf(query: String) {
        val file = workingReadablePdf ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                _searchHits.value = pdfReader.searchTextInPdf(file, query).getOrDefault(emptyList())
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun mergeDocuments(docIds: List<String>, outputTitle: String, onCreated: (String) -> Unit = {}) {
        runPdfMutation(outputTitle, onCreated) { outFile ->
            val files = docIds.mapNotNull { id ->
                docRepo.getDocument(id)?.let { storageManager.prepareReadableFile(File(it.filePath)) }
            }
            pdfTools.mergePdfs(files, outFile).getOrThrow()
        }
    }

    fun splitActivePdf(pagesPerPart: Int) {
        val src = workingReadablePdf ?: return
        val doc = _activeDoc.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val outDir = File(storageManager.tempDir, "split_${UUID.randomUUID()}")
                val parts = pdfTools.splitPdf(src, outDir, Formatters.sanitizeFileName(doc.title), pagesPerPart).getOrThrow()
                parts.forEachIndexed { idx, partFile ->
                    saveNewPdfToArchive(partFile, "${doc.title} (Part ${idx + 1})")
                }
                _operationMessage.value = "Split into ${parts.size} PDF files."
            } catch (e: Exception) {
                _operationMessage.value = e.localizedMessage ?: "Split failed"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun extractPagesFromActive(pagesOneBased: List<Int>, outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.extractPages(src, pagesOneBased, outFile).getOrThrow()
        }
    }

    fun deletePagesFromActive(pagesToDelete: Set<Int>, outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.deletePages(src, pagesToDelete, outFile).getOrThrow()
        }
    }

    fun rotatePagesInActive(pagesOneBased: Set<Int>, deltaDegrees: Int, outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.rotatePages(src, pagesOneBased, deltaDegrees, outFile).getOrThrow()
        }
    }

    fun reorderPagesInActive(newOrderOneBased: List<Int>, outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.reorderPages(src, newOrderOneBased, outFile).getOrThrow()
        }
    }

    fun addImageOverlayToActive(pageOneBased: Int, imageUri: Uri, outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            val bmp = context.contentResolver.openInputStream(imageUri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: error("Cannot decode overlay image")
            try {
                pdfTools.addImageOverlay(src, pageOneBased, bmp, 0.3f, 0.3f, 0.35f, outFile).getOrThrow()
            } finally {
                bmp.recycle()
            }
        }
    }

    fun addTextNoteToActive(pageOneBased: Int, text: String, outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.addTextOverlay(src, pageOneBased, text, destFile = outFile).getOrThrow()
        }
    }

    fun addSignatureToActive(
        pageOneBased: Int,
        strokes: List<List<Pair<Float, Float>>>,
        canvasW: Float,
        canvasH: Float,
        outputTitle: String
    ) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.addDrawnSignature(src, pageOneBased, strokes, canvasW, canvasH, destFile = outFile).getOrThrow()
        }
    }

    fun addWatermarkToActive(watermarkText: String, outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.addWatermark(src, watermarkText, outFile).getOrThrow()
        }
    }

    fun addPageNumbersToActive(outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.addPageNumbers(src, outFile).getOrThrow()
        }
    }

    fun compressActivePdf(outputTitle: String) {
        val src = workingReadablePdf ?: return
        runPdfMutation(outputTitle) { outFile ->
            pdfTools.compressPdf(src, outFile).getOrThrow()
        }
    }

    fun convertUrisToPdf(uris: List<Uri>, outputTitle: String, onCreated: (String) -> Unit = {}) {
        runPdfMutation(outputTitle, onCreated) { outFile ->
            val imgFiles = uris.mapIndexedNotNull { idx, uri ->
                val tmp = File(storageManager.tempDir, "img2pdf_${idx}_${UUID.randomUUID()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmp).use { output -> input.copyTo(output) }
                }
                tmp.takeIf { it.exists() && it.length() > 0L }
            }
            ImageToPdfConverter.convertImagesToPdf(imgFiles, outFile).getOrThrow()
        }
    }

    fun exportActivePdfToSaf(destUri: Uri, onDone: (Boolean) -> Unit) {
        val doc = _activeDoc.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val res = storageManager.exportToSafUri(File(doc.filePath), destUri)
            if (res.isSuccess) notificationHelper.notifyPdfExported(doc.title)
            withContext(Dispatchers.Main) { onDone(res.isSuccess) }
        }
    }

    private fun runPdfMutation(
        outputTitle: String,
        onCreated: (String) -> Unit = {},
        operation: suspend (File) -> File
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val tmpOut = File(storageManager.tempDir, "pdf_op_${UUID.randomUUID()}.pdf")
                val produced = operation(tmpOut)
                val docId = saveNewPdfToArchive(produced, outputTitle)
                produced.delete()
                notificationHelper.notifyPdfExported(outputTitle)
                _operationMessage.value = outputTitle
                openDocument(docId)
                withContext(Dispatchers.Main) { onCreated(docId) }
            } catch (e: Exception) {
                _operationMessage.value = e.localizedMessage ?: "PDF operation failed"
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun saveNewPdfToArchive(tempPdf: File, title: String): String {
        val docId = UUID.randomUUID().toString()
        val encrypt = settingsRepo.securitySettings.first().encryptNewDocuments
        val safeName = Formatters.sanitizeFileName(title, "document")
        val stored = storageManager.saveFileAtomically(tempPdf, "${docId}_${safeName}.pdf", encrypt)
        val readable = storageManager.prepareReadableFile(stored)
        val count = pdfReader.getPageCount(readable).coerceAtLeast(1)
        val extracted = pdfReader.extractTextAllPages(readable).getOrDefault("")
        if (readable != stored) readable.delete()

        val entity = DocumentEntity(
            id = docId,
            title = title.ifBlank { safeName },
            docType = "PDF",
            mimeType = "application/pdf",
            categoryId = _activeDoc.value?.categoryId ?: "cat_other",
            folderId = _activeDoc.value?.folderId,
            filePath = stored.absolutePath,
            fileSizeBytes = stored.length(),
            pageCount = count,
            isEncrypted = encrypt
        )
        docRepo.saveDocumentWithDetails(entity, extractedText = extracted)
        return docId
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PdfStudioViewModel(
                context = context.applicationContext,
                docRepo = container.documentRepository,
                settingsRepo = container.settingsRepository,
                storageManager = container.storageManager,
                pdfReader = container.pdfReaderEngine,
                pdfTools = container.pdfToolsManager,
                styledPdfGenerator = container.styledPdfGenerator,
                notificationHelper = container.notificationHelper
            ) as T
        }
    }
}
