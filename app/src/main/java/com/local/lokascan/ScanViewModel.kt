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

data class ScanUiState(
    val pdfUri: Uri? = null,
    val pageUris: List<Uri> = emptyList(),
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

    fun onScanResult(pdfUri: Uri?, pageUris: List<Uri>) {
        ocrJob?.cancel()
        val message = when {
            pageUris.isNotEmpty() -> "${pageUris.size} halaman siap disimpan"
            pdfUri != null -> "Dokumen siap disimpan"
            else -> null
        }
        _uiState.value = ScanUiState(
            pdfUri = pdfUri,
            pageUris = pageUris,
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

    fun defaultPdfFileName(): String = "LokaScan_${currentTimestamp()}"

    fun savePdfToDownloads(rawName: String) {
        val snapshot = _uiState.value
        if (snapshot.isSavingPdf) return

        val sourcePdfUri = snapshot.pdfUri
        if (sourcePdfUri == null) {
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
            val resolver = getApplication<Application>().contentResolver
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

                resolver.openInputStream(sourcePdfUri)?.use { input ->
                    resolver.openOutputStream(targetUri)?.use { output ->
                        input.copyTo(output)
                        output.flush()
                    } ?: throw IOException("Gagal membuka file tujuan di Downloads")
                } ?: throw IOException("File PDF hasil scan tidak dapat dibaca")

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
        val pages = _uiState.value.pageUris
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
                val extracted = OcrEngine.extractAllPages(getApplication(), pages)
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

    fun runOcrSinglePage(pageIndex: Int) {
        val pages = _uiState.value.pageUris
        if (pageIndex !in pages.indices) return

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
                val extracted = OcrEngine.extractText(getApplication(), pages[pageIndex])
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
