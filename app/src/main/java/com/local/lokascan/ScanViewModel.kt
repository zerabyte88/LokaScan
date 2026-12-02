package com.local.lokascan

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PageFilter {
    ORIGINAL,
    COLOR_ENHANCE,
    GRAYSCALE,
    DOCUMENT_CONTRAST,
    BLACK_AND_WHITE,
    WARM_PAPER,
}

data class ScannedPage(
    val id: Long,
    val uri: Uri,
    val rotationDegrees: Int = 0,
    val filter: PageFilter = PageFilter.ORIGINAL,
)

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
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        ScanUiState(
            language = AppPreferences.getLanguage(application),
            themeMode = AppPreferences.getThemeMode(application),
            saveLocation = AppPreferences.getSaveLocation(application),
        ),
    )
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var ocrJob: Job? = null
    private var nextPageId: Long = 1L

    fun setLanguage(language: AppLanguage) {
        AppPreferences.setLanguage(getApplication(), language)
        _uiState.update { it.copy(language = language) }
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
            _uiState.update { current ->
                val addedMsg = localized(
                    lang = current.language,
                    id = "${newPages.size} halaman ditambahkan",
                    en = if (newPages.size == 1) "1 page added" else "${newPages.size} pages added",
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
                    statusMessage = addedMsg,
                    errorMessage = null,
                )
            }
            return
        }

        ocrJob?.cancel()
        _uiState.update { current ->
            val message = when {
                newPages.isNotEmpty() -> localized(
                    lang = current.language,
                    id = "${newPages.size} halaman siap disimpan",
                    en = if (newPages.size == 1) "1 page ready to save" else "${newPages.size} pages ready to save",
                )
                pdfUri != null -> localized(current.language, "Dokumen siap disimpan", "Document ready to save")
                else -> null
            }
            ScanUiState(
                language = current.language,
                themeMode = current.themeMode,
                saveLocation = current.saveLocation,
                pages = newPages,
                sourcePdfUri = pdfUri,
                hasEdits = false,
                statusMessage = message,
            )
        }
    }

    fun onScanError(message: String) {
        val lang = _uiState.value.language
        val fallback = localized(lang, "Pemindaian gagal", "Scan failed")
        _uiState.update {
            it.copy(
                errorMessage = message.trim().ifBlank { fallback },
            )
        }
    }

    fun selectPage(pageId: Long?) {
        _uiState.update { current ->
            val validId = pageId?.takeIf { id -> current.pages.any { it.id == id } }
            current.copy(selectedPageId = validId)
        }
    }

    fun rotatePage(pageId: Long, deltaDegrees: Int = 90) {
        _uiState.update { current ->
            if (current.pages.none { it.id == pageId }) return@update current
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
            )
        }
    }

    fun setPageFilter(pageId: Long, filter: PageFilter) {
        _uiState.update { current ->
            val target = current.pages.firstOrNull { it.id == pageId } ?: return@update current
            if (target.filter == filter) return@update current
            val updatedPages = current.pages.map { page ->
                if (page.id == pageId) page.copy(filter = filter) else page
            }
            current.copy(
                pages = updatedPages,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
            )
        }
    }

    fun applyFilterToAllPages(filter: PageFilter) {
        _uiState.update { current ->
            if (current.pages.isEmpty()) return@update current
            val updatedPages = applyFilterToPages(current.pages, filter)
            val changed = updatedPages !== current.pages
            val message = localized(
                current.language,
                "Filter diterapkan ke semua halaman",
                "Filter applied to all pages",
            )
            if (changed) {
                current.copy(
                    pages = updatedPages,
                    hasEdits = true,
                    savedDownloadUri = null,
                    savedFileName = null,
                    savedLocationLabel = null,
                    statusMessage = message,
                    errorMessage = null,
                )
            } else {
                current.copy(
                    statusMessage = message,
                    errorMessage = null,
                )
            }
        }
    }

    fun movePage(pageId: Long, delta: Int) {
        if (delta == 0) return
        _uiState.update { current ->
            val index = current.pages.indexOfFirst { it.id == pageId }
            if (index < 0) return@update current
            val reordered = reorderList(current.pages, index, index + delta)
            if (reordered === current.pages) return@update current
            current.copy(
                pages = reordered,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
            )
        }
    }

    fun reorderPage(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        _uiState.update { current ->
            val reordered = reorderList(current.pages, fromIndex, toIndex)
            if (reordered === current.pages) return@update current
            current.copy(
                pages = reordered,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
                savedLocationLabel = null,
            )
        }
    }

    fun deletePage(pageId: Long) {
        var clearedAll = false
        _uiState.update { current ->
            if (current.pages.none { it.id == pageId }) return@update current
            val remaining = current.pages.filterNot { it.id == pageId }
            if (remaining.isEmpty()) {
                clearedAll = true
                ScanUiState(
                    language = current.language,
                    themeMode = current.themeMode,
                    saveLocation = current.saveLocation,
                )
            } else {
                current.copy(
                    pages = remaining,
                    selectedPageId = if (current.selectedPageId == pageId) null else current.selectedPageId,
                    hasEdits = true,
                    savedDownloadUri = null,
                    savedFileName = null,
                    savedLocationLabel = null,
                )
            }
        }
        if (clearedAll) {
            ocrJob?.cancel()
        }
    }

    fun defaultPdfFileName(): String = "LokaScan_${currentTimestamp()}"

    fun savePdf(rawName: String, quality: PdfQuality = PdfQuality.STANDARD) {
        val snapshot = _uiState.value
        if (snapshot.isSavingPdf) return
        val lang = snapshot.language

        val canCopySourcePdf = when {
            snapshot.pages.isEmpty() && snapshot.sourcePdfUri != null -> true
            quality == PdfQuality.STANDARD && !snapshot.hasEdits && snapshot.sourcePdfUri != null -> true
            else -> false
        }
        if (!canCopySourcePdf && snapshot.pages.isEmpty()) {
            _uiState.update {
                it.copy(
                    errorMessage = localized(
                        lang,
                        "Belum ada dokumen PDF untuk disimpan",
                        "No PDF document to save",
                    ),
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isSavingPdf = true,
                statusMessage = null,
                errorMessage = null,
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            val fileName = sanitizePdfFileName(rawName, currentTimestamp())
            val app = getApplication<Application>()
            val resolver = app.contentResolver
            val saveLocation = snapshot.saveLocation
            val locationLabel = saveLocation.displayLabel()

            fun writePdfContent(output: OutputStream) {
                if (canCopySourcePdf) {
                    val sourceUri = snapshot.sourcePdfUri!!
                    resolver.openInputStream(sourceUri)?.use { input ->
                        input.copyTo(output)
                        output.flush()
                    } ?: throw IOException(
                        localized(
                            lang,
                            "File PDF hasil scan tidak dapat dibaca",
                            "Scanned PDF file cannot be read",
                        ),
                    )
                } else {
                    PageImageProcessor.writePdfToStream(
                        context = app,
                        pages = snapshot.pages,
                        outputStream = output,
                        quality = quality,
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
                                localized(
                                    lang,
                                    "Gagal membuat entri file di $locationLabel",
                                    "Failed to create file in $locationLabel",
                                ),
                            )
                        createdMediaStoreUri = targetUri

                        resolver.openOutputStream(targetUri)?.use { output ->
                            writePdfContent(output)
                        } ?: throw IOException(
                            localized(
                                lang,
                                "Gagal membuka file tujuan di $locationLabel",
                                "Failed to open target file in $locationLabel",
                            ),
                        )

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
                            localized(
                                lang,
                                "Gagal membuka file tujuan di $locationLabel",
                                "Failed to open target file in $locationLabel",
                            ),
                        )
                        createdUri
                    }
                }

                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        savedDownloadUri = savedUri,
                        savedFileName = fileName,
                        savedLocationLabel = locationLabel,
                        isSavingPdf = false,
                        statusMessage = localized(
                            activeLang,
                            "Tersimpan di $locationLabel sebagai $fileName",
                            "Saved to $locationLabel as $fileName",
                        ),
                        errorMessage = null,
                    )
                }
            } catch (e: SecurityException) {
                cleanupPartialOutput()
                _uiState.update { current ->
                    val activeLang = current.language
                    current.copy(
                        isSavingPdf = false,
                        errorMessage = localized(
                            activeLang,
                            "Folder penyimpanan tidak dapat diakses. Pilih ulang folder di Pengaturan.",
                            "Save folder cannot be accessed. Please re-select the folder in Settings.",
                        ),
                    )
                }
            } catch (e: Throwable) {
                cleanupPartialOutput()
                if (e is CancellationException) throw e
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage
                        ?: localized(activeLang, "terjadi kesalahan", "an error occurred")
                    current.copy(
                        isSavingPdf = false,
                        errorMessage = localized(
                            activeLang,
                            "Gagal menyimpan PDF: $detail",
                            "Failed to save PDF: $detail",
                        ),
                    )
                }
            }
        }
    }

    fun runOcrAllPages() {
        val snapshot = _uiState.value
        val pages = snapshot.pages
        if (pages.isEmpty()) {
            _uiState.update {
                it.copy(
                    errorMessage = localized(
                        snapshot.language,
                        "Tidak ada halaman untuk dipindai teks",
                        "No pages available for text extraction",
                    ),
                )
            }
            return
        }

        ocrJob?.cancel()
        _uiState.update {
            it.copy(
                isRunningOcr = true,
                statusMessage = null,
                errorMessage = null,
            )
        }

        ocrJob = viewModelScope.launch {
            try {
                val extracted = OcrEngine.extractAllScannedPages(getApplication(), pages)
                _uiState.update { current ->
                    val activeLang = current.language
                    val label = if (pages.size == 1) {
                        localized(activeLang, "Halaman 1", "Page 1")
                    } else {
                        localized(
                            activeLang,
                            "Semua halaman (${pages.size})",
                            "All pages (${pages.size})",
                        )
                    }
                    if (extracted.isBlank()) {
                        current.copy(
                            isRunningOcr = false,
                            statusMessage = localized(
                                activeLang,
                                "Tidak ada teks terbaca pada dokumen",
                                "No text detected in document",
                            ),
                        )
                    } else {
                        current.copy(
                            isRunningOcr = false,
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
                    val detail = e.localizedMessage
                        ?: localized(activeLang, "terjadi kesalahan", "an error occurred")
                    current.copy(
                        isRunningOcr = false,
                        errorMessage = localized(
                            activeLang,
                            "OCR gagal: $detail",
                            "OCR failed: $detail",
                        ),
                    )
                }
            }
        }
    }

    fun runOcrSinglePage(pageId: Long) {
        val pages = _uiState.value.pages
        val pageIndex = pages.indexOfFirst { it.id == pageId }
        if (pageIndex < 0) return
        val targetPage = pages[pageIndex]

        ocrJob?.cancel()
        _uiState.update {
            it.copy(
                isRunningOcr = true,
                statusMessage = null,
                errorMessage = null,
            )
        }

        ocrJob = viewModelScope.launch {
            try {
                val extracted = OcrEngine.extractPage(getApplication(), targetPage)
                val pageNumber = pageIndex + 1
                _uiState.update { current ->
                    val activeLang = current.language
                    if (extracted.isBlank()) {
                        current.copy(
                            isRunningOcr = false,
                            statusMessage = localized(
                                activeLang,
                                "Tidak ada teks terbaca pada halaman $pageNumber",
                                "No text detected on page $pageNumber",
                            ),
                        )
                    } else {
                        current.copy(
                            isRunningOcr = false,
                            ocrText = extracted,
                            ocrPageLabel = localized(
                                activeLang,
                                "Halaman $pageNumber",
                                "Page $pageNumber",
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { current ->
                    val activeLang = current.language
                    val detail = e.localizedMessage
                        ?: localized(activeLang, "terjadi kesalahan", "an error occurred")
                    current.copy(
                        isRunningOcr = false,
                        errorMessage = localized(
                            activeLang,
                            "OCR gagal: $detail",
                            "OCR failed: $detail",
                        ),
                    )
                }
            }
        }
    }

    fun updateOcrText(text: String) {
        _uiState.update { it.copy(ocrText = text) }
    }

    fun dismissOcrSheet() {
        _uiState.update { it.copy(ocrText = null, ocrPageLabel = null) }
    }

    fun clearSession() {
        ocrJob?.cancel()
        _uiState.update {
            ScanUiState(
                language = it.language,
                themeMode = it.themeMode,
                saveLocation = it.saveLocation,
            )
        }
    }

    fun consumeMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun currentTimestamp(): String =
        LocalDateTime.now().format(TIMESTAMP_FORMATTER)

    private fun localized(lang: AppLanguage, id: String, en: String): String =
        if (lang == AppLanguage.EN) en else id

    companion object {
        private val TIMESTAMP_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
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

fun formatOcrPages(pageTexts: List<String>): String {
    if (pageTexts.isEmpty()) return ""
    if (pageTexts.size == 1) return pageTexts.first().trim()

    return pageTexts.mapIndexedNotNull { index, raw ->
        val text = raw.trim()
        if (text.isEmpty()) null else "--- Halaman ${index + 1} ---\n$text"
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
