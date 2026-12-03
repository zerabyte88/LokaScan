package com.local.lokascan

import android.app.Application
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PageFilter {
    ORIGINAL,
    COLOR_ENHANCE,
    GRAYSCALE,
    DOCUMENT_CONTRAST,
    BLACK_AND_WHITE,
    WARM_PAPER,
}

@Immutable
data class ScannedPage(
    val id: Long,
    val uri: Uri,
    val rotationDegrees: Int = 0,
    val filter: PageFilter = PageFilter.ORIGINAL,
)

@Immutable
data class ScanUiState(
    val language: AppLanguage = AppLanguage.ID,
    val themeMode: AppThemeMode = AppThemeMode.AUTO,
    val saveLocation: PdfSaveLocation = PdfSaveLocation.DefaultDocuments,
    val pages: List<ScannedPage> = emptyList(),
    val selectedPageId: Long? = null,
    val sourcePdfUri: Uri? = null,
    val hasEdits: Boolean = false,
    val savedDownloadUri: Uri? = null,
    val savedFileName: String? = null,
    val savedLocationLabel: String? = null,
    val ocrText: String? = null,
    val ocrPageLabel: String? = null,
    val isSavingPdf: Boolean = false,
    val isRunningOcr: Boolean = false,
    val isExportingImage: Boolean = false,
    val busyProgressCurrent: Int? = null,
    val busyProgressTotal: Int? = null,
    val canUndoDelete: Boolean = false,
    val statusMessage: String? = null,
    val statusMessageId: Long = 0L,
    val errorMessage: String? = null,
)

class ScanViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private sealed interface OcrLabelSource {
        data class SinglePage(val pageNumber: Int) : OcrLabelSource
        data class AllPages(val pageCount: Int) : OcrLabelSource
    }

    val thumbnailCache: LruCache<String, ImageBitmap> = object : LruCache<String, ImageBitmap>(
        computeThumbnailCacheMaxSizeKb(Runtime.getRuntime().maxMemory()),
    ) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.asAndroidBitmap().allocationByteCount / 1024).coerceAtLeast(1)
    }

    private var savePdfJob: Job? = null
    private var exportImageJob: Job? = null
    private var ocrJob: Job? = null
    private var nextPageId: Long = 1L
    private var nextStatusId: Long = 0L
    private var lastDeletedSnapshot: DeletedItemSnapshot<ScannedPage, Uri>? = null
    private var lastOcrLabelSource: OcrLabelSource? = null

    private val _uiState: MutableStateFlow<ScanUiState>
    val uiState: StateFlow<ScanUiState>

    init {
        val initialState = restoreSessionState(application)
        _uiState = MutableStateFlow(initialState)
        uiState = _uiState.asStateFlow()
        persistSessionState(initialState)
    }

    fun setPendingAppendScan(append: Boolean) {
        savedStateHandle[KEY_PENDING_APPEND_SCAN] = append
    }

    fun consumePendingAppendScan(): Boolean {
        val pending = savedStateHandle.get<Boolean>(KEY_PENDING_APPEND_SCAN) == true
        savedStateHandle[KEY_PENDING_APPEND_SCAN] = false
        return pending
    }

    fun setLanguage(language: AppLanguage) {
        AppPreferences.setLanguage(getApplication(), language)
        lastDeletedSnapshot = null
        _uiState.update { current ->
            val updatedOcrLabel = if (current.ocrPageLabel != null) {
                when (val source = lastOcrLabelSource) {
                    is OcrLabelSource.SinglePage ->
                        localizedString(language, R.string.msg_ocr_page_label, source.pageNumber)
                    is OcrLabelSource.AllPages ->
                        localizedString(language, R.string.msg_ocr_all_pages_label, source.pageCount)
                    null -> current.ocrPageLabel
                }
            } else {
                null
            }
            current.copy(
                language = language,
                ocrPageLabel = updatedOcrLabel,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }
    }

    fun setThemeMode(themeMode: AppThemeMode) {
        AppPreferences.setThemeMode(getApplication(), themeMode)
        _uiState.update { it.copy(themeMode = themeMode) }
    }

    fun setDefaultSaveLocation() {
        AppPreferences.setDefaultSaveLocation(getApplication())
        _uiState.update { it.copy(saveLocation = PdfSaveLocation.DefaultDocuments) }
    }

    fun setCustomSaveLocation(treeUri: Uri, displayName: String) {
        val uriString = treeUri.toString()
        val cleanName = displayName.trim().ifBlank { "Folder" }
        AppPreferences.setCustomSaveLocation(getApplication(), uriString, cleanName)
        _uiState.update {
            it.copy(
                saveLocation = PdfSaveLocation.CustomFolder(
                    treeUri = uriString,
                    displayName = cleanName,
                ),
            )
        }
    }

    fun onScanResult(pdfUri: Uri?, pageUris: List<Uri>, append: Boolean = false) {
        val newPages = pageUris.map { uri ->
            ScannedPage(id = nextPageId++, uri = uri)
        }

        if (append) {
            if (newPages.isEmpty()) return
            ocrJob?.cancel()
            ocrJob = null
            lastDeletedSnapshot = null
            lastOcrLabelSource = null
            updateStateAndPersist { current ->
                val addedMsg = localizedQuantityString(
                    language = current.language,
                    resId = R.plurals.msg_pages_added_plural,
                    quantity = newPages.size,
                    newPages.size,
                )
                current.copy(
                    pages = current.pages + newPages,
                    hasEdits = true,
                    savedDownloadUri = null,
                    savedFileName = null,
                    savedLocationLabel = null,
                    ocrText = null,
                    ocrPageLabel = null,
                    isRunningOcr = false,
                    busyProgressCurrent = null,
                    busyProgressTotal = null,
                    canUndoDelete = false,
                    statusMessage = addedMsg,
                    statusMessageId = nextStatusMessageId(),
                    errorMessage = null,
                )
            }
            return
        }

        cancelJobsSilently()
        lastDeletedSnapshot = null
        lastOcrLabelSource = null
        thumbnailCache.evictAll()
        updateStateAndPersist { current ->
            val message = when {
                newPages.isNotEmpty() -> localizedQuantityString(
                    language = current.language,
                    resId = R.plurals.msg_pages_ready_plural,
                    quantity = newPages.size,
                    newPages.size,
                )
                pdfUri != null -> localizedString(current.language, R.string.msg_doc_ready)
                else -> null
            }
            val msgId = if (message != null) nextStatusMessageId() else nextStatusId
            ScanUiState(
                language = current.language,
                themeMode = current.themeMode,
                saveLocation = current.saveLocation,
                pages = newPages,
                sourcePdfUri = pdfUri,
                hasEdits = false,
                statusMessage = message,
                statusMessageId = msgId,
            )
        }
    }

    fun onScanError(message: String) {
        val lang = _uiState.value.language
        val fallback = localizedString(lang, R.string.msg_scan_failed)
        _uiState.update {
            it.copy(
                errorMessage = message.trim().ifBlank { fallback },
            )
        }
    }

    fun selectPage(pageId: Long?) {
        updateStateAndPersist { current ->
            val validId = pageId?.takeIf { id -> current.pages.any { it.id == id } }
            current.copy(selectedPageId = validId)
        }
    }

    fun rotatePage(pageId: Long, deltaDegrees: Int = 90) {
        updateStateAndPersist { current ->
            if (current.pages.none { it.id == pageId }) return@updateStateAndPersist current
            lastDeletedSnapshot = null
            val updatedPages = current.pages.map { page ->
                if (page.id == pageId) {
                    page.copy(
                        rotationDegrees = PageImageProcessor.normalizeRotation(
                            page.rotationDegrees + deltaDegrees,
                        ),
                    )
                } else {
                    page
                }
            }
            current.copy(
                pages = updatedPages,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
                canUndoDelete = false,
                statusMessage = if (current.canUndoDelete) null else current.statusMessage,
            )
        }
    }

    fun setPageFilter(pageId: Long, filter: PageFilter) {
        updateStateAndPersist { current ->
            val target = current.pages.firstOrNull { it.id == pageId }
                ?: return@updateStateAndPersist current
            if (target.filter == filter) return@updateStateAndPersist current
            lastDeletedSnapshot = null
            val updatedPages = current.pages.map { page ->
                if (page.id == pageId) page.copy(filter = filter) else page
            }
            current.copy(
                pages = updatedPages,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
                canUndoDelete = false,
                statusMessage = if (current.canUndoDelete) null else current.statusMessage,
            )
        }
    }

    fun applyFilterToAllPages(filter: PageFilter) {
        updateStateAndPersist { current ->
            if (current.pages.isEmpty()) return@updateStateAndPersist current
            lastDeletedSnapshot = null
            val updatedPages = applyFilterToPages(current.pages, filter)
            val changed = updatedPages !== current.pages
            val message = localizedString(current.language, R.string.msg_filter_applied_all)
            val msgId = nextStatusMessageId()
            if (changed) {
                current.copy(
                    pages = updatedPages,
                    hasEdits = true,
                    savedDownloadUri = null,
                    savedFileName = null,
                    savedLocationLabel = null,
                    canUndoDelete = false,
                    statusMessage = message,
                    statusMessageId = msgId,
                    errorMessage = null,
                )
            } else {
                current.copy(
                    canUndoDelete = false,
                    statusMessage = message,
                    statusMessageId = msgId,
                    errorMessage = null,
                )
            }
        }
    }

    fun movePage(pageId: Long, delta: Int) {
        if (delta == 0) return
        updateStateAndPersist { current ->
            val index = current.pages.indexOfFirst { it.id == pageId }
            if (index < 0) return@updateStateAndPersist current
            val reordered = reorderList(current.pages, index, index + delta)
            if (reordered === current.pages) return@updateStateAndPersist current
            lastDeletedSnapshot = null
            current.copy(
                pages = reordered,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
                canUndoDelete = false,
                statusMessage = if (current.canUndoDelete) null else current.statusMessage,
            )
        }
    }

    fun reorderPage(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        updateStateAndPersist { current ->
            val reordered = reorderList(current.pages, fromIndex, toIndex)
            if (reordered === current.pages) return@updateStateAndPersist current
            lastDeletedSnapshot = null
            current.copy(
                pages = reordered,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
                canUndoDelete = false,
                statusMessage = if (current.canUndoDelete) null else current.statusMessage,
            )
        }
    }

    fun deletePage(pageId: Long) {
        var clearedAll = false
        updateStateAndPersist { current ->
            val result = deleteItemWithSnapshot(
                items = current.pages,
                predicate = { it.id == pageId },
                sourcePdfUri = current.sourcePdfUri,
                hasEdits = current.hasEdits,
                savedDownloadUri = current.savedDownloadUri,
                savedFileName = current.savedFileName,
                savedLocationLabel = current.savedLocationLabel,
            ) ?: return@updateStateAndPersist current

            lastDeletedSnapshot = result.snapshot
            val formattedPageNumber = formatTwoDigitPageNumber(result.snapshot.index + 1)
            val deletedMsg = localizedString(
                current.language,
                R.string.status_page_deleted,
                formattedPageNumber,
            )
            val msgId = nextStatusMessageId()

            if (result.clearedAll) {
                clearedAll = true
                lastOcrLabelSource = null
                ScanUiState(
                    language = current.language,
                    themeMode = current.themeMode,
                    saveLocation = current.saveLocation,
                    canUndoDelete = true,
                    statusMessage = deletedMsg,
                    statusMessageId = msgId,
                    errorMessage = current.errorMessage,
                )
            } else {
                current.copy(
                    pages = result.remaining,
                    selectedPageId = if (current.selectedPageId == pageId) null else current.selectedPageId,
                    hasEdits = true,
                    savedDownloadUri = null,
                    savedFileName = null,
                    savedLocationLabel = null,
                    canUndoDelete = true,
                    statusMessage = deletedMsg,
                    statusMessageId = msgId,
                )
            }
        }
        if (clearedAll) {
            cancelJobsSilently()
        }
    }

    fun undoDeletePage() {
        val snapshot = lastDeletedSnapshot
        if (snapshot == null) {
            consumeStatusMessage()
            return
        }
        lastDeletedSnapshot = null
        updateStateAndPersist { current ->
            val restoredPages = restoreItemAtIndex(
                items = current.pages,
                item = snapshot.item,
                originalIndex = snapshot.index,
            )
            val restoredMsg = localizedString(current.language, R.string.status_page_restored)
            current.copy(
                pages = restoredPages,
                sourcePdfUri = snapshot.previousSourcePdfUri,
                hasEdits = snapshot.previousHasEdits,
                savedDownloadUri = snapshot.previousSavedDownloadUri,
                savedFileName = snapshot.previousSavedFileName,
                savedLocationLabel = snapshot.previousSavedLocationLabel,
                canUndoDelete = false,
                statusMessage = restoredMsg,
                statusMessageId = nextStatusMessageId(),
            )
        }
    }

    fun defaultPdfFileName(): String = "LokaScan_${currentTimestamp()}"

    fun savePdf(rawName: String, quality: PdfQuality = PdfQuality.STANDARD) {
        val snapshot = _uiState.value
        if (snapshot.isSavingPdf || snapshot.isExportingImage || snapshot.isRunningOcr) return
        val lang = snapshot.language

        val canCopySourcePdf = when {
            snapshot.pages.isEmpty() && snapshot.sourcePdfUri != null -> true
            quality == PdfQuality.STANDARD && !snapshot.hasEdits && snapshot.sourcePdfUri != null -> true
            else -> false
        }
        if (!canCopySourcePdf && snapshot.pages.isEmpty()) {
            _uiState.update {
                it.copy(
                    errorMessage = localizedString(lang, R.string.msg_no_pdf_to_save),
                )
            }
            return
        }

        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isSavingPdf = true,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            val app = getApplication<Application>()
            val resolver = app.contentResolver
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()

            fun writePdfContent(output: OutputStream) {
                if (canCopySourcePdf) {
                    val sourceUri = snapshot.sourcePdfUri!!
                    resolver.openInputStream(sourceUri)?.use { input ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            if (!isActive) {
                                throw CancellationException("PDF export cancelled")
                            }
                            val bytesRead = input.read(buffer)
                            if (bytesRead < 0) break
                            if (bytesRead > 0) {
                                output.write(buffer, 0, bytesRead)
                            }
                        }
                        output.flush()
                    } ?: throw IOException(
                        localizedString(lang, R.string.msg_source_pdf_unreadable),
                    )
                } else {
                    PageImageProcessor.writePdfToStream(
                        context = app,
                        pages = snapshot.pages,
                        outputStream = output,
                        quality = quality,
                        language = lang,
                        onPageProgress = { current, total ->
                            _uiState.update { state ->
                                if (state.isSavingPdf) {
                                    applyProgressUpdate(state, current, total)
                                } else {
                                    state
                                }
                            }
                        },
                        isCancelled = { !isActive },
                    )
                }
            }

            var createdMediaStoreUri: Uri? = null
            var createdDocumentUri: Uri? = null
            fun cleanupPartialOutput() {
                createdMediaStoreUri?.let { uri ->
                    runCatching { resolver.delete(uri, null, null) }
                }
                createdDocumentUri?.let { uri ->
                    runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                }
            }

            try {
                val savedUri: Uri = when (saveLocation) {
                    PdfSaveLocation.DefaultDocuments -> {
                        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        val pendingValues = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                            put(
                                MediaStore.MediaColumns.RELATIVE_PATH,
                                "${Environment.DIRECTORY_DOCUMENTS}/LokaScan",
                            )
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                        val targetUri = resolver.insert(collection, pendingValues)
                            ?: throw IOException(
                                localizedString(lang, R.string.msg_create_file_failed, locationLabel),
                            )
                        createdMediaStoreUri = targetUri

                        resolver.openOutputStream(targetUri)?.use { output ->
                            writePdfContent(output)
                        } ?: throw IOException(
                            localizedString(lang, R.string.msg_open_file_failed, locationLabel),
                        )

                        coroutineContext.ensureActive()
                        val publishValues = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        resolver.update(targetUri, publishValues, null, null)
                        targetUri
                    }

                    is PdfSaveLocation.CustomFolder -> {
                        val parsedTree = Uri.parse(saveLocation.treeUri)
                        val treeDocId = try {
                            DocumentsContract.getTreeDocumentId(parsedTree)
                        } catch (e: IllegalArgumentException) {
                            throw SecurityException("Invalid tree URI", e)
                        }
                        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                            parsedTree,
                            treeDocId,
                        )
                        val createdUri = DocumentsContract.createDocument(
                            resolver,
                            parentDocUri,
                            "application/pdf",
                            fileName,
                        ) ?: throw SecurityException("Unable to create document in selected folder")
                        createdDocumentUri = createdUri

                        resolver.openOutputStream(createdUri)?.use { output ->
                            writePdfContent(output)
                        } ?: throw IOException(
                            localizedString(lang, R.string.msg_open_file_failed, locationLabel),
                        )
                        coroutineContext.ensureActive()
                        createdUri
                    }
                }

                val actualFileName = resolveDisplayName(resolver, savedUri, fileName)
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        savedDownloadUri = savedUri,
                        savedFileName = actualFileName,
                        savedLocationLabel = locationLabel,
                        isSavingPdf = false,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.msg_saved_pdf,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: SecurityException) {
                cleanupPartialOutput()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        isSavingPdf = false,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            activeLang,
                            R.string.msg_folder_inaccessible,
                        ),
                    )
                }
            } catch (e: Throwable) {
                cleanupPartialOutput()
                if (e is CancellationException) throw e
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.msg_generic_error)
                    current.copy(
                        isSavingPdf = false,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            activeLang,
                            R.string.msg_save_pdf_failed,
                            detail,
                        ),
                    )
                }
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun exportPageAsJpeg(pageId: Long) {
        val snapshot = _uiState.value
        if (snapshot.isSavingPdf || snapshot.isExportingImage || snapshot.isRunningOcr) return
        val pageIndex = snapshot.pages.indexOfFirst { it.id == pageId }
        if (pageIndex < 0) return
        val targetPage = snapshot.pages[pageIndex]
        val lang = snapshot.language

        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isExportingImage = true,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        exportImageJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val resolver = app.contentResolver
            val fileName = defaultJpegFileName(currentTimestamp(), pageIndex + 1)
            val picturesLocation = "${Environment.DIRECTORY_PICTURES}/LokaScan"
            var createdImageUri: Uri? = null

            fun cleanupPartialImage() {
                createdImageUri?.let { uri ->
                    runCatching { resolver.delete(uri, null, null) }
                }
            }

            try {
                coroutineContext.ensureActive()
                val pendingValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, picturesLocation)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val targetUri = resolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    pendingValues,
                ) ?: throw IOException(
                    localizedString(lang, R.string.msg_create_file_failed, picturesLocation),
                )
                createdImageUri = targetUri

                resolver.openOutputStream(targetUri)?.use { output ->
                    coroutineContext.ensureActive()
                    val written = PageImageProcessor.writePageAsJpegToStream(
                        context = app,
                        page = targetPage,
                        outputStream = output,
                    )
                    if (!written) {
                        throw IOException(localizedString(lang, R.string.msg_generic_error))
                    }
                    output.flush()
                } ?: throw IOException(
                    localizedString(lang, R.string.msg_open_file_failed, picturesLocation),
                )

                coroutineContext.ensureActive()
                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(targetUri, publishValues, null, null)

                val actualFileName = resolveDisplayName(resolver, targetUri, fileName)
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        isExportingImage = false,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            current.language,
                            R.string.status_image_saved,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                cleanupPartialImage()
                if (e is CancellationException) throw e
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.msg_generic_error)
                    current.copy(
                        isExportingImage = false,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            activeLang,
                            R.string.error_export_image_failed,
                            detail,
                        ),
                    )
                }
            } finally {
                if (exportImageJob === currentJob) {
                    exportImageJob = null
                }
            }
        }
    }

    fun runOcrAllPages() {
        val snapshot = _uiState.value
        if (snapshot.isSavingPdf || snapshot.isExportingImage) return
        val pages = snapshot.pages
        if (pages.isEmpty()) {
            _uiState.update {
                it.copy(
                    errorMessage = localizedString(snapshot.language, R.string.msg_no_pages_ocr),
                )
            }
            return
        }

        ocrJob?.cancel()
        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isRunningOcr = true,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        ocrJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                val extracted = OcrEngine.extractAllScannedPages(
                    context = getApplication(),
                    pages = pages,
                    language = snapshot.language,
                    onPageProgress = { current, total ->
                        _uiState.update { state ->
                            if (state.isRunningOcr) {
                                applyProgressUpdate(state, current, total)
                            } else {
                                state
                            }
                        }
                    },
                )
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    if (extracted.isBlank()) {
                        lastOcrLabelSource = null
                        current.copy(
                            isRunningOcr = false,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            statusMessage = localizedString(activeLang, R.string.msg_ocr_no_text_doc),
                            statusMessageId = nextStatusMessageId(),
                        )
                    } else {
                        val label = if (pages.size == 1) {
                            lastOcrLabelSource = OcrLabelSource.SinglePage(1)
                            localizedString(activeLang, R.string.msg_ocr_page_label, 1)
                        } else {
                            lastOcrLabelSource = OcrLabelSource.AllPages(pages.size)
                            localizedString(activeLang, R.string.msg_ocr_all_pages_label, pages.size)
                        }
                        current.copy(
                            isRunningOcr = false,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            ocrText = extracted,
                            ocrPageLabel = label,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.msg_generic_error)
                    current.copy(
                        isRunningOcr = false,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(activeLang, R.string.msg_ocr_failed, detail),
                    )
                }
            } finally {
                if (ocrJob === currentJob) {
                    ocrJob = null
                }
            }
        }
    }

    fun runOcrSinglePage(pageId: Long) {
        val snapshot = _uiState.value
        if (snapshot.isSavingPdf || snapshot.isExportingImage) return
        val pages = snapshot.pages
        val pageIndex = pages.indexOfFirst { it.id == pageId }
        if (pageIndex < 0) return
        val targetPage = pages[pageIndex]

        ocrJob?.cancel()
        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isRunningOcr = true,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        ocrJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                val extracted = OcrEngine.extractPage(getApplication(), targetPage)
                coroutineContext.ensureActive()
                val pageNumber = pageIndex + 1
                _uiState.update { current ->
                    val activeLang = current.language
                    if (extracted.isBlank()) {
                        lastOcrLabelSource = null
                        current.copy(
                            isRunningOcr = false,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            statusMessage = localizedString(
                                activeLang,
                                R.string.msg_ocr_no_text_page,
                                pageNumber,
                            ),
                            statusMessageId = nextStatusMessageId(),
                        )
                    } else {
                        lastOcrLabelSource = OcrLabelSource.SinglePage(pageNumber)
                        current.copy(
                            isRunningOcr = false,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            ocrText = extracted,
                            ocrPageLabel = localizedString(
                                activeLang,
                                R.string.msg_ocr_page_label,
                                pageNumber,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.msg_generic_error)
                    current.copy(
                        isRunningOcr = false,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(activeLang, R.string.msg_ocr_failed, detail),
                    )
                }
            } finally {
                if (ocrJob === currentJob) {
                    ocrJob = null
                }
            }
        }
    }

    fun cancelActiveTask() {
        val snapshot = _uiState.value
        val hasActiveTask = snapshot.isSavingPdf ||
            snapshot.isRunningOcr ||
            snapshot.isExportingImage ||
            savePdfJob?.isActive == true ||
            ocrJob?.isActive == true ||
            exportImageJob?.isActive == true
        if (!hasActiveTask) return

        cancelJobsSilently()
        lastDeletedSnapshot = null
        _uiState.update { current ->
            applyCancelActiveTaskState(
                state = current,
                cancelledMessage = localizedString(current.language, R.string.status_task_cancelled),
                nextMessageId = nextStatusMessageId(),
            )
        }
    }

    fun updateOcrText(text: String) {
        _uiState.update { it.copy(ocrText = text) }
    }

    fun dismissOcrSheet() {
        lastOcrLabelSource = null
        _uiState.update { it.copy(ocrText = null, ocrPageLabel = null) }
    }

    fun clearSession() {
        cancelJobsSilently()
        lastDeletedSnapshot = null
        lastOcrLabelSource = null
        nextPageId = 1L
        thumbnailCache.evictAll()
        updateStateAndPersist { current ->
            ScanUiState(
                language = current.language,
                themeMode = current.themeMode,
                saveLocation = current.saveLocation,
                statusMessageId = nextStatusId,
            )
        }
    }

    fun consumeStatusMessage() {
        lastDeletedSnapshot = null
        _uiState.update(::applyConsumeStatusMessage)
    }

    fun consumeErrorMessage() {
        _uiState.update(::applyConsumeErrorMessage)
    }

    override fun onCleared() {
        super.onCleared()
        thumbnailCache.evictAll()
    }

    private fun cancelJobsSilently() {
        savePdfJob?.cancel()
        savePdfJob = null
        exportImageJob?.cancel()
        exportImageJob = null
        ocrJob?.cancel()
        ocrJob = null
    }

    private fun nextStatusMessageId(): Long = ++nextStatusId

    private inline fun updateStateAndPersist(transform: (ScanUiState) -> ScanUiState) {
        val updated = _uiState.updateAndGet(transform)
        persistSessionState(updated)
    }

    private fun restoreSessionState(application: Application): ScanUiState {
        val language = AppPreferences.getLanguage(application)
        val themeMode = AppPreferences.getThemeMode(application)
        val saveLocation = AppPreferences.getSaveLocation(application)

        val savedRecords = deserializePageRecords(
            savedStateHandle.get<List<String>>(KEY_PAGES),
        )
        val restoredPages = savedRecords.mapNotNull { record ->
            val uri = runCatching { Uri.parse(record.uriString) }.getOrNull() ?: return@mapNotNull null
            if (!isUriReadable(application, uri)) return@mapNotNull null
            ScannedPage(
                id = record.id,
                uri = uri,
                rotationDegrees = record.rotationDegrees,
                filter = record.filter,
            )
        }
        val restoredSourcePdfUri = savedStateHandle.get<String>(KEY_SOURCE_PDF_URI)
            ?.takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { Uri.parse(raw) }.getOrNull() }
            ?.takeIf { isUriReadable(application, it) }

        val hasSession = restoredPages.isNotEmpty() || restoredSourcePdfUri != null
        val restoredHasEdits = if (hasSession) {
            savedStateHandle.get<Boolean>(KEY_HAS_EDITS) == true ||
                restoredPages.size != savedRecords.size
        } else {
            false
        }
        val restoredSelectedPageId = savedStateHandle.get<Long>(KEY_SELECTED_PAGE_ID)
            ?.takeIf { id -> restoredPages.any { it.id == id } }

        nextPageId = resolveRestoredNextPageId(
            savedNextPageId = savedStateHandle.get<Long>(KEY_NEXT_PAGE_ID),
            restoredPageIds = restoredPages.map { it.id },
        )

        return ScanUiState(
            language = language,
            themeMode = themeMode,
            saveLocation = saveLocation,
            pages = restoredPages,
            selectedPageId = restoredSelectedPageId,
            sourcePdfUri = restoredSourcePdfUri,
            hasEdits = restoredHasEdits,
        )
    }

    private fun persistSessionState(state: ScanUiState) {
        val records = state.pages.map { page ->
            PersistedPageRecord(
                id = page.id,
                uriString = page.uri.toString(),
                rotationDegrees = page.rotationDegrees,
                filter = page.filter,
            )
        }
        savedStateHandle[KEY_PAGES] = serializePageRecords(records)
        savedStateHandle[KEY_SOURCE_PDF_URI] = state.sourcePdfUri?.toString()
        savedStateHandle[KEY_HAS_EDITS] = state.hasEdits
        savedStateHandle[KEY_SELECTED_PAGE_ID] = state.selectedPageId
        savedStateHandle[KEY_NEXT_PAGE_ID] = nextPageId
    }

    private fun isUriReadable(context: Context, uri: Uri): Boolean {
        val contentReadable = runCatching {
            context.contentResolver.openInputStream(uri)?.use { true } ?: false
        }.getOrDefault(false)
        if (contentReadable) return true

        if (uri.scheme == "file") {
            val file = uri.path?.let(::File)
            return file != null && file.isFile && file.canRead()
        }
        return false
    }

    private fun resolveDisplayName(
        resolver: ContentResolver,
        uri: Uri,
        fallback: String,
    ): String = runCatching {
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                cursor.getString(nameIndex)?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        }
    }.getOrNull() ?: fallback

    private fun currentTimestamp(): String =
        LocalDateTime.now().format(TIMESTAMP_FORMATTER)

    private fun localizedContext(language: AppLanguage): Context =
        AppPreferences.createLocalizedContext(getApplication(), language)

    private fun localizedString(
        language: AppLanguage,
        @StringRes resId: Int,
        vararg formatArgs: Any,
    ): String {
        val ctx = localizedContext(language)
        return if (formatArgs.isEmpty()) {
            ctx.getString(resId)
        } else {
            ctx.getString(resId, *formatArgs)
        }
    }

    private fun localizedQuantityString(
        language: AppLanguage,
        @PluralsRes resId: Int,
        quantity: Int,
        vararg formatArgs: Any,
    ): String = localizedContext(language).resources.getQuantityString(resId, quantity, *formatArgs)

    companion object {
        private val TIMESTAMP_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)

        private const val KEY_PAGES = "session_pages"
        private const val KEY_SOURCE_PDF_URI = "session_source_pdf_uri"
        private const val KEY_HAS_EDITS = "session_has_edits"
        private const val KEY_SELECTED_PAGE_ID = "session_selected_page_id"
        private const val KEY_NEXT_PAGE_ID = "session_next_page_id"
        private const val KEY_PENDING_APPEND_SCAN = "pending_append_scan"
    }
}

