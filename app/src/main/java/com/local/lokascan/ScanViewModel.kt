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
import com.local.lokascan.ui.UiTextStamp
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
import kotlinx.coroutines.withContext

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
    val adjustments: PageAdjustments = PageAdjustments.DEFAULT,
)

enum class PendingScanMode {
    NORMAL,
    APPEND,
    ID_CARD,
    EXTRACT_TEXT,
}

enum class BusyTaskKind {
    NONE,
    SAVING_PDF,
    EXPORTING_IMAGE,
    CONVERTING_PDF_IMAGES,
    CONVERTING_PDF_WORD,
    RUNNING_OCR,
    LOADING_PDF,
    MERGING_PDF,
    REORDERING_PDF,
    COMPRESSING_PDF,
    PROTECTING_PDF,
    UNLOCKING_PDF,
    SPLITTING_PDF,
    SIGNING_PDF,
    REDACTING_PDF,
    SANITIZING_PDF,
    NUMBERING_PDF,
}

@Immutable
data class MergePdfItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val pageCount: Int,
    val sizeBytes: Long,
)

@Immutable
data class ExistingPdfPage(
    val id: Long,
    val originalPageIndex: Int,
    val extraRotationDegrees: Int = 0,
)

@Immutable
data class ReorderPdfSession(
    val sourceUri: Uri,
    val displayName: String,
    val pages: List<ExistingPdfPage>,
    val hasEdits: Boolean = false,
)

@Immutable
data class CompressPdfTarget(
    val sourceUri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
)

@Immutable
data class SplitPdfTarget(
    val sourceUri: Uri,
    val displayName: String,
    val pageCount: Int,
)

@Immutable
data class SignPdfSession(
    val sourceUri: Uri,
    val displayName: String,
    val pageCount: Int,
    val currentPageIndex: Int,
    val centerXFraction: Float = 0.72f,
    val centerYFraction: Float = 0.80f,
    val widthFraction: Float = 0.28f,
    val signatureRevision: Int = 0,
    val includeSignature: Boolean = true,
    val textStamps: List<UiTextStamp> = emptyList(),
)

@Immutable
data class RedactPdfSession(
    val sourceUri: Uri,
    val displayName: String,
    val pageCount: Int,
)

@Immutable
data class SanitizePdfTarget(
    val sourceUri: Uri,
    val displayName: String,
    val pageCount: Int,
    val metadata: Map<String, String>,
)

@Immutable
data class PageNumbersPdfTarget(
    val sourceUri: Uri,
    val displayName: String,
    val pageCount: Int,
)

@Immutable
data class IncomingSharedPdf(
    val uri: Uri,
    val displayName: String,
)

@Immutable
data class IncomingSharedImages(
    val uris: List<Uri>,
)

