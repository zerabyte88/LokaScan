package com.local.lokascan

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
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
    GRAYSCALE,
    DOCUMENT_CONTRAST,
}

data class ScannedPage(
    val id: Long,
    val uri: Uri,
    val rotationDegrees: Int = 0,
    val filter: PageFilter = PageFilter.ORIGINAL,
)

data class ScanUiState(
    val pages: List<ScannedPage> = emptyList(),
    val selectedPageId: Long? = null,
    val sourcePdfUri: Uri? = null,
    val hasEdits: Boolean = false,
    val savedDownloadUri: Uri? = null,
    val savedFileName: String? = null,
    val ocrText: String? = null,
    val ocrPageLabel: String? = null,
    val isSavingPdf: Boolean = false,
    val isRunningOcr: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class ScanViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var ocrJob: Job? = null
    private var nextPageId: Long = 1L

    fun onScanResult(pdfUri: Uri?, pageUris: List<Uri>, append: Boolean = false) {
        val newPages = pageUris.map { uri ->
            ScannedPage(id = nextPageId++, uri = uri)
        }

        if (append) {
            if (newPages.isEmpty()) return
            ocrJob?.cancel()
            _uiState.update { current ->
                current.copy(
                    pages = current.pages + newPages,
                    hasEdits = true,
                    savedDownloadUri = null,
                    savedFileName = null,
                    ocrText = null,
                    ocrPageLabel = null,
                    isRunningOcr = false,
                    statusMessage = "${newPages.size} halaman ditambahkan",
                    errorMessage = null,
                )
            }
            return
        }

        ocrJob?.cancel()
        val message = when {
            newPages.isNotEmpty() -> "${newPages.size} halaman siap disimpan"
            pdfUri != null -> "Dokumen siap disimpan"
            else -> null
        }
        _uiState.value = ScanUiState(
            pages = newPages,
            sourcePdfUri = pdfUri,
            hasEdits = false,
            statusMessage = message,
        )
    }

    fun onScanError(message: String) {
        _uiState.update {
            it.copy(
                errorMessage = message.trim().ifBlank { "Pemindaian gagal" },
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
            )
        }
    }

    fun movePage(pageId: Long, delta: Int) {
        if (delta == 0) return
        _uiState.update { current ->
            val index = current.pages.indexOfFirst { it.id == pageId }
            if (index < 0) return@update current
            val targetIndex = index + delta
            if (targetIndex !in current.pages.indices) return@update current

            val reordered = current.pages.toMutableList()
            val moved = reordered.removeAt(index)
            reordered.add(targetIndex, moved)
            current.copy(
                pages = reordered,
                hasEdits = true,
                savedDownloadUri = null,
                savedFileName = null,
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
                ScanUiState()
            } else {
                current.copy(
                    pages = remaining,
                    selectedPageId = if (current.selectedPageId == pageId) null else current.selectedPageId,
                    hasEdits = true,
                    savedDownloadUri = null,
                    savedFileName = null,
                )
            }
        }
        if (clearedAll) {
            ocrJob?.cancel()
        }
    }

    fun defaultPdfFileName(): String = "LokaScan_${currentTimestamp()}"

    fun savePdfToDownloads(rawName: String) {
        val snapshot = _uiState.value
        if (snapshot.isSavingPdf) return

        val canCopySourcePdf = !snapshot.hasEdits && snapshot.sourcePdfUri != null
        if (!canCopySourcePdf && snapshot.pages.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Belum ada dokumen PDF untuk disimpan")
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
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val pendingValues = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            var targetUri: Uri? = null
            try {
                targetUri = resolver.insert(collection, pendingValues)
                    ?: throw IOException("Gagal membuat entri file di Downloads")

                resolver.openOutputStream(targetUri)?.use { output ->
                    if (canCopySourcePdf) {
                        val sourceUri = snapshot.sourcePdfUri!!
                        resolver.openInputStream(sourceUri)?.use { input ->
                            input.copyTo(output)
                            output.flush()
                        } ?: throw IOException("File PDF hasil scan tidak dapat dibaca")
                    } else {
                        PageImageProcessor.writePdfToStream(app, snapshot.pages, output)
                    }
                } ?: throw IOException("Gagal membuka file tujuan di Downloads")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(targetUri, publishValues, null, null)

                _uiState.update {
                    it.copy(
                        savedDownloadUri = targetUri,
                        savedFileName = fileName,
                        isSavingPdf = false,
                        statusMessage = "Tersimpan di Downloads sebagai $fileName",
                        errorMessage = null,
                    )
                }
            } catch (e: Throwable) {
                targetUri?.let { uri ->
                    runCatching { resolver.delete(uri, null, null) }
                }
                if (e is CancellationException) throw e
                _uiState.update {
                    it.copy(
                        isSavingPdf = false,
                        errorMessage = "Gagal menyimpan PDF: ${e.localizedMessage ?: "terjadi kesalahan"}",
                    )
                }
            }
        }
    }

    fun runOcrAllPages() {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) {
            _uiState.update {
                it.copy(errorMessage = "Tidak ada halaman untuk dipindai teks")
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
                val label = if (pages.size == 1) "Halaman 1" else "Semua halaman (${pages.size})"
                if (extracted.isBlank()) {
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            statusMessage = "Tidak ada teks terbaca pada dokumen",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            ocrText = extracted,
                            ocrPageLabel = label,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningOcr = false,
                        errorMessage = "OCR gagal: ${e.localizedMessage ?: "terjadi kesalahan"}",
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
                if (extracted.isBlank()) {
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            statusMessage = "Tidak ada teks terbaca pada halaman $pageNumber",
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isRunningOcr = false,
                            ocrText = extracted,
                            ocrPageLabel = "Halaman $pageNumber",
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningOcr = false,
                        errorMessage = "OCR gagal: ${e.localizedMessage ?: "terjadi kesalahan"}",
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
        _uiState.value = ScanUiState()
    }

    fun consumeMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun currentTimestamp(): String =
        LocalDateTime.now().format(TIMESTAMP_FORMATTER)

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