private val ILLEGAL_FILE_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
private val MULTI_UNDERSCORES = Regex("""_+""")
private val TRAILING_PDF_SUFFIX = Regex("""(?i)(\.pdf)+$""")
private const val MAX_FILE_BASE_LENGTH = 100

fun sanitizePdfFileName(raw: String, fallbackTimestamp: String): String {
    val withoutExtension = raw.trim().replace(TRAILING_PDF_SUFFIX, "")
    val cleaned = withoutExtension
        .replace(ILLEGAL_FILE_CHARS, "_")
        .replace(MULTI_UNDERSCORES, "_")
        .trim { it == '.' || it == '_' || it.isWhitespace() }
        .take(MAX_FILE_BASE_LENGTH)
        .trimEnd('.', '_', ' ')

    val safeBase = cleaned.ifBlank { "LokaScan_$fallbackTimestamp" }
    return "$safeBase.pdf"
}

internal fun defaultJpegFileName(timestamp: String, pageNumber: Int): String {
    val safePage = formatTwoDigitPageNumber(pageNumber)
    return "LokaScan_${timestamp}_p$safePage.jpg"
}

internal fun formatTwoDigitPageNumber(pageNumber: Int): String =
    pageNumber.coerceAtLeast(1).toString().padStart(2, '0')