@Immutable
data class ScanUiState(
    val language: AppLanguage = AppLanguage.ID,
    val themeMode: AppThemeMode = AppThemeMode.AUTO,
    val saveLocation: PdfSaveLocation = PdfSaveLocation.DefaultDocuments,
    val imageSaveLocation: ImageSaveLocation = ImageSaveLocation.DefaultPictures,
    val homeFeatures: List<HomeFeature> = DEFAULT_HOME_FEATURES,
    val hiddenFeaturesOrder: List<HomeFeature> = emptyList(),
    val recentExports: List<RecentExport> = emptyList(),
    val preferredPdfLayoutMode: PdfLayoutMode = PdfLayoutMode.STANDARD,
    val pages: List<ScannedPage> = emptyList(),
    val selectedPageId: Long? = null,
    val sourcePdfUri: Uri? = null,
    val hasEdits: Boolean = false,
    val savedDownloadUri: Uri? = null,
    val savedFileName: String? = null,
    val savedLocationLabel: String? = null,
    val ocrText: String? = null,
    val ocrPageLabel: String? = null,
    val mergePdfItems: List<MergePdfItem>? = null,
    val reorderPdfSession: ReorderPdfSession? = null,
    val compressPdfTarget: CompressPdfTarget? = null,
    val splitPdfTarget: SplitPdfTarget? = null,
    val signPdfSession: SignPdfSession? = null,
    val redactPdfSession: RedactPdfSession? = null,
    val sanitizePdfTarget: SanitizePdfTarget? = null,
    val pageNumbersPdfTarget: PageNumbersPdfTarget? = null,
    val incomingSharedPdf: IncomingSharedPdf? = null,
    val incomingSharedImages: IncomingSharedImages? = null,
    val isSavingPdf: Boolean = false,
    val isRunningOcr: Boolean = false,
    val isExportingImage: Boolean = false,
    val busyTaskKind: BusyTaskKind = BusyTaskKind.NONE,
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

    private class SaveLocationAccessException(cause: Throwable) : Exception(cause)
    private class PasswordProtectedPdfException(cause: Throwable) : Exception(cause)
    private class PdfUnreadableException(cause: Throwable? = null) : Exception(cause)

    private data class DeletedExistingPdfPageSnapshot(
        val page: ExistingPdfPage,
        val index: Int,
        val previousHasEdits: Boolean,
    )

    private sealed interface OcrLabelSource {
        data class SinglePage(val pageNumber: Int) : OcrLabelSource
        data class AllPages(val pageCount: Int) : OcrLabelSource
        data class Document(val displayName: String) : OcrLabelSource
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
    private var pdfToolJob: Job? = null
    private var nextPageId: Long = 1L
    private var nextMergeItemId: Long = 1L
    private var nextReorderPageId: Long = 1L
    private var nextStatusId: Long = 0L
    private var lastDeletedSnapshot: DeletedItemSnapshot<ScannedPage, Uri>? = null
    private var lastDeletedReorderPageSnapshot: DeletedExistingPdfPageSnapshot? = null
    private var lastOcrLabelSource: OcrLabelSource? = null

    private val _uiState: MutableStateFlow<ScanUiState>
    val uiState: StateFlow<ScanUiState>

    init {
        val initialState = restoreSessionState(application)
        _uiState = MutableStateFlow(initialState)
        uiState = _uiState.asStateFlow()
        persistSessionState(initialState)
        pruneMissingRecentExports()
    }

    fun setPendingScanMode(mode: PendingScanMode) {
        savedStateHandle[KEY_PENDING_SCAN_MODE] = mode.name
    }

    fun consumePendingScanMode(): PendingScanMode {
        val raw = savedStateHandle.get<String>(KEY_PENDING_SCAN_MODE)
        savedStateHandle[KEY_PENDING_SCAN_MODE] = null
        return PendingScanMode.entries.firstOrNull { it.name == raw } ?: PendingScanMode.NORMAL
    }

    fun setLanguage(language: AppLanguage) {
        AppPreferences.setLanguage(getApplication(), language)
        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update { current ->
            val updatedOcrLabel = if (current.ocrPageLabel != null) {
                when (val source = lastOcrLabelSource) {
                    is OcrLabelSource.SinglePage ->
                        localizedString(language, R.string.msg_ocr_page_label, source.pageNumber)
                    is OcrLabelSource.AllPages ->
                        localizedString(language, R.string.msg_ocr_all_pages_label, source.pageCount)
                    is OcrLabelSource.Document ->
                        localizedString(language, R.string.msg_ocr_document_label, source.displayName)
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
        val fallbackLabel = localizedString(_uiState.value.language, R.string.save_location_custom_title)
        val cleanName = displayName.trim().ifBlank { fallbackLabel }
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

    fun setDefaultImageSaveLocation() {
        AppPreferences.setDefaultImageSaveLocation(getApplication())
        _uiState.update { it.copy(imageSaveLocation = ImageSaveLocation.DefaultPictures) }
    }

    fun setCustomImageSaveLocation(treeUri: Uri, displayName: String) {
        val uriString = treeUri.toString()
        val fallbackLabel = localizedString(_uiState.value.language, R.string.save_location_custom_title)
        val cleanName = displayName.trim().ifBlank { fallbackLabel }
        AppPreferences.setCustomImageSaveLocation(getApplication(), uriString, cleanName)
        _uiState.update {
            it.copy(
                imageSaveLocation = ImageSaveLocation.CustomFolder(
                    treeUri = uriString,
                    displayName = cleanName,
                ),
            )
        }
    }

    suspend fun computeClearableCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        val protectedPaths = collectProtectedCachePaths(_uiState.value)
        PdfToolsEngine.computeAppCacheSizeBytes(getApplication(), protectedPaths)
    }

    suspend fun clearAppCache(): Long = withContext(Dispatchers.IO) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return@withContext 0L
        thumbnailCache.evictAll()
        val protectedPaths = collectProtectedCachePaths(snapshot)
        PdfToolsEngine.clearAppCache(getApplication(), protectedPaths)
    }

    private fun collectProtectedCachePaths(state: ScanUiState): Set<String> {
        val uris = buildList {
            state.pages.forEach { add(it.uri) }
            state.sourcePdfUri?.let { add(it) }
            state.mergePdfItems?.forEach { add(it.uri) }
            state.reorderPdfSession?.sourceUri?.let { add(it) }
            state.compressPdfTarget?.sourceUri?.let { add(it) }
            state.splitPdfTarget?.sourceUri?.let { add(it) }
            state.signPdfSession?.sourceUri?.let { add(it) }
            state.redactPdfSession?.sourceUri?.let { add(it) }
            state.sanitizePdfTarget?.sourceUri?.let { add(it) }
            state.pageNumbersPdfTarget?.sourceUri?.let { add(it) }
            state.incomingSharedPdf?.uri?.let { add(it) }
            state.incomingSharedImages?.uris?.forEach { add(it) }
        }
        val protectedPaths = mutableSetOf<String>()
        for (uri in uris) {
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val path = uri.path?.takeIf { it.isNotBlank() } ?: continue
                val file = File(path)
                protectedPaths.add(runCatching { file.canonicalPath }.getOrDefault(file.absolutePath))
            }
        }
        return protectedPaths
    }

    fun addFeatureToHome(feature: HomeFeature) {
        val updated = addHomeFeature(_uiState.value.homeFeatures, feature, MAX_HOME_FEATURES)
        if (updated === _uiState.value.homeFeatures) return
        AppPreferences.saveHomeFeatures(getApplication(), updated)
        _uiState.update { it.copy(homeFeatures = updated) }
    }

    fun removeFeatureFromHome(feature: HomeFeature) {
        val updated = removeHomeFeature(_uiState.value.homeFeatures, feature)
        if (updated.size == _uiState.value.homeFeatures.size) return
        AppPreferences.saveHomeFeatures(getApplication(), updated)
        _uiState.update { it.copy(homeFeatures = updated) }
    }

    fun moveFeatureOnHome(feature: HomeFeature, delta: Int) {
        val updated = moveHomeFeature(_uiState.value.homeFeatures, feature, delta)
        if (updated === _uiState.value.homeFeatures) return
        AppPreferences.saveHomeFeatures(getApplication(), updated)
        _uiState.update { it.copy(homeFeatures = updated) }
    }

    fun resetHomeFeaturesToDefault() {
        val defaults = AppPreferences.resetHomeFeatures(getApplication())
        _uiState.update {
            it.copy(
                homeFeatures = defaults,
                hiddenFeaturesOrder = emptyList(),
            )
        }
    }

    fun setHomeFeatures(items: List<HomeFeature>) {
        val normalized = items.distinct().take(MAX_HOME_FEATURES)
        if (normalized == _uiState.value.homeFeatures) return
        AppPreferences.saveHomeFeatures(getApplication(), normalized)
        _uiState.update { it.copy(homeFeatures = normalized) }
    }

    fun setFeatureLayout(
        pinned: List<HomeFeature>,
        available: List<HomeFeature>,
    ) {
        val normalizedPinned = pinned.distinct().take(MAX_HOME_FEATURES)
        val normalizedAvailable = resolveAvailableFeatures(normalizedPinned, available)
        val current = _uiState.value
        val currentAvailable = resolveAvailableFeatures(current.homeFeatures, current.hiddenFeaturesOrder)
        if (normalizedPinned == current.homeFeatures && normalizedAvailable == currentAvailable) return
        AppPreferences.saveHomeFeatures(getApplication(), normalizedPinned)
        AppPreferences.saveHiddenFeaturesOrder(getApplication(), normalizedAvailable)
        _uiState.update {
            it.copy(
                homeFeatures = normalizedPinned,
                hiddenFeaturesOrder = normalizedAvailable,
            )
        }
    }

    fun onScanResult(
        pdfUri: Uri?,
        pageUris: List<Uri>,
        append: Boolean = false,
        idCardMode: Boolean = false,
    ) {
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
                    busyTaskKind = if (current.busyTaskKind == BusyTaskKind.RUNNING_OCR) {
                        BusyTaskKind.NONE
                    } else {
                        current.busyTaskKind
                    },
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
                homeFeatures = current.homeFeatures,
                recentExports = current.recentExports,
                preferredPdfLayoutMode = if (idCardMode) PdfLayoutMode.ID_CARD else PdfLayoutMode.STANDARD,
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
                    val rotatedCrop = page.adjustments.cropRect.rotateClockwise(deltaDegrees)
                    page.copy(
                        rotationDegrees = PageImageProcessor.normalizeRotation(
                            page.rotationDegrees + deltaDegrees,
                        ),
                        adjustments = page.adjustments.copy(cropRect = rotatedCrop).normalized(),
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

    fun setPageAdjustments(pageId: Long, adjustments: PageAdjustments) {
        val normalized = adjustments.normalized()
        updateStateAndPersist { current ->
            val target = current.pages.firstOrNull { it.id == pageId }
                ?: return@updateStateAndPersist current
            if (target.adjustments == normalized) return@updateStateAndPersist current
            lastDeletedSnapshot = null
            val updatedPages = current.pages.map { page ->
                if (page.id == pageId) page.copy(adjustments = normalized) else page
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

    fun applyToneAdjustmentsToAllPages(sourcePageId: Long) {
        updateStateAndPersist { current ->
            val source = current.pages.firstOrNull { it.id == sourcePageId }
                ?: return@updateStateAndPersist current
            if (current.pages.isEmpty()) return@updateStateAndPersist current
            lastDeletedSnapshot = null
            val targetBrightness = source.adjustments.brightness
            val targetContrast = source.adjustments.contrast
            var changed = false
            val updatedPages = current.pages.map { page ->
                if (page.adjustments.brightness == targetBrightness &&
                    page.adjustments.contrast == targetContrast
                ) {
                    page
                } else {
                    changed = true
                    page.copy(
                        adjustments = page.adjustments.copy(
                            brightness = targetBrightness,
                            contrast = targetContrast,
                        ).normalized(),
                    )
                }
            }
            val message = localizedString(current.language, R.string.msg_adjustments_applied_all)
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
                    homeFeatures = current.homeFeatures,
                    recentExports = current.recentExports,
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
        if (lastDeletedReorderPageSnapshot != null && _uiState.value.reorderPdfSession != null) {
            undoDeleteExistingPdfPage()
            return
        }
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

    fun defaultMergedPdfFileName(): String = defaultMergedPdfName(currentTimestamp())

    fun defaultEditedPdfFileName(originalName: String): String =
        defaultEditedPdfName(originalName, currentTimestamp())

    fun defaultCompressedPdfFileName(originalName: String): String =
        defaultCompressedPdfName(originalName, currentTimestamp())

    fun defaultDocxFileName(originalDisplayName: String): String =
        DocxWriter.defaultDocxStem(originalDisplayName, currentTimestamp())

    fun defaultWatermarkedPdfFileName(
        sourcePdfUri: Uri,
        displayNameOverride: String? = null,
    ): String =
        defaultWatermarkedPdfName(
            originalDisplayName = displayNameOverride?.takeIf { it.isNotBlank() }
                ?: resolvePdfDisplayName(sourcePdfUri),
            timestamp = currentTimestamp(),
        )

    fun defaultProtectedPdfFileName(
        sourceUri: Uri,
        displayNameOverride: String? = null,
    ): String =
        defaultProtectedPdfName(
            originalName = displayNameOverride?.takeIf { it.isNotBlank() }
                ?: resolvePdfDisplayName(sourceUri),
            timestamp = currentTimestamp(),
        )

    fun defaultSignedPdfFileName(originalName: String): String =
        defaultSignedPdfName(originalName, currentTimestamp())

    fun defaultRedactedPdfFileName(originalName: String): String =
        defaultRedactedPdfName(originalName, currentTimestamp())

    fun defaultSanitizedPdfFileName(originalName: String): String =
        defaultSanitizedPdfName(originalName, currentTimestamp())

    fun defaultNumberedPdfFileName(originalName: String): String =
        defaultNumberedPdfName(originalName, currentTimestamp())

    fun resolvePdfDisplayName(uri: Uri): String {
        val app = getApplication<Application>()
        return resolveDisplayName(app.contentResolver, uri, defaultPdfFileName())
    }

    fun isUriReadable(uri: Uri): Boolean = isUriReadable(getApplication(), uri)

    fun removeRecentExport(uri: String) {
        val updated = AppPreferences.removeRecentExport(getApplication(), uri)
        _uiState.update { it.copy(recentExports = updated) }
    }

    fun clearRecentExports() {
        AppPreferences.clearRecentExports(getApplication())
        _uiState.update { it.copy(recentExports = emptyList()) }
    }

    fun onRecentExportMissing(uri: String) {
        val updated = AppPreferences.removeRecentExport(getApplication(), uri)
        _uiState.update { current ->
            current.copy(
                recentExports = updated,
                errorMessage = localizedString(current.language, R.string.error_recent_file_missing),
            )
        }
    }

    fun savePdf(
        rawName: String,
        quality: PdfQuality = PdfQuality.STANDARD,
        layoutMode: PdfLayoutMode = PdfLayoutMode.STANDARD,
        watermarkText: String = "",
        paperSize: PdfPaperSize = PdfPaperSize.A4,
        searchablePdf: Boolean = false,
        pageNumberOptions: ScanPageNumberOptions = ScanPageNumberOptions(),
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language
        val sanitizedWatermark = PageImageProcessor.sanitizeWatermarkText(watermarkText)
        val hasManualAdjustments = snapshot.pages.any { !it.adjustments.isDefault }

        val canCopySourcePdf = shouldCopySourcePdf(
            hasPages = snapshot.pages.isNotEmpty(),
            hasSourcePdf = snapshot.sourcePdfUri != null,
            quality = quality,
            hasEdits = snapshot.hasEdits,
            layoutMode = layoutMode,
            watermarkText = sanitizedWatermark,
            paperSize = paperSize,
            searchablePdf = searchablePdf,
            hasPageNumbers = pageNumberOptions.enabled,
            hasManualAdjustments = hasManualAdjustments,
        )
        val canWatermarkSourcePdfOnly =
            snapshot.pages.isEmpty() && snapshot.sourcePdfUri != null && sanitizedWatermark.isNotBlank()
        if (!canCopySourcePdf && !canWatermarkSourcePdfOnly && snapshot.pages.isEmpty()) {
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
                busyTaskKind = BusyTaskKind.SAVING_PDF,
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
            var writtenSourcePageCount = 1

            try {
                val (savedUri, actualFileName) = writePdfToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    when {
                        canCopySourcePdf -> {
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
                        }

                        canWatermarkSourcePdfOnly -> {
                            val sourceUri = snapshot.sourcePdfUri
                            writtenSourcePageCount = try {
                                PageImageProcessor.writeWatermarkedPdfFromPdf(
                                    context = app,
                                    sourcePdfUri = sourceUri,
                                    outputStream = output,
                                    watermarkText = sanitizedWatermark,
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
                            } catch (e: SecurityException) {
                                throw PasswordProtectedPdfException(e)
                            }
                        }

                        else -> {
                            PageImageProcessor.writePdfToStream(
                                context = app,
                                pages = snapshot.pages,
                                outputStream = output,
                                quality = quality,
                                language = lang,
                                layoutMode = layoutMode,
                                watermarkText = sanitizedWatermark,
                                paperSize = paperSize,
                                searchablePdf = searchablePdf,
                                pageNumberOptions = pageNumberOptions,
                                pageAdjustments = { it.adjustments },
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
                }

                val exportedPageCount = if (layoutMode == PdfLayoutMode.ID_CARD && snapshot.pages.isNotEmpty()) {
                    (snapshot.pages.size + 1) / 2
                } else if (snapshot.pages.isNotEmpty()) {
                    snapshot.pages.size
                } else {
                    writtenSourcePageCount.coerceAtLeast(1)
                }
                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = exportedPageCount,
                        savedAtMillis = System.currentTimeMillis(),
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        savedDownloadUri = savedUri,
                        savedFileName = actualFileName,
                        savedLocationLabel = locationLabel,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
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
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.msg_folder_inaccessible,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.msg_generic_error,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun watermarkExistingPdf(
        sourcePdfUri: Uri,
        rawName: String,
        watermarkText: String,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val sanitizedWatermark = PageImageProcessor.sanitizeWatermarkText(watermarkText)
        if (sanitizedWatermark.isBlank()) return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.SAVING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            var renderedPageCount = 0

            try {
                if (!isUriReadable(app, sourcePdfUri)) {
                    throw PdfUnreadableException()
                }
                val (savedUri, actualFileName) = writePdfToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    renderedPageCount = try {
                        PageImageProcessor.writeWatermarkedPdfFromPdf(
                            context = app,
                            sourcePdfUri = sourcePdfUri,
                            outputStream = output,
                            watermarkText = sanitizedWatermark,
                            quality = PdfQuality.STANDARD,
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
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (renderedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = renderedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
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
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun convertPdfToImages(
        sourcePdfUri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language
        val targetSaveLocation = snapshot.imageSaveLocation
        val locationLabel = targetSaveLocation.displayLabel()

        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isExportingImage = true,
                busyTaskKind = BusyTaskKind.CONVERTING_PDF_IMAGES,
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
            val baseStem = displayNameOverride?.takeIf { it.isNotBlank() }
                ?: resolveDisplayName(
                    resolver = resolver,
                    uri = sourcePdfUri,
                    fallback = "LokaScan_${currentTimestamp()}",
                )
            val createdUris = mutableListOf<Pair<Uri, Boolean>>()

            fun cleanupCreatedImages() {
                createdUris.forEach { (uri, isDocumentTree) ->
                    if (isDocumentTree) {
                        runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                    } else {
                        runCatching { resolver.delete(uri, null, null) }
                    }
                }
                createdUris.clear()
            }

            try {
                if (!isUriReadable(app, sourcePdfUri)) {
                    throw PdfUnreadableException()
                }
                coroutineContext.ensureActive()

                val isCustomFolder = targetSaveLocation is ImageSaveLocation.CustomFolder
                val totalWritten = PageImageProcessor.renderPdfPagesAsJpeg(
                    context = app,
                    sourcePdfUri = sourcePdfUri,
                    onPageProgress = { current, total ->
                        _uiState.update { state ->
                            if (state.isExportingImage) {
                                applyProgressUpdate(state, current, total)
                            } else {
                                state
                            }
                        }
                    },
                    isCancelled = { !isActive },
                    onWritePage = { pageIndex, totalPages, writeTo ->
                        coroutineContext.ensureActive()
                        val fileName = pdfPageImageFileName(
                            baseStem = baseStem,
                            pageNumber = pageIndex + 1,
                            totalPages = totalPages,
                        )
                        val (savedUri, _) = writeImageToSaveLocation(
                            app = app,
                            imageSaveLocation = targetSaveLocation,
                            locationLabel = locationLabel,
                            fileName = fileName,
                            language = lang,
                            checkActive = { coroutineContext.ensureActive() },
                            writeContent = { output ->
                                writeTo(output)
                                output.flush()
                            },
                        )
                        createdUris.add(savedUri to isCustomFolder)
                    },
                )

                if (totalWritten <= 0) {
                    throw PdfUnreadableException()
                }

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedQuantityString(
                            language = current.language,
                            resId = R.plurals.status_pdf_images_saved_plural,
                            quantity = totalWritten,
                            totalWritten,
                            locationLabel,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: SaveLocationAccessException) {
                cleanupCreatedImages()
                _uiState.update { current ->
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            current.language,
                            R.string.msg_folder_inaccessible,
                        ),
                    )
                }
            } catch (e: SecurityException) {
                cleanupCreatedImages()
                _uiState.update { current ->
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            current.language,
                            R.string.error_pdf_password_protected,
                        ),
                    )
                }
            } catch (e: PdfUnreadableException) {
                cleanupCreatedImages()
                _uiState.update { current ->
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            current.language,
                            R.string.error_pdf_unreadable,
                        ),
                    )
                }
            } catch (e: Throwable) {
                cleanupCreatedImages()
                if (e is CancellationException) throw e
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.msg_generic_error)
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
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

    fun exportPageAsJpeg(pageId: Long) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val pageIndex = snapshot.pages.indexOfFirst { it.id == pageId }
        if (pageIndex < 0) return
        val targetPage = snapshot.pages[pageIndex]
        val lang = snapshot.language
        val targetSaveLocation = snapshot.imageSaveLocation
        val locationLabel = targetSaveLocation.displayLabel()

        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isExportingImage = true,
                busyTaskKind = BusyTaskKind.EXPORTING_IMAGE,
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
            val fileName = defaultJpegFileName(currentTimestamp(), pageIndex + 1)

            try {
                coroutineContext.ensureActive()
                val (_, actualFileName) = writeImageToSaveLocation(
                    app = app,
                    imageSaveLocation = targetSaveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                    writeContent = { output ->
                        coroutineContext.ensureActive()
                        val written = PageImageProcessor.writePageAsJpegToStream(
                            context = app,
                            page = targetPage,
                            outputStream = output,
                            adjustments = targetPage.adjustments,
                        )
                        if (!written) {
                            throw IOException(localizedString(lang, R.string.msg_generic_error))
                        }
                        output.flush()
                    },
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            current.language,
                            R.string.status_image_saved,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: SaveLocationAccessException) {
                _uiState.update { current ->
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            current.language,
                            R.string.msg_folder_inaccessible,
                        ),
                    )
                }
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.msg_generic_error)
                    current.copy(
                        isExportingImage = false,
                        busyTaskKind = BusyTaskKind.NONE,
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

    fun runOcrFromScannedUris(uris: List<Uri>) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot) && snapshot.busyTaskKind != BusyTaskKind.RUNNING_OCR) return
        if (uris.isEmpty()) {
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
                busyTaskKind = BusyTaskKind.RUNNING_OCR,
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
                val extracted = OcrEngine.extractFromImageUris(
                    context = getApplication(),
                    uris = uris,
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
                            busyTaskKind = BusyTaskKind.NONE,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            statusMessage = localizedString(activeLang, R.string.msg_ocr_no_text_doc),
                            statusMessageId = nextStatusMessageId(),
                        )
                    } else {
                        val label = if (uris.size == 1) {
                            lastOcrLabelSource = OcrLabelSource.SinglePage(1)
                            localizedString(activeLang, R.string.msg_ocr_page_label, 1)
                        } else {
                            lastOcrLabelSource = OcrLabelSource.AllPages(uris.size)
                            localizedString(activeLang, R.string.msg_ocr_all_pages_label, uris.size)
                        }
                        current.copy(
                            isRunningOcr = false,
                            busyTaskKind = BusyTaskKind.NONE,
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
                        busyTaskKind = BusyTaskKind.NONE,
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

    fun runOcrFromDocumentUri(
        uri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot) && snapshot.busyTaskKind != BusyTaskKind.RUNNING_OCR) return

        ocrJob?.cancel()
        lastDeletedSnapshot = null
        _uiState.update {
            it.copy(
                isRunningOcr = true,
                busyTaskKind = BusyTaskKind.RUNNING_OCR,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        ocrJob = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val displayName = displayNameOverride?.takeIf { it.isNotBlank() }
                ?: resolvePdfDisplayName(uri)
            val mimeType = runCatching { app.contentResolver.getType(uri) }.getOrNull()
            val isPdf = mimeType.equals("application/pdf", ignoreCase = true) ||
                (
                    mimeType == null && (
                        displayName.endsWith(".pdf", ignoreCase = true) ||
                            uri.lastPathSegment?.endsWith(".pdf", ignoreCase = true) == true
                        )
                    )

            try {
                val extracted = if (isPdf) {
                    OcrEngine.extractFromPdfUri(
                        context = app,
                        pdfUri = uri,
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
                } else {
                    OcrEngine.extractText(
                        context = app,
                        imageUri = uri,
                    )
                }
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    if (extracted.isBlank()) {
                        lastOcrLabelSource = null
                        current.copy(
                            isRunningOcr = false,
                            busyTaskKind = BusyTaskKind.NONE,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            statusMessage = localizedString(activeLang, R.string.msg_ocr_no_text_doc),
                            statusMessageId = nextStatusMessageId(),
                        )
                    } else {
                        lastOcrLabelSource = OcrLabelSource.Document(displayName)
                        current.copy(
                            isRunningOcr = false,
                            busyTaskKind = BusyTaskKind.NONE,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            ocrText = extracted,
                            ocrPageLabel = localizedString(
                                activeLang,
                                R.string.msg_ocr_document_label,
                                displayName,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                _uiState.update { current ->
                    val activeLang = current.language
                    val message = if (isPdf) {
                        localizedString(activeLang, R.string.error_pdf_password_protected)
                    } else {
                        val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: localizedString(activeLang, R.string.msg_generic_error)
                        localizedString(activeLang, R.string.msg_ocr_failed, detail)
                    }
                    current.copy(
                        isRunningOcr = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = message,
                    )
                }
            } catch (e: IOException) {
                _uiState.update { current ->
                    val activeLang = current.language
                    val message = if (isPdf) {
                        localizedString(activeLang, R.string.error_pdf_unreadable)
                    } else {
                        val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: localizedString(activeLang, R.string.msg_generic_error)
                        localizedString(activeLang, R.string.msg_ocr_failed, detail)
                    }
                    current.copy(
                        isRunningOcr = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = message,
                    )
                }
            } catch (e: Exception) {
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.msg_generic_error)
                    current.copy(
                        isRunningOcr = false,
                        busyTaskKind = BusyTaskKind.NONE,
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

    fun startMergeSession(
        uris: List<Uri>,
        displayNames: Map<Uri, String> = emptyMap(),
    ) {
        loadMergeFiles(uris = uris, append = false, displayNames = displayNames)
    }

    fun addMergeFiles(uris: List<Uri>) {
        loadMergeFiles(uris = uris, append = true)
    }

    private fun loadMergeFiles(
        uris: List<Uri>,
        append: Boolean,
        displayNames: Map<Uri, String> = emptyMap(),
    ) {
        if (uris.isEmpty()) return
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                PdfToolsEngine.ensureInitialized(app)
                val loadedItems = ArrayList<MergePdfItem>(uris.size)
                for (uri in uris) {
                    coroutineContext.ensureActive()
                    val overrideName = displayNames[uri]?.takeIf { it.isNotBlank() }
                    val meta = PdfToolsEngine.inspectPdfMeta(
                        context = app,
                        uri = uri,
                        fallbackName = overrideName ?: defaultPdfFileName(),
                    )
                    if (meta.pageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                    loadedItems.add(
                        MergePdfItem(
                            id = nextMergeItemId++,
                            uri = uri,
                            displayName = overrideName ?: meta.displayName,
                            pageCount = meta.pageCount,
                            sizeBytes = meta.sizeBytes,
                        ),
                    )
                }
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val combined = if (append) {
                        current.mergePdfItems.orEmpty() + loadedItems
                    } else {
                        loadedItems
                    }
                    val hintMessage = if (!append && combined.size < 2) {
                        localizedString(current.language, R.string.merge_need_two_files)
                    } else {
                        null
                    }
                    current.copy(
                        mergePdfItems = combined,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = hintMessage,
                        statusMessageId = if (hintMessage != null) nextStatusMessageId() else current.statusMessageId,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun moveMergeFile(itemId: Long, delta: Int) {
        if (delta == 0) return
        _uiState.update { current ->
            val items = current.mergePdfItems ?: return@update current
            val index = items.indexOfFirst { it.id == itemId }
            if (index < 0) return@update current
            val reordered = reorderList(items, index, index + delta)
            if (reordered === items) return@update current
            current.copy(mergePdfItems = reordered)
        }
    }

    fun removeMergeFile(itemId: Long) {
        _uiState.update { current ->
            val items = current.mergePdfItems ?: return@update current
            val remaining = items.filterNot { it.id == itemId }
            current.copy(mergePdfItems = remaining)
        }
    }

    fun closeMergeSession() {
        pdfToolJob?.cancel()
        pdfToolJob = null
        _uiState.update { current ->
            current.copy(
                mergePdfItems = null,
                busyTaskKind = if (current.busyTaskKind == BusyTaskKind.LOADING_PDF) {
                    BusyTaskKind.NONE
                } else {
                    current.busyTaskKind
                },
                errorMessage = null,
            )
        }
    }

    fun saveMergedPdf(rawName: String) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val items = snapshot.mergePdfItems.orEmpty()
        val lang = snapshot.language
        if (items.size < 2) {
            _uiState.update {
                it.copy(errorMessage = localizedString(lang, R.string.merge_need_two_files))
            }
            return
        }

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.MERGING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            val sourceUris = items.map { it.uri }
            var mergedPageCount = 0

            try {
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writePdfToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    mergedPageCount = try {
                        PdfToolsEngine.mergePdfsToStream(
                            context = app,
                            sourceUris = sourceUris,
                            outputStream = output,
                            onFileProgress = { current, total ->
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
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (mergedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = mergedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        mergePdfItems = null,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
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
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun startReorderPdfSession(
        uri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                PdfToolsEngine.ensureInitialized(app)
                val overrideName = displayNameOverride?.takeIf { it.isNotBlank() }
                val meta = PdfToolsEngine.inspectPdfMeta(
                    context = app,
                    uri = uri,
                    fallbackName = overrideName ?: resolvePdfDisplayName(uri),
                )
                if (meta.pageCount <= 0) {
                    throw PdfUnreadableException()
                }
                val pages = buildInitialPdfPageOperations(meta.pageCount).map { op ->
                    ExistingPdfPage(
                        id = nextReorderPageId++,
                        originalPageIndex = op.originalPageIndex,
                        extraRotationDegrees = op.extraRotationDegrees,
                    )
                }
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        reorderPdfSession = ReorderPdfSession(
                            sourceUri = uri,
                            displayName = overrideName ?: meta.displayName,
                            pages = pages,
                            hasEdits = false,
                        ),
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun reorderExistingPdfPage(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        _uiState.update { current ->
            val session = current.reorderPdfSession ?: return@update current
            val reordered = reorderList(session.pages, fromIndex, toIndex)
            if (reordered === session.pages) return@update current
            lastDeletedReorderPageSnapshot = null
            current.copy(
                reorderPdfSession = session.copy(
                    pages = reordered,
                    hasEdits = true,
                ),
                canUndoDelete = false,
                statusMessage = if (current.canUndoDelete) null else current.statusMessage,
            )
        }
    }

    fun rotateExistingPdfPage(pageId: Long, deltaDegrees: Int = 90) {
        _uiState.update { current ->
            val session = current.reorderPdfSession ?: return@update current
            if (session.pages.none { it.id == pageId }) return@update current
            lastDeletedReorderPageSnapshot = null
            val updatedPages = session.pages.map { page ->
                if (page.id == pageId) {
                    page.copy(
                        extraRotationDegrees = applyPdfPageRotation(
                            existingRotation = page.extraRotationDegrees,
                            deltaDegrees = deltaDegrees,
                        ),
                    )
                } else {
                    page
                }
            }
            current.copy(
                reorderPdfSession = session.copy(
                    pages = updatedPages,
                    hasEdits = true,
                ),
                canUndoDelete = false,
                statusMessage = if (current.canUndoDelete) null else current.statusMessage,
            )
        }
    }

    fun deleteExistingPdfPage(pageId: Long) {
        _uiState.update { current ->
            val session = current.reorderPdfSession ?: return@update current
            val index = session.pages.indexOfFirst { it.id == pageId }
            if (index < 0) return@update current
            if (session.pages.size <= 1) {
                return@update current.copy(
                    errorMessage = localizedString(current.language, R.string.reorder_no_pages_left),
                )
            }
            val removed = session.pages[index]
            val remaining = session.pages.toMutableList().apply { removeAt(index) }
            lastDeletedReorderPageSnapshot = DeletedExistingPdfPageSnapshot(
                page = removed,
                index = index,
                previousHasEdits = session.hasEdits,
            )
            val deletedMsg = localizedString(
                current.language,
                R.string.status_page_deleted,
                formatTwoDigitPageNumber(index + 1),
            )
            current.copy(
                reorderPdfSession = session.copy(
                    pages = remaining,
                    hasEdits = true,
                ),
                canUndoDelete = true,
                statusMessage = deletedMsg,
                statusMessageId = nextStatusMessageId(),
                errorMessage = null,
            )
        }
    }

    fun undoDeleteExistingPdfPage() {
        val snapshot = lastDeletedReorderPageSnapshot
        if (snapshot == null) {
            consumeStatusMessage()
            return
        }
        lastDeletedReorderPageSnapshot = null
        _uiState.update { current ->
            val session = current.reorderPdfSession ?: return@update current.copy(
                canUndoDelete = false,
                statusMessage = null,
            )
            val restored = restoreItemAtIndex(
                items = session.pages,
                item = snapshot.page,
                originalIndex = snapshot.index,
            )
            current.copy(
                reorderPdfSession = session.copy(
                    pages = restored,
                    hasEdits = snapshot.previousHasEdits,
                ),
                canUndoDelete = false,
                statusMessage = localizedString(current.language, R.string.status_page_restored),
                statusMessageId = nextStatusMessageId(),
            )
        }
    }

    fun closeReorderPdfSession() {
        pdfToolJob?.cancel()
        pdfToolJob = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update { current ->
            current.copy(
                reorderPdfSession = null,
                busyTaskKind = if (current.busyTaskKind == BusyTaskKind.LOADING_PDF) {
                    BusyTaskKind.NONE
                } else {
                    current.busyTaskKind
                },
                canUndoDelete = false,
                statusMessage = if (current.canUndoDelete) null else current.statusMessage,
                errorMessage = null,
            )
        }
    }

    fun saveReorderedPdf(rawName: String) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val session = snapshot.reorderPdfSession ?: return
        val lang = snapshot.language
        if (session.pages.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = localizedString(lang, R.string.reorder_no_pages_left))
            }
            return
        }

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.REORDERING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            val pagePlan = session.pages.map { page ->
                PdfPageOperation(
                    originalPageIndex = page.originalPageIndex,
                    extraRotationDegrees = page.extraRotationDegrees,
                )
            }
            var savedPageCount = 0

            try {
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writePdfToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    savedPageCount = try {
                        PdfToolsEngine.reorderPdfToStream(
                            context = app,
                            sourceUri = session.sourceUri,
                            pagePlan = pagePlan,
                            outputStream = output,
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
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (savedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = savedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        reorderPdfSession = null,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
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
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun prepareCompressPdf(
        uri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                PdfToolsEngine.ensureInitialized(app)
                val overrideName = displayNameOverride?.takeIf { it.isNotBlank() }
                val meta = PdfToolsEngine.inspectPdfMeta(
                    context = app,
                    uri = uri,
                    fallbackName = overrideName ?: resolvePdfDisplayName(uri),
                )
                if (meta.pageCount <= 0) {
                    throw PdfUnreadableException()
                }
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        compressPdfTarget = CompressPdfTarget(
                            sourceUri = uri,
                            displayName = overrideName ?: meta.displayName,
                            sizeBytes = meta.sizeBytes,
                            pageCount = meta.pageCount,
                        ),
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun dismissCompressPdfDialog() {
        _uiState.update { it.copy(compressPdfTarget = null) }
    }

    fun compressExistingPdf(
        target: CompressPdfTarget,
        rawName: String,
        level: PdfCompressionLevel,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                compressPdfTarget = null,
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.COMPRESSING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            var compressionResult: PdfCompressionResult? = null

            try {
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writePdfToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    compressionResult = try {
                        PdfToolsEngine.compressPdfToStream(
                            context = app,
                            sourceUri = target.sourceUri,
                            level = level,
                            outputStream = output,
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
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (compressionResult.pageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val result = compressionResult ?: PdfCompressionResult(
                    pageCount = target.pageCount.coerceAtLeast(1),
                    originalSizeBytes = target.sizeBytes,
                    compressedSizeBytes = 0L,
                )
                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = result.pageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    val beforeSize = if (result.originalSizeBytes > 0L) {
                        result.originalSizeBytes
                    } else {
                        target.sizeBytes
                    }
                    val afterSize = result.compressedSizeBytes
                    val statusMsg = if (beforeSize > 0L && afterSize > 0L && afterSize < beforeSize) {
                        localizedString(
                            activeLang,
                            R.string.status_pdf_compressed,
                            formatFileSizeBytes(beforeSize),
                            formatFileSizeBytes(afterSize),
                        )
                    } else {
                        localizedString(
                            activeLang,
                            R.string.status_pdf_compressed_no_reduction,
                            formatFileSizeBytes(afterSize.coerceAtLeast(0L)),
                        )
                    }
                    current.copy(
                        recentExports = updatedRecents,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = statusMsg,
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun convertPdfToWord(
        sourcePdfUri: Uri,
        rawName: String,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.CONVERTING_PDF_WORD,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()

            try {
                if (!isUriReadable(app, sourcePdfUri)) {
                    throw PdfUnreadableException()
                }
                PdfToolsEngine.ensureInitialized(app)
                val pagesText = try {
                    PdfToolsEngine.extractPdfPagesTextHybrid(
                        context = app,
                        sourceUri = sourcePdfUri,
                        onPageProgress = { current, total ->
                            _uiState.update { state ->
                                if (state.busyTaskKind == BusyTaskKind.CONVERTING_PDF_WORD) {
                                    applyProgressUpdate(state, current, total)
                                } else {
                                    state
                                }
                            }
                        },
                        isCancelled = { !isActive },
                    )
                } catch (e: SecurityException) {
                    throw PasswordProtectedPdfException(e)
                }

                coroutineContext.ensureActive()
                if (pagesText.isEmpty() || pagesText.all { it.isBlank() }) {
                    _uiState.update { current ->
                        current.copy(
                            busyTaskKind = BusyTaskKind.NONE,
                            busyProgressCurrent = null,
                            busyProgressTotal = null,
                            errorMessage = localizedString(
                                current.language,
                                R.string.error_pdf_no_text_for_word,
                            ),
                        )
                    }
                    return@launch
                }

                val fileName = DocxWriter.sanitizeDocxFileName(rawName, currentTimestamp())
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_DOCX,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    DocxWriter.writePagesToDocx(pagesText, output)
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = pagesText.size.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_DOCX,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.msg_saved_docx,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_docx_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun protectExistingPdf(
        sourcePdfUri: Uri,
        rawName: String,
        password: String,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language
        if (password.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = localizedString(lang, R.string.protect_dialog_password_empty))
            }
            return
        }

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.PROTECTING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            var protectedPageCount = 0

            try {
                if (!isUriReadable(app, sourcePdfUri)) {
                    throw PdfUnreadableException()
                }
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_PDF,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    protectedPageCount = try {
                        PdfToolsEngine.protectPdfToStream(
                            context = app,
                            sourceUri = sourcePdfUri,
                            password = password,
                            outputStream = output,
                            language = lang,
                            isCancelled = { !isActive },
                        )
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (protectedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = protectedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_PDF,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.status_pdf_protected,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun hasSavedSignature(): Boolean = SignatureStorage.hasSavedSignature(getApplication())

    fun saveDrawnSignature(
        strokes: List<List<Pair<Float, Float>>>,
        inkColor: SignatureInkColor = SignatureInkColor.BLACK,
    ): Boolean {
        val bitmap = SignatureStorage.renderStrokesToBitmap(
            strokes = strokes,
            strokeColor = inkColor.argb,
        ) ?: return false
        return try {
            val saved = SignatureStorage.saveSignatureBitmap(getApplication(), bitmap)
            if (saved) {
                _uiState.update { current ->
                    val session = current.signPdfSession ?: return@update current
                    current.copy(
                        signPdfSession = session.copy(
                            signatureRevision = session.signatureRevision + 1,
                            includeSignature = true,
                        ),
                    )
                }
            }
            saved
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    fun defaultUnlockedPdfFileName(sourceUri: Uri, displayNameOverride: String? = null): String {
        val originalName = displayNameOverride?.takeIf { it.isNotBlank() }
            ?: resolvePdfDisplayName(sourceUri)
        return defaultUnlockedPdfName(originalName, currentTimestamp())
    }

    fun defaultSplitPdfFileName(originalName: String): String =
        defaultSplitPdfName(originalName, currentTimestamp())

    fun unlockExistingPdf(
        sourcePdfUri: Uri,
        rawName: String,
        password: String,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language
        if (password.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = localizedString(lang, R.string.protect_dialog_password_empty))
            }
            return
        }

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.UNLOCKING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            var unlockedPageCount = 0

            try {
                if (!isUriReadable(app, sourcePdfUri)) {
                    throw PdfUnreadableException()
                }
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_PDF,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    unlockedPageCount = try {
                        PdfToolsEngine.unlockPdfToStream(
                            context = app,
                            sourceUri = sourcePdfUri,
                            password = password,
                            outputStream = output,
                            language = lang,
                            isCancelled = { !isActive },
                        )
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (unlockedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = unlockedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_PDF,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.status_pdf_unlocked,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_wrong_password,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun prepareSplitPdf(uri: Uri, displayNameOverride: String? = null) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                if (!isUriReadable(app, uri)) {
                    throw PdfUnreadableException()
                }
                val fallback = displayNameOverride?.takeIf { it.isNotBlank() } ?: defaultPdfFileName()
                val meta = try {
                    PdfToolsEngine.inspectPdfMeta(app, uri, fallback)
                } catch (e: SecurityException) {
                    throw PasswordProtectedPdfException(e)
                }
                if (meta.pageCount <= 0) {
                    throw PdfUnreadableException()
                }
                val resolvedName = displayNameOverride?.takeIf { it.isNotBlank() } ?: meta.displayName
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        splitPdfTarget = SplitPdfTarget(
                            sourceUri = uri,
                            displayName = resolvedName,
                            pageCount = meta.pageCount,
                        ),
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun dismissSplitPdfDialog() {
        _uiState.update { it.copy(splitPdfTarget = null) }
    }

    fun splitExistingPdf(
        target: SplitPdfTarget,
        rawName: String,
        pageIndices: List<Int>,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language
        if (pageIndices.isEmpty()) {
            _uiState.update {
                it.copy(
                    errorMessage = localizedString(lang, R.string.split_dialog_range_invalid, target.pageCount),
                )
            }
            return
        }

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                splitPdfTarget = null,
                busyTaskKind = BusyTaskKind.SPLITTING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            val pagePlan = pageIndices.map { PdfPageOperation(originalPageIndex = it) }
            var writtenPageCount = 0

            try {
                if (!isUriReadable(app, target.sourceUri)) {
                    throw PdfUnreadableException()
                }
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_PDF,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    writtenPageCount = try {
                        PdfToolsEngine.reorderPdfToStream(
                            context = app,
                            sourceUri = target.sourceUri,
                            pagePlan = pagePlan,
                            outputStream = output,
                            onPageProgress = { current, total ->
                                _uiState.update { state ->
                                    if (state.busyTaskKind == BusyTaskKind.SPLITTING_PDF) {
                                        applyProgressUpdate(state, current, total)
                                    } else {
                                        state
                                    }
                                }
                            },
                            isCancelled = { !isActive },
                        )
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = writtenPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_PDF,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        busyTaskKind = BusyTaskKind.NONE,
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
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun startSignPdfSession(
        uri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                PdfToolsEngine.ensureInitialized(app)
                val overrideName = displayNameOverride?.takeIf { it.isNotBlank() }
                val meta = PdfToolsEngine.inspectPdfMeta(
                    context = app,
                    uri = uri,
                    fallbackName = overrideName ?: resolvePdfDisplayName(uri),
                )
                if (meta.pageCount <= 0) {
                    throw PdfUnreadableException()
                }
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        signPdfSession = SignPdfSession(
                            sourceUri = uri,
                            displayName = overrideName ?: meta.displayName,
                            pageCount = meta.pageCount,
                            currentPageIndex = (meta.pageCount - 1).coerceAtLeast(0),
                        ),
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun setSignPdfPage(pageIndex: Int) {
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            val clamped = pageIndex.coerceIn(0, (session.pageCount - 1).coerceAtLeast(0))
            if (clamped == session.currentPageIndex) return@update current
            current.copy(signPdfSession = session.copy(currentPageIndex = clamped))
        }
    }

    fun updateSignaturePlacement(centerXFraction: Float, centerYFraction: Float) {
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            current.copy(
                signPdfSession = session.copy(
                    centerXFraction = centerXFraction.coerceIn(0.05f, 0.95f),
                    centerYFraction = centerYFraction.coerceIn(0.05f, 0.95f),
                ),
            )
        }
    }

    fun updateSignatureWidth(widthFraction: Float) {
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            current.copy(
                signPdfSession = session.copy(
                    widthFraction = widthFraction.coerceIn(0.14f, 0.48f),
                ),
            )
        }
    }

    fun toggleSignIncludeSignature(include: Boolean) {
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            if (session.includeSignature == include) return@update current
            current.copy(signPdfSession = session.copy(includeSignature = include))
        }
    }

    fun addSignTextStamp(stamp: UiTextStamp) {
        if (stamp.text.isBlank()) return
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            current.copy(
                signPdfSession = session.copy(textStamps = session.textStamps + stamp),
            )
        }
    }

    fun updateSignTextStamp(stamp: UiTextStamp) {
        if (stamp.text.isBlank()) return
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            val updated = session.textStamps.map { existing ->
                if (existing.id == stamp.id) stamp else existing
            }
            current.copy(signPdfSession = session.copy(textStamps = updated))
        }
    }

    fun moveSignTextStamp(stampId: String, normalizedX: Float, normalizedY: Float) {
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            val updated = session.textStamps.map { existing ->
                if (existing.id == stampId) {
                    existing.copy(
                        normalizedX = normalizedX.coerceIn(0f, 0.98f),
                        normalizedY = normalizedY.coerceIn(0f, 0.98f),
                    )
                } else {
                    existing
                }
            }
            current.copy(signPdfSession = session.copy(textStamps = updated))
        }
    }

    fun removeSignTextStamp(stampId: String) {
        _uiState.update { current ->
            val session = current.signPdfSession ?: return@update current
            current.copy(
                signPdfSession = session.copy(
                    textStamps = session.textStamps.filterNot { it.id == stampId },
                ),
            )
        }
    }

    fun closeSignPdfSession() {
        pdfToolJob?.cancel()
        pdfToolJob = null
        _uiState.update { current ->
            current.copy(
                signPdfSession = null,
                busyTaskKind = if (current.busyTaskKind == BusyTaskKind.LOADING_PDF) {
                    BusyTaskKind.NONE
                } else {
                    current.busyTaskKind
                },
                errorMessage = null,
            )
        }
    }

    fun saveSignedPdf(rawName: String) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val session = snapshot.signPdfSession ?: return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.SIGNING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            val signatureBitmap = if (session.includeSignature) {
                SignatureStorage.loadSignatureBitmap(app)
            } else {
                null
            }
            val signatures = if (signatureBitmap != null) {
                listOf(
                    PdfSignaturePlacement(
                        bitmap = signatureBitmap,
                        pageIndex = session.currentPageIndex,
                        centerXFraction = session.centerXFraction,
                        centerYFraction = session.centerYFraction,
                        widthFraction = session.widthFraction,
                    ),
                )
            } else {
                emptyList()
            }
            val textAnnotations = session.textStamps
                .filter { it.text.isNotBlank() }
                .map { stamp ->
                    PdfTextAnnotation(
                        pageIndex = stamp.pageIndex,
                        text = stamp.text,
                        normalizedX = stamp.normalizedX,
                        normalizedY = stamp.normalizedY,
                        fontSizePt = stamp.fontSizeSp,
                        isBlueInk = stamp.isBlueInk,
                    )
                }
            if (signatures.isEmpty() && textAnnotations.isEmpty()) {
                _uiState.update { current ->
                    current.copy(
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(current.language, R.string.fill_sign_empty_error),
                    )
                }
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
                return@launch
            }

            var signedPageCount = 0
            try {
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_PDF,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    signedPageCount = try {
                        PdfToolsEngine.applyFillAndSign(
                            context = app,
                            sourceUri = session.sourceUri,
                            outputStream = output,
                            signatures = signatures,
                            textAnnotations = textAnnotations,
                            language = lang,
                            isCancelled = { !isActive },
                        )
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (signedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = signedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_PDF,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        signPdfSession = null,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.status_pdf_signed,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (signatureBitmap != null && !signatureBitmap.isRecycled) {
                    signatureBitmap.recycle()
                }
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun startRedactPdfSession(
        uri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                PdfToolsEngine.ensureInitialized(app)
                val overrideName = displayNameOverride?.takeIf { it.isNotBlank() }
                val meta = PdfToolsEngine.inspectPdfMeta(
                    context = app,
                    uri = uri,
                    fallbackName = overrideName ?: resolvePdfDisplayName(uri),
                )
                if (meta.pageCount <= 0) {
                    throw PdfUnreadableException()
                }
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        redactPdfSession = RedactPdfSession(
                            sourceUri = uri,
                            displayName = overrideName ?: meta.displayName,
                            pageCount = meta.pageCount,
                        ),
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun closeRedactPdfSession() {
        pdfToolJob?.cancel()
        pdfToolJob = null
        _uiState.update { current ->
            current.copy(
                redactPdfSession = null,
                busyTaskKind = if (current.busyTaskKind == BusyTaskKind.LOADING_PDF) {
                    BusyTaskKind.NONE
                } else {
                    current.busyTaskKind
                },
                errorMessage = null,
            )
        }
    }

    fun saveRedactedPdf(
        rawName: String,
        redactions: List<PdfRedactionRect>,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val session = snapshot.redactPdfSession ?: return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.REDACTING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            var redactedPageCount = 0

            try {
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_PDF,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    redactedPageCount = try {
                        PdfToolsEngine.redactPdf(
                            context = app,
                            sourceUri = session.sourceUri,
                            outputStream = output,
                            redactions = redactions,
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
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (redactedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = redactedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_PDF,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        redactPdfSession = null,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.status_pdf_redacted,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun prepareSanitizePdf(
        uri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                PdfToolsEngine.ensureInitialized(app)
                val overrideName = displayNameOverride?.takeIf { it.isNotBlank() }
                val meta = PdfToolsEngine.inspectPdfMeta(
                    context = app,
                    uri = uri,
                    fallbackName = overrideName ?: resolvePdfDisplayName(uri),
                )
                if (meta.pageCount <= 0) {
                    throw PdfUnreadableException()
                }
                val metadataSummary = PdfToolsEngine.readPdfMetadataSummary(
                    context = app,
                    sourceUri = uri,
                    language = lang,
                )
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        sanitizePdfTarget = SanitizePdfTarget(
                            sourceUri = uri,
                            displayName = overrideName ?: meta.displayName,
                            pageCount = meta.pageCount,
                            metadata = metadataSummary,
                        ),
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun dismissSanitizePdfDialog() {
        _uiState.update { it.copy(sanitizePdfTarget = null) }
    }

    fun sanitizeExistingPdf(
        target: SanitizePdfTarget,
        rawName: String,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                sanitizePdfTarget = null,
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.SANITIZING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            var sanitizedPageCount = 0

            try {
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_PDF,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    sanitizedPageCount = try {
                        PdfToolsEngine.sanitizePdfMetadata(
                            context = app,
                            sourceUri = target.sourceUri,
                            outputStream = output,
                            language = lang,
                            isCancelled = { !isActive },
                        )
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (sanitizedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = sanitizedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_PDF,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.status_pdf_sanitized,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun preparePageNumbersPdf(
        uri: Uri,
        displayNameOverride: String? = null,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                PdfToolsEngine.ensureInitialized(app)
                val overrideName = displayNameOverride?.takeIf { it.isNotBlank() }
                val meta = PdfToolsEngine.inspectPdfMeta(
                    context = app,
                    uri = uri,
                    fallbackName = overrideName ?: resolvePdfDisplayName(uri),
                )
                if (meta.pageCount <= 0) {
                    throw PdfUnreadableException()
                }
                coroutineContext.ensureActive()
                _uiState.update { current ->
                    current.copy(
                        pageNumbersPdfTarget = PageNumbersPdfTarget(
                            sourceUri = uri,
                            displayName = overrideName ?: meta.displayName,
                            pageCount = meta.pageCount,
                        ),
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handlePdfLoadFailure(e)
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun dismissPageNumbersPdfDialog() {
        _uiState.update { it.copy(pageNumbersPdfTarget = null) }
    }

    fun addPageNumbersToExistingPdf(
        target: PageNumbersPdfTarget,
        rawName: String,
        position: PdfPageNumberPosition,
        format: PdfPageNumberFormat,
    ) {
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return
        val lang = snapshot.language

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                pageNumbersPdfTarget = null,
                isSavingPdf = true,
                busyTaskKind = BusyTaskKind.NUMBERING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        savePdfJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            var numberedPageCount = 0

            try {
                PdfToolsEngine.ensureInitialized(app)
                val (savedUri, actualFileName) = writeDocumentToSaveLocation(
                    app = app,
                    saveLocation = saveLocation,
                    locationLabel = locationLabel,
                    fileName = fileName,
                    mimeType = MIME_PDF,
                    language = lang,
                    checkActive = { coroutineContext.ensureActive() },
                ) { output ->
                    numberedPageCount = try {
                        PdfToolsEngine.addPageNumbersToPdf(
                            context = app,
                            sourceUri = target.sourceUri,
                            outputStream = output,
                            position = position,
                            format = format,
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
                    } catch (e: SecurityException) {
                        throw PasswordProtectedPdfException(e)
                    }
                    if (numberedPageCount <= 0) {
                        throw PdfUnreadableException()
                    }
                }

                val updatedRecents = AppPreferences.addRecentExport(
                    app,
                    RecentExport(
                        uri = savedUri.toString(),
                        fileName = actualFileName,
                        locationLabel = locationLabel,
                        pageCount = numberedPageCount.coerceAtLeast(1),
                        savedAtMillis = System.currentTimeMillis(),
                        mimeType = MIME_PDF,
                    ),
                )

                coroutineContext.ensureActive()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        recentExports = updatedRecents,
                        isSavingPdf = false,
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        statusMessage = localizedString(
                            activeLang,
                            R.string.status_pdf_numbered,
                            locationLabel,
                            actualFileName,
                        ),
                        statusMessageId = nextStatusMessageId(),
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                handleDocumentSaveFailure(
                    error = e,
                    securityErrorResId = R.string.error_pdf_password_protected,
                    saveFailedResId = R.string.msg_save_pdf_failed,
                    fallbackDetailResId = R.string.error_pdf_unreadable,
                )
            } finally {
                if (savePdfJob === currentJob) {
                    savePdfJob = null
                }
            }
        }
    }

    fun handleIncomingPdfUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                busyTaskKind = BusyTaskKind.LOADING_PDF,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                val stagedPairs = ArrayList<Pair<Uri, String>>(uris.size)
                for (uri in uris) {
                    coroutineContext.ensureActive()
                    val originalName = resolvePdfDisplayName(uri)
                    val stagedUri = PdfToolsEngine.stageIncomingUriToCache(app, uri, "pdf")
                    if (stagedUri != null) {
                        stagedPairs.add(stagedUri to originalName)
                    }
                }
                coroutineContext.ensureActive()
                when {
                    stagedPairs.isEmpty() -> {
                        _uiState.update { current ->
                            current.copy(
                                busyTaskKind = BusyTaskKind.NONE,
                                busyProgressCurrent = null,
                                busyProgressTotal = null,
                                errorMessage = localizedString(
                                    current.language,
                                    R.string.error_incoming_file_unreadable,
                                ),
                            )
                        }
                    }

                    stagedPairs.size == 1 -> {
                        val (stagedUri, displayName) = stagedPairs.first()
                        _uiState.update { current ->
                            current.copy(
                                incomingSharedPdf = IncomingSharedPdf(
                                    uri = stagedUri,
                                    displayName = displayName,
                                ),
                                incomingSharedImages = null,
                                busyTaskKind = BusyTaskKind.NONE,
                                busyProgressCurrent = null,
                                busyProgressTotal = null,
                                errorMessage = null,
                            )
                        }
                    }

                    else -> {
                        val stagedUris = stagedPairs.map { it.first }
                        val nameMap = stagedPairs.toMap()
                        _uiState.update { current ->
                            current.copy(
                                incomingSharedPdf = null,
                                incomingSharedImages = null,
                                busyTaskKind = BusyTaskKind.NONE,
                                busyProgressCurrent = null,
                                busyProgressTotal = null,
                                errorMessage = null,
                            )
                        }
                        if (pdfToolJob === currentJob) {
                            pdfToolJob = null
                        }
                        startMergeSession(stagedUris, nameMap)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { current ->
                    current.copy(
                        busyTaskKind = BusyTaskKind.NONE,
                        busyProgressCurrent = null,
                        busyProgressTotal = null,
                        errorMessage = localizedString(
                            current.language,
                            R.string.error_incoming_file_unreadable,
                        ),
                    )
                }
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun handleIncomingImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val snapshot = _uiState.value
        if (isAnyTaskBusy(snapshot)) return

        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update {
            it.copy(
                canUndoDelete = false,
                statusMessage = null,
                errorMessage = null,
            )
        }

        pdfToolJob = viewModelScope.launch(Dispatchers.IO) {
            val currentJob = coroutineContext[Job]
            val app = getApplication<Application>()
            try {
                val stagedUris = ArrayList<Uri>(uris.size)
                for (uri in uris) {
                    coroutineContext.ensureActive()
                    val stagedUri = PdfToolsEngine.stageIncomingUriToCache(app, uri, "jpg")
                    if (stagedUri != null) {
                        stagedUris.add(stagedUri)
                    }
                }
                coroutineContext.ensureActive()
                if (stagedUris.isEmpty()) {
                    _uiState.update { current ->
                        current.copy(
                            errorMessage = localizedString(
                                current.language,
                                R.string.error_incoming_file_unreadable,
                            ),
                        )
                    }
                } else {
                    _uiState.update { current ->
                        current.copy(
                            incomingSharedPdf = null,
                            incomingSharedImages = IncomingSharedImages(stagedUris),
                            errorMessage = null,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _uiState.update { current ->
                    current.copy(
                        errorMessage = localizedString(
                            current.language,
                            R.string.error_incoming_file_unreadable,
                        ),
                    )
                }
            } finally {
                if (pdfToolJob === currentJob) {
                    pdfToolJob = null
                }
            }
        }
    }

    fun dismissIncomingSharedPdf() {
        _uiState.update { it.copy(incomingSharedPdf = null) }
    }

    fun dismissIncomingSharedImages() {
        _uiState.update { it.copy(incomingSharedImages = null) }
    }

    fun importIncomingImagesAsScan(uris: List<Uri>) {
        dismissIncomingSharedImages()
        if (uris.isEmpty()) return
        onScanResult(
            pdfUri = null,
            pageUris = uris,
            append = false,
            idCardMode = false,
        )
    }

    fun extractTextFromIncomingImages(uris: List<Uri>) {
        dismissIncomingSharedImages()
        if (uris.isEmpty()) return
        runOcrFromScannedUris(uris)
    }

    fun cancelActiveTask() {
        val snapshot = _uiState.value
        val hasActiveTask = isAnyTaskBusy(snapshot) ||
            savePdfJob?.isActive == true ||
            ocrJob?.isActive == true ||
            exportImageJob?.isActive == true ||
            pdfToolJob?.isActive == true
        if (!hasActiveTask) return

        cancelJobsSilently()
        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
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
        lastDeletedReorderPageSnapshot = null
        lastOcrLabelSource = null
        nextPageId = 1L
        thumbnailCache.evictAll()
        updateStateAndPersist { current ->
            ScanUiState(
                language = current.language,
                themeMode = current.themeMode,
                saveLocation = current.saveLocation,
                homeFeatures = current.homeFeatures,
                recentExports = current.recentExports,
                statusMessageId = nextStatusId,
            )
        }
    }

    fun consumeStatusMessage() {
        lastDeletedSnapshot = null
        lastDeletedReorderPageSnapshot = null
        _uiState.update(::applyConsumeStatusMessage)
    }

    fun consumeErrorMessage() {
        _uiState.update(::applyConsumeErrorMessage)
    }

    override fun onCleared() {
        super.onCleared()
        thumbnailCache.evictAll()
    }

    private fun isAnyTaskBusy(state: ScanUiState): Boolean =
        state.isSavingPdf ||
            state.isRunningOcr ||
            state.isExportingImage ||
            state.busyTaskKind != BusyTaskKind.NONE

    private fun handlePdfLoadFailure(error: Throwable) {
        if (error is CancellationException) throw error
        _uiState.update { current ->
            val activeLang = current.language
            val message = when (error) {
                is SecurityException ->
                    localizedString(activeLang, R.string.error_pdf_password_protected)
                is PdfUnreadableException, is IOException ->
                    localizedString(activeLang, R.string.error_pdf_unreadable)
                else ->
                    error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, R.string.error_pdf_unreadable)
            }
            current.copy(
                busyTaskKind = BusyTaskKind.NONE,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                errorMessage = message,
            )
        }
    }

    private fun handleDocumentSaveFailure(
        error: Throwable,
        @StringRes securityErrorResId: Int,
        @StringRes saveFailedResId: Int,
        @StringRes fallbackDetailResId: Int,
    ) {
        if (error is CancellationException) throw error
        _uiState.update { current ->
            val activeLang = current.language
            val message = when (error) {
                is SaveLocationAccessException ->
                    localizedString(activeLang, R.string.msg_folder_inaccessible)
                is PasswordProtectedPdfException ->
                    localizedString(activeLang, R.string.error_pdf_password_protected)
                is PdfUnreadableException ->
                    localizedString(activeLang, R.string.error_pdf_unreadable)
                is SecurityException ->
                    localizedString(activeLang, securityErrorResId)
                else -> {
                    val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: localizedString(activeLang, fallbackDetailResId)
                    localizedString(activeLang, saveFailedResId, detail)
                }
            }
            current.copy(
                isSavingPdf = false,
                busyTaskKind = BusyTaskKind.NONE,
                busyProgressCurrent = null,
                busyProgressTotal = null,
                errorMessage = message,
            )
        }
    }

    private fun cancelJobsSilently() {
        savePdfJob?.cancel()
        savePdfJob = null
        exportImageJob?.cancel()
        exportImageJob = null
        ocrJob?.cancel()
        ocrJob = null
        pdfToolJob?.cancel()
        pdfToolJob = null
    }

    private fun nextStatusMessageId(): Long = ++nextStatusId

    private inline fun updateStateAndPersist(transform: (ScanUiState) -> ScanUiState) {
        val updated = _uiState.updateAndGet(transform)
        persistSessionState(updated)
    }

    private fun pruneMissingRecentExports() {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            PdfToolsEngine.cleanupStaleCache(app)
            val currentItems = _uiState.value.recentExports
            if (currentItems.isEmpty()) return@launch
            val missingUris = currentItems
                .filterNot { entry ->
                    val parsed = runCatching { Uri.parse(entry.uri) }.getOrNull() ?: return@filterNot false
                    isUriReadable(app, parsed)
                }
                .map { it.uri }
                .toSet()
            if (missingUris.isEmpty()) return@launch
            val updated = _uiState.updateAndGet { state ->
                state.copy(recentExports = state.recentExports.filterNot { it.uri in missingUris })
            }
            AppPreferences.saveRecentExports(app, updated.recentExports)
        }
    }

    private fun writePdfToSaveLocation(
        app: Application,
        saveLocation: PdfSaveLocation,
        locationLabel: String,
        fileName: String,
        language: AppLanguage,
        checkActive: () -> Unit,
        writeContent: (OutputStream) -> Unit,
    ): Pair<Uri, String> = writeDocumentToSaveLocation(
        app = app,
        saveLocation = saveLocation,
        locationLabel = locationLabel,
        fileName = fileName,
        mimeType = MIME_PDF,
        language = language,
        checkActive = checkActive,
        writeContent = writeContent,
    )

    private fun writeDocumentToSaveLocation(
        app: Application,
        saveLocation: PdfSaveLocation,
        locationLabel: String,
        fileName: String,
        mimeType: String,
        language: AppLanguage,
        checkActive: () -> Unit,
        writeContent: (OutputStream) -> Unit,
    ): Pair<Uri, String> {
        val resolver = app.contentResolver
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
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(
                            MediaStore.MediaColumns.RELATIVE_PATH,
                            "${Environment.DIRECTORY_DOCUMENTS}/LokaScan",
                        )
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val targetUri = resolver.insert(collection, pendingValues)
                        ?: throw IOException(
                            localizedString(language, R.string.msg_create_file_failed, locationLabel),
                        )
                    createdMediaStoreUri = targetUri

                    val output = resolver.openOutputStream(targetUri)
                        ?: throw IOException(
                            localizedString(language, R.string.msg_open_file_failed, locationLabel),
                        )
                    output.use { writeContent(it) }

                    checkActive()
                    val publishValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(targetUri, publishValues, null, null)
                    targetUri
                }

                is PdfSaveLocation.CustomFolder -> {
                    val (createdUri, output) = try {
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
                        val docUri = DocumentsContract.createDocument(
                            resolver,
                            parentDocUri,
                            mimeType,
                            fileName,
                        ) ?: throw SecurityException("Unable to create document in selected folder")
                        createdDocumentUri = docUri

                        val stream = resolver.openOutputStream(docUri)
                            ?: throw IOException(
                                localizedString(language, R.string.msg_open_file_failed, locationLabel),
                            )
                        docUri to stream
                    } catch (e: SecurityException) {
                        throw SaveLocationAccessException(e)
                    }

                    output.use { writeContent(it) }
                    checkActive()
                    createdUri
                }
            }

            val actualFileName = resolveDisplayName(resolver, savedUri, fileName)
            checkActive()
            return savedUri to actualFileName
        } catch (e: Throwable) {
            cleanupPartialOutput()
            throw e
        }
    }

    private fun writeImageToSaveLocation(
        app: Application,
        imageSaveLocation: ImageSaveLocation,
        locationLabel: String,
        fileName: String,
        language: AppLanguage,
        checkActive: () -> Unit,
        writeContent: (OutputStream) -> Unit,
    ): Pair<Uri, String> {
        val resolver = app.contentResolver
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
            val savedUri: Uri = when (imageSaveLocation) {
                ImageSaveLocation.DefaultPictures -> {
                    val picturesPath = "${Environment.DIRECTORY_PICTURES}/LokaScan"
                    val pendingValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, picturesPath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val targetUri = resolver.insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        pendingValues,
                    ) ?: throw IOException(
                        localizedString(language, R.string.msg_create_file_failed, locationLabel),
                    )
                    createdMediaStoreUri = targetUri

                    val output = resolver.openOutputStream(targetUri)
                        ?: throw IOException(
                            localizedString(language, R.string.msg_open_file_failed, locationLabel),
                        )
                    output.use { writeContent(it) }

                    checkActive()
                    val publishValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(targetUri, publishValues, null, null)
                    targetUri
                }

                is ImageSaveLocation.CustomFolder -> {
                    val (createdUri, output) = try {
                        val parsedTree = Uri.parse(imageSaveLocation.treeUri)
                        val treeDocId = try {
                            DocumentsContract.getTreeDocumentId(parsedTree)
                        } catch (e: IllegalArgumentException) {
                            throw SecurityException("Invalid tree URI", e)
                        }
                        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                            parsedTree,
                            treeDocId,
                        )
                        val docUri = DocumentsContract.createDocument(
                            resolver,
                            parentDocUri,
                            "image/jpeg",
                            fileName,
                        ) ?: throw SecurityException("Unable to create image in selected folder")
                        createdDocumentUri = docUri

                        val stream = resolver.openOutputStream(docUri)
                            ?: throw IOException(
                                localizedString(language, R.string.msg_open_file_failed, locationLabel),
                            )
                        docUri to stream
                    } catch (e: SecurityException) {
                        throw SaveLocationAccessException(e)
                    }

                    output.use { writeContent(it) }
                    checkActive()
                    createdUri
                }
            }

            val actualFileName = resolveDisplayName(resolver, savedUri, fileName)
            checkActive()
            return savedUri to actualFileName
        } catch (e: Throwable) {
            cleanupPartialOutput()
            throw e
        }
    }

    private fun restoreSessionState(application: Application): ScanUiState {
        val language = AppPreferences.getLanguage(application)
        val themeMode = AppPreferences.getThemeMode(application)
        val saveLocation = AppPreferences.getSaveLocation(application)
        val imageSaveLocation = AppPreferences.getImageSaveLocation(application)
        val homeFeatures = AppPreferences.getHomeFeatures(application)
        val hiddenFeaturesOrder = AppPreferences.getHiddenFeaturesOrder(application)
        val recentExports = AppPreferences.getRecentExports(application)

        val savedRecords = deserializePageRecords(
            savedStateHandle.get<List<String>>(KEY_PAGES),
        )
        val savedAdjustments = deserializePageAdjustments(
            savedStateHandle.get<List<String>>(KEY_PAGE_ADJUSTMENTS),
        )
        val restoredPages = savedRecords.mapNotNull { record ->
            val uri = runCatching { Uri.parse(record.uriString) }.getOrNull() ?: return@mapNotNull null
            if (!isUriReadable(application, uri)) return@mapNotNull null
            ScannedPage(
                id = record.id,
                uri = uri,
                rotationDegrees = record.rotationDegrees,
                filter = record.filter,
                adjustments = savedAdjustments[record.id] ?: PageAdjustments.DEFAULT,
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
        val restoredLayoutMode = if (hasSession) {
            val rawLayout = savedStateHandle.get<String>(KEY_PREFERRED_LAYOUT_MODE)
            PdfLayoutMode.entries.firstOrNull { it.name == rawLayout } ?: PdfLayoutMode.STANDARD
        } else {
            PdfLayoutMode.STANDARD
        }

        nextPageId = resolveRestoredNextPageId(
            savedNextPageId = savedStateHandle.get<Long>(KEY_NEXT_PAGE_ID),
            restoredPageIds = restoredPages.map { it.id },
        )

        return ScanUiState(
            language = language,
            themeMode = themeMode,
            saveLocation = saveLocation,
            imageSaveLocation = imageSaveLocation,
            homeFeatures = homeFeatures,
            hiddenFeaturesOrder = hiddenFeaturesOrder,
            recentExports = recentExports,
            preferredPdfLayoutMode = restoredLayoutMode,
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
        savedStateHandle[KEY_PAGE_ADJUSTMENTS] = serializePageAdjustments(
            state.pages.associate { it.id to it.adjustments },
        )
        savedStateHandle[KEY_SOURCE_PDF_URI] = state.sourcePdfUri?.toString()
        savedStateHandle[KEY_HAS_EDITS] = state.hasEdits
        savedStateHandle[KEY_SELECTED_PAGE_ID] = state.selectedPageId
        savedStateHandle[KEY_PREFERRED_LAYOUT_MODE] = state.preferredPdfLayoutMode.name
        savedStateHandle[KEY_NEXT_PAGE_ID] = nextPageId
    }

    private fun isUriReadable(context: Context, uri: Uri): Boolean {
        val descriptorReadable = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
        if (descriptorReadable) return true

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
        private const val KEY_PAGE_ADJUSTMENTS = "session_page_adjustments"
        private const val KEY_SOURCE_PDF_URI = "session_source_pdf_uri"
        private const val KEY_HAS_EDITS = "session_has_edits"
        private const val KEY_SELECTED_PAGE_ID = "session_selected_page_id"
        private const val KEY_PREFERRED_LAYOUT_MODE = "session_preferred_layout_mode"
        private const val KEY_NEXT_PAGE_ID = "session_next_page_id"
        private const val KEY_PENDING_SCAN_MODE = "pending_scan_mode"
    }
}

private val ILLEGAL_FILE_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
private val MULTI_UNDERSCORES = Regex("""_+""")
private val TRAILING_PDF_SUFFIX = Regex("""(?i)(\.pdf)+$""")
private const val MAX_FILE_BASE_LENGTH = 100

fun shouldCopySourcePdf(
    hasPages: Boolean,
    hasSourcePdf: Boolean,
    quality: PdfQuality,
    hasEdits: Boolean,
    layoutMode: PdfLayoutMode,
    watermarkText: String,
    paperSize: PdfPaperSize = PdfPaperSize.A4,
    searchablePdf: Boolean = false,
    hasPageNumbers: Boolean = false,
    hasManualAdjustments: Boolean = false,
): Boolean {
    if (!hasSourcePdf) return false
    if (layoutMode != PdfLayoutMode.STANDARD) return false
    if (watermarkText.isNotBlank()) return false
    if (paperSize != PdfPaperSize.A4) return false
    if (searchablePdf) return false
    if (hasPageNumbers) return false
    if (hasManualAdjustments) return false
    return !hasPages || (quality == PdfQuality.STANDARD && !hasEdits)
}

fun defaultWatermarkedPdfName(
    originalDisplayName: String,
    timestamp: String,
): String {
    val withoutExtension = originalDisplayName.trim().replace(TRAILING_PDF_SUFFIX, "")
    val cleaned = withoutExtension
        .replace(ILLEGAL_FILE_CHARS, "_")
        .replace(MULTI_UNDERSCORES, "_")
        .trim { it == '.' || it == '_' || it.isWhitespace() }
        .take(MAX_FILE_BASE_LENGTH - "_watermark".length)
        .trimEnd('.', '_', ' ')

    val safeBase = cleaned.ifBlank { "LokaScan_$timestamp" }
    return "${safeBase}_watermark"
}

fun pdfPageImageFileName(
    baseStem: String,
    pageNumber: Int,
    totalPages: Int,
): String {
    val cleanedStem = baseStem.trim()
        .replace(TRAILING_PDF_SUFFIX, "")
        .replace(ILLEGAL_FILE_CHARS, "_")
        .replace(MULTI_UNDERSCORES, "_")
        .trim { it == '.' || it == '_' || it.isWhitespace() }
        .take(MAX_FILE_BASE_LENGTH - 12)
        .trimEnd('.', '_', ' ')
        .ifBlank { "LokaScan" }
    val digits = maxOf(2, totalPages.coerceAtLeast(1).toString().length)
    val paddedPage = pageNumber.coerceAtLeast(1).toString().padStart(digits, '0')
    return "${cleanedStem}_p$paddedPage.jpg"
}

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

internal fun serializePageAdjustments(adjustmentsById: Map<Long, PageAdjustments>): ArrayList<String> =
    ArrayList(
        adjustmentsById.entries.mapNotNull { (id, raw) ->
            val adj = raw.normalized()
            if (adj.isDefault) {
                null
            } else {
                val crop = adj.cropRect
                "$id|${adj.brightness}|${adj.contrast}|${crop.left}|${crop.top}|${crop.right}|${crop.bottom}"
            }
        },
    )

internal fun deserializePageAdjustments(encoded: List<String>?): Map<Long, PageAdjustments> {
    if (encoded.isNullOrEmpty()) return emptyMap()
    val result = LinkedHashMap<Long, PageAdjustments>()
    for (entry in encoded) {
        val parts = entry.split('|')
        if (parts.size != 7) continue
        val id = parts[0].toLongOrNull() ?: continue
        val brightness = parts[1].toFloatOrNull() ?: continue
        val contrast = parts[2].toFloatOrNull() ?: continue
        val left = parts[3].toFloatOrNull() ?: continue
        val top = parts[4].toFloatOrNull() ?: continue
        val right = parts[5].toFloatOrNull() ?: continue
        val bottom = parts[6].toFloatOrNull() ?: continue
        val adj = PageAdjustments(
            brightness = brightness,
            contrast = contrast,
            cropRect = PageCropRect(left = left, top = top, right = right, bottom = bottom),
        ).normalized()
        if (!adj.isDefault) {
            result[id] = adj
        }
    }
    return result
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
    busyTaskKind = BusyTaskKind.NONE,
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