internal fun computeThumbnailCacheMaxSizeKb(maxMemoryBytes: Long): Int {
    val sixteenthKb = (maxMemoryBytes / 1024L / 16L)
        .coerceIn(0L, Int.MAX_VALUE.toLong())
        .toInt()
    return minOf(16 * 1024, sixteenthKb.coerceAtLeast(4 * 1024))
}

internal data class PersistedPageRecord(
    val id: Long,
    val uriString: String,
    val rotationDegrees: Int,
    val filter: PageFilter,
)

internal fun serializePageRecords(records: List<PersistedPageRecord>): ArrayList<String> =
    ArrayList(
        records.map { record ->
            val normalizedRotation = PageImageProcessor.normalizeRotation(record.rotationDegrees)
            "${record.id}|$normalizedRotation|${record.filter.name}|${record.uriString}"
        },
    )

internal fun deserializePageRecords(encoded: List<String>?): List<PersistedPageRecord> {
    if (encoded.isNullOrEmpty()) return emptyList()
    return encoded.mapNotNull { entry ->
        val parts = entry.split('|', limit = 4)
        if (parts.size != 4) return@mapNotNull null
        val id = parts[0].toLongOrNull() ?: return@mapNotNull null
        val rotation = parts[1].toIntOrNull()?.let(PageImageProcessor::normalizeRotation) ?: 0
        val filter = PageFilter.entries.firstOrNull { it.name == parts[2] } ?: PageFilter.ORIGINAL
        val uriString = parts[3].trim()
        if (uriString.isEmpty()) return@mapNotNull null
        PersistedPageRecord(
            id = id,
            uriString = uriString,
            rotationDegrees = rotation,
            filter = filter,
        )
    }
}

internal fun resolveRestoredNextPageId(
    savedNextPageId: Long?,
    restoredPageIds: List<Long>,
): Long {
    val maxId = restoredPageIds.maxOrNull() ?: 0L
    val candidate = savedNextPageId ?: 1L
    return maxOf(1L, candidate, maxId + 1L)
}

internal data class DeletedItemSnapshot<T, U>(
    val item: T,
    val index: Int,
    val previousSourcePdfUri: U?,
    val previousHasEdits: Boolean,
    val previousSavedDownloadUri: U?,
    val previousSavedFileName: String?,
    val previousSavedLocationLabel: String?,
)

internal data class DeleteResult<T, U>(
    val remaining: List<T>,
    val snapshot: DeletedItemSnapshot<T, U>,
    val clearedAll: Boolean,
)

internal fun <T, U> deleteItemWithSnapshot(
    items: List<T>,
    predicate: (T) -> Boolean,
    sourcePdfUri: U?,
    hasEdits: Boolean,
    savedDownloadUri: U?,
    savedFileName: String?,
    savedLocationLabel: String?,
): DeleteResult<T, U>? {
    val index = items.indexOfFirst(predicate)
    if (index < 0) return null
    val removed = items[index]
    val remaining = items.toMutableList().apply { removeAt(index) }
    return DeleteResult(
        remaining = remaining,
        snapshot = DeletedItemSnapshot(
            item = removed,
            index = index,
            previousSourcePdfUri = sourcePdfUri,
            previousHasEdits = hasEdits,
            previousSavedDownloadUri = savedDownloadUri,
            previousSavedFileName = savedFileName,
            previousSavedLocationLabel = savedLocationLabel,
        ),
        clearedAll = remaining.isEmpty(),
    )
}

internal fun <T> restoreItemAtIndex(
    items: List<T>,
    item: T,
    originalIndex: Int,
): List<T> {
    val targetIndex = originalIndex.coerceIn(0, items.size)
    return items.toMutableList().apply { add(targetIndex, item) }
}

internal fun applyConsumeStatusMessage(state: ScanUiState): ScanUiState =
    state.copy(statusMessage = null, canUndoDelete = false)

internal fun applyConsumeErrorMessage(state: ScanUiState): ScanUiState =
    state.copy(errorMessage = null)

internal fun applyProgressUpdate(state: ScanUiState, current: Int, total: Int): ScanUiState =
    state.copy(
        busyProgressCurrent = current.coerceAtLeast(0),
        busyProgressTotal = total.coerceAtLeast(1),
    )

internal fun applyCancelActiveTaskState(
    state: ScanUiState,
    cancelledMessage: String,
    nextMessageId: Long,
): ScanUiState = state.copy(
    isSavingPdf = false,
    isRunningOcr = false,
    isExportingImage = false,
    busyProgressCurrent = null,
    busyProgressTotal = null,
    canUndoDelete = false,
    statusMessage = cancelledMessage,
    statusMessageId = nextMessageId,
)

fun formatOcrPages(
    pageTexts: List<String>,
    language: AppLanguage = AppLanguage.ID,
): String {
    if (pageTexts.isEmpty()) return ""
    if (pageTexts.size == 1) return pageTexts.first().trim()

    val pageLabel = if (language == AppLanguage.EN) "Page" else "Halaman"
    return pageTexts.mapIndexedNotNull { index, raw ->
        val text = raw.trim()
        if (text.isEmpty()) null else "--- $pageLabel ${index + 1} ---\n$text"
    }.joinToString(separator = "\n\n")
}

internal fun <T> reorderList(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex) return items
    if (fromIndex !in items.indices || toIndex !in items.indices) return items
    return items.toMutableList().apply {
        add(toIndex, removeAt(fromIndex))
    }
}

internal fun <T> applyFilterToItems(
    items: List<T>,
    filter: PageFilter,
    currentFilter: (T) -> PageFilter,
    withFilter: (T, PageFilter) -> T,
): List<T> {
    if (items.isEmpty() || items.all { currentFilter(it) == filter }) return items
    return items.map { item ->
        if (currentFilter(item) == filter) item else withFilter(item, filter)
    }
}

internal fun applyFilterToPages(
    pages: List<ScannedPage>,
    filter: PageFilter,
): List<ScannedPage> = applyFilterToItems(
    items = pages,
    filter = filter,
    currentFilter = { it.filter },
    withFilter = { page, nextFilter -> page.copy(filter = nextFilter) },
)
