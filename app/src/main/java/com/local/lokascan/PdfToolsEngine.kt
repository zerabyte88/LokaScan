package com.local.lokascan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class PdfCompressionLevel(
    val jpegQuality: Int,
    val maxImageDimensionPx: Int,
) {
    LIGHT(jpegQuality = 80, maxImageDimensionPx = 1800),
    MEDIUM(jpegQuality = 60, maxImageDimensionPx = 1400),
    EXTREME(jpegQuality = 40, maxImageDimensionPx = 1000),
}

@Immutable
data class PdfFileMeta(
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
)

@Immutable
data class PdfPageOperation(
    val originalPageIndex: Int,
    val extraRotationDegrees: Int = 0,
)

@Immutable
data class PdfCompressionResult(
    val pageCount: Int,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
)

private val PDF_TOOLS_ILLEGAL_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
private val PDF_TOOLS_MULTI_UNDERSCORES = Regex("""_+""")
private val PDF_TOOLS_TRAILING_PDF = Regex("""(?i)(\.pdf)+$""")
private const val PDF_TOOLS_MAX_BASE_LENGTH = 100

fun formatFileSizeBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        safeBytes < 1024L -> "$safeBytes B"
        safeBytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safeBytes / kb)
        safeBytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safeBytes / mb)
        else -> String.format(Locale.US, "%.2f GB", safeBytes / gb)
    }
}

fun applyPdfPageRotation(existingRotation: Int, deltaDegrees: Int): Int =
    PageImageProcessor.normalizeRotation(existingRotation + deltaDegrees)

fun defaultMergedPdfName(timestamp: String): String = "LokaScan_Merged_$timestamp"

fun defaultEditedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_edited")

fun defaultCompressedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_compressed")

fun buildInitialPdfPageOperations(pageCount: Int): List<PdfPageOperation> =
    (0 until pageCount.coerceAtLeast(0)).map { PdfPageOperation(it) }

private fun buildSuffixedPdfName(
    originalName: String,
    timestamp: String,
    suffix: String,
): String {
    val withoutExtension = originalName.trim().replace(PDF_TOOLS_TRAILING_PDF, "")
    val maxStemLength = (PDF_TOOLS_MAX_BASE_LENGTH - suffix.length).coerceAtLeast(1)
    val cleaned = withoutExtension
        .replace(PDF_TOOLS_ILLEGAL_CHARS, "_")
        .replace(PDF_TOOLS_MULTI_UNDERSCORES, "_")
        .trim { it == '.' || it == '_' || it.isWhitespace() }
        .take(maxStemLength)
        .trimEnd('.', '_', ' ')

    val safeBase = cleaned.ifBlank { "LokaScan_$timestamp" }
    return "$safeBase$suffix"
}

object PdfToolsEngine {
    @Volatile
    private var initialized: Boolean = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                PDFBoxResourceLoader.init(context.applicationContext)
                initialized = true
            }
        }
    }

    fun inspectPdfMeta(
        context: Context,
        uri: Uri,
        fallbackName: String,
    ): PdfFileMeta {
        ensureInitialized(context)
        val (displayName, queriedSize) = queryUriMeta(context, uri, fallbackName)
        val (doc, readBytes) = loadDocumentWithByteCount(context, uri)
        val pageCount = try {
            doc.numberOfPages
        } finally {
            runCatching { doc.close() }
        }
        val resolvedSize = if (queriedSize > 0L) queriedSize else readBytes
        return PdfFileMeta(
            displayName = displayName,
            sizeBytes = resolvedSize.coerceAtLeast(0L),
            pageCount = pageCount,
        )
    }

    fun renderPdfPageThumbnail(
        context: Context,
        pdfUri: Uri,
        pageIndex: Int,
        extraRotationDegrees: Int = 0,
        maxDimensionPx: Int = 480,
    ): Bitmap? {
        if (pageIndex < 0) return null
        return PageImageProcessor.withPdfRenderer(context, pdfUri) { renderer ->
            if (pageIndex >= renderer.pageCount) return@withPdfRenderer null
            val rendered = renderer.openPage(pageIndex).use { page ->
                PageImageProcessor.renderPdfPageToBitmap(
                    page = page,
                    maxDimensionPx = maxDimensionPx,
                    renderMode = PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                )
            }
            val normalizedRotation = PageImageProcessor.normalizeRotation(extraRotationDegrees)
            if (normalizedRotation == 0) {
                return@withPdfRenderer rendered
            }
            val matrix = Matrix().apply {
                postRotate(normalizedRotation.toFloat())
            }
            var rotated: Bitmap? = null
            try {
                rotated = Bitmap.createBitmap(
                    rendered,
                    0,
                    0,
                    rendered.width,
                    rendered.height,
                    matrix,
                    true,
                )
                rotated
            } finally {
                if (rotated !== rendered && !rendered.isRecycled) {
                    rendered.recycle()
                }
            }
        }
    }

    fun mergePdfsToStream(
        context: Context,
        sourceUris: List<Uri>,
        outputStream: OutputStream,
        onFileProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (sourceUris.isEmpty()) {
            throw IOException(localizedError(context, R.string.error_merge_no_files))
        }
        ensureInitialized(context)

        val sourceDocs = ArrayList<PDDocument>(sourceUris.size)
        val outDoc = PDDocument(MemoryUsageSetting.setupTempFileOnly())
        try {
            var totalPages = 0
            sourceUris.forEachIndexed { index, uri ->
                if (isCancelled()) {
                    throw CancellationException("PDF merge cancelled")
                }
                onFileProgress(index + 1, sourceUris.size)

                val srcDoc = loadDocumentWithByteCount(context, uri).first
                sourceDocs.add(srcDoc)

                val pageCount = srcDoc.numberOfPages
                for (pageIndex in 0 until pageCount) {
                    if (isCancelled()) {
                        throw CancellationException("PDF merge cancelled")
                    }
                    outDoc.importPage(srcDoc.getPage(pageIndex))
                    totalPages++
                }
            }

            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages))
            }
            if (isCancelled()) {
                throw CancellationException("PDF merge cancelled")
            }

            outDoc.save(outputStream)
            outputStream.flush()
            return totalPages
        } finally {
            runCatching { outDoc.close() }
            for (srcDoc in sourceDocs) {
                runCatching { srcDoc.close() }
            }
        }
    }

    fun reorderPdfToStream(
        context: Context,
        sourceUri: Uri,
        pagePlan: List<PdfPageOperation>,
        outputStream: OutputStream,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (pagePlan.isEmpty()) {
            throw IOException(localizedError(context, R.string.error_no_pages_for_pdf))
        }
        ensureInitialized(context)

        val srcDoc = loadDocumentWithByteCount(context, sourceUri).first
        val outDoc = PDDocument(MemoryUsageSetting.setupTempFileOnly())
        try {
            val srcPageCount = srcDoc.numberOfPages
            pagePlan.forEachIndexed { index, op ->
                if (isCancelled()) {
                    throw CancellationException("PDF reorder cancelled")
                }
                onPageProgress(index + 1, pagePlan.size)

                if (op.originalPageIndex !in 0 until srcPageCount) {
                    throw IOException(
                        localizedError(
                            context,
                            R.string.error_reorder_invalid_page,
                            op.originalPageIndex + 1,
                        ),
                    )
                }
                val srcPage = srcDoc.getPage(op.originalPageIndex)
                val imported = outDoc.importPage(srcPage)
                imported.rotation = applyPdfPageRotation(imported.rotation, op.extraRotationDegrees)
            }

            if (isCancelled()) {
                throw CancellationException("PDF reorder cancelled")
            }

            outDoc.save(outputStream)
            outputStream.flush()
            return pagePlan.size
        } finally {
            runCatching { outDoc.close() }
            runCatching { srcDoc.close() }
        }
    }

    fun compressPdfToStream(
        context: Context,
        sourceUri: Uri,
        level: PdfCompressionLevel,
        outputStream: OutputStream,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): PdfCompressionResult {
        ensureInitialized(context)
        val (_, queriedSize) = queryUriMeta(context, sourceUri, "document.pdf")
        val (doc, readBytes) = loadDocumentWithByteCount(context, sourceUri)
        val originalSizeBytes = if (queriedSize > 0L) queriedSize else readBytes
        try {
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages))
            }

            val visitedForms = Collections.newSetFromMap(IdentityHashMap<COSBase, Boolean>())
            val processedImages = IdentityHashMap<COSBase, PDImageXObject?>()

            for (pageIndex in 0 until totalPages) {
                if (isCancelled()) {
                    throw CancellationException("PDF compression cancelled")
                }
                onPageProgress(pageIndex + 1, totalPages)
                val page = doc.getPage(pageIndex)
                compressResources(
                    doc = doc,
                    resources = page.resources,
                    level = level,
                    visitedForms = visitedForms,
                    processedImages = processedImages,
                    isCancelled = isCancelled,
                )
            }

            if (isCancelled()) {
                throw CancellationException("PDF compression cancelled")
            }

            val countingOutput = CountingOutputStream(outputStream)
            doc.save(countingOutput)
            countingOutput.flush()

            return PdfCompressionResult(
                pageCount = totalPages,
                originalSizeBytes = originalSizeBytes.coerceAtLeast(0L),
                compressedSizeBytes = countingOutput.bytesWritten.coerceAtLeast(0L),
            )
        } finally {
            runCatching { doc.close() }
        }
    }

    suspend fun extractPdfPagesTextHybrid(
        context: Context,
        sourceUri: Uri,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): List<String> = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        ensureInitialized(context)

        val (doc, _) = loadDocumentWithByteCount(context, sourceUri)
        val totalPages: Int
        val results: MutableList<String>
        val blankPageIndices = ArrayList<Int>()
        try {
            totalPages = doc.numberOfPages
            if (totalPages <= 0) return@withContext emptyList()

            results = MutableList(totalPages) { "" }
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            for (pageIndex in 0 until totalPages) {
                coroutineContext.ensureActive()
                if (isCancelled()) {
                    throw CancellationException("PDF to Word cancelled")
                }
                onPageProgress(pageIndex + 1, totalPages)
                val pageNumber = pageIndex + 1
                stripper.startPage = pageNumber
                stripper.endPage = pageNumber
                val stripped = runCatching { stripper.getText(doc) }.getOrNull()?.trim().orEmpty()
                if (stripped.isNotEmpty()) {
                    results[pageIndex] = stripped
                } else {
                    blankPageIndices.add(pageIndex)
                }
            }
        } finally {
            runCatching { doc.close() }
        }

        if (blankPageIndices.isNotEmpty()) {
            PageImageProcessor.withPdfRenderer(context, sourceUri) { renderer ->
                for (pageIndex in blankPageIndices) {
                    coroutineContext.ensureActive()
                    if (isCancelled()) {
                        throw CancellationException("PDF to Word cancelled")
                    }
                    if (pageIndex !in 0 until renderer.pageCount) continue
                    onPageProgress(pageIndex + 1, totalPages)
                    val bitmap = renderer.openPage(pageIndex).use { page ->
                        PageImageProcessor.renderPdfPageToBitmap(
                            page = page,
                            maxDimensionPx = 2048,
                            renderMode = PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                        )
                    }
                    try {
                        coroutineContext.ensureActive()
                        if (isCancelled()) {
                            throw CancellationException("PDF to Word cancelled")
                        }
                        results[pageIndex] = OcrEngine.extractBitmap(bitmap).trim()
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }

        results
    }

    private fun compressResources(
        doc: PDDocument,
        resources: PDResources?,
        level: PdfCompressionLevel,
        visitedForms: MutableSet<COSBase>,
        processedImages: IdentityHashMap<COSBase, PDImageXObject?>,
        isCancelled: () -> Boolean,
    ) {
        if (resources == null) return
        val names = resources.xObjectNames?.toList().orEmpty()
        for (name in names) {
            if (isCancelled()) {
                throw CancellationException("PDF compression cancelled")
            }
            val xObject = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
            when (xObject) {
                is PDImageXObject -> {
                    val key: COSBase = xObject.cosObject
                    if (processedImages.containsKey(key)) {
                        processedImages[key]?.let { cached ->
                            resources.put(name, cached)
                        }
                        continue
                    }
                    val replacement = tryRecompressImageXObject(doc, xObject, level)
                    processedImages[key] = replacement
                    if (replacement != null) {
                        resources.put(name, replacement)
                    }
                }
                is PDFormXObject -> {
                    val formKey: COSBase = xObject.cosObject
                    if (visitedForms.add(formKey)) {
                        compressResources(
                            doc = doc,
                            resources = xObject.resources,
                            level = level,
                            visitedForms = visitedForms,
                            processedImages = processedImages,
                            isCancelled = isCancelled,
                        )
                    }
                }
            }
        }
    }

    private fun tryRecompressImageXObject(
        doc: PDDocument,
        imageXObject: PDImageXObject,
        level: PdfCompressionLevel,
    ): PDImageXObject? {
        if (imageXObject.isStencil) return null
        if (imageXObject.softMask != null) return null
        if (imageXObject.cosObject.getDictionaryObject(COSName.MASK) != null) return null

        val originalLength = imageXObject.cosObject.length
        val decoded = runCatching { imageXObject.image }.getOrNull() ?: return null
        var scaled: Bitmap? = null
        try {
            val srcWidth = decoded.width
            val srcHeight = decoded.height
            if (srcWidth <= 0 || srcHeight <= 0) return null

            val maxDim = level.maxImageDimensionPx.coerceAtLeast(1)
            val longest = max(srcWidth, srcHeight)
            val targetBitmap = if (longest > maxDim) {
                val scale = maxDim.toFloat() / longest.toFloat()
                val outW = (srcWidth * scale).roundToInt().coerceAtLeast(1)
                val outH = (srcHeight * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, outW, outH, true).also { scaled = it }
            } else {
                decoded
            }

            val quality = (level.jpegQuality / 100f).coerceIn(0.1f, 1.0f)
            val reencoded = runCatching {
                JPEGFactory.createFromImage(doc, targetBitmap, quality)
            }.getOrNull() ?: return null

            val newLength = reencoded.cosObject.length
            return if (originalLength <= 0L || newLength in 1L until originalLength) {
                reencoded
            } else {
                null
            }
        } finally {
            val scaledRef = scaled
            if (scaledRef != null && scaledRef !== decoded && !scaledRef.isRecycled) {
                scaledRef.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    private fun localizedError(
        context: Context,
        @StringRes resId: Int,
        vararg args: Any,
    ): String = AppPreferences.createLocalizedContext(
        context,
        AppPreferences.getLanguage(context),
    ).getString(resId, *args)

    private fun loadDocumentWithByteCount(
        context: Context,
        uri: Uri,
    ): Pair<PDDocument, Long> {
        val rawStream = openPdfInputStream(context, uri)
            ?: throw IOException(localizedError(context, R.string.error_pdf_unreadable))
        val countingStream = CountingInputStream(rawStream)
        return try {
            countingStream.use { input ->
                val doc = PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly())
                doc to input.bytesRead
            }
        } catch (e: InvalidPasswordException) {
            throw SecurityException(
                localizedError(context, R.string.error_pdf_password_protected),
                e,
            )
        }
    }

    private fun openPdfInputStream(context: Context, uri: Uri): InputStream? {
        val contentStream = runCatching {
            context.contentResolver.openInputStream(uri)
        }.getOrNull()
        if (contentStream != null) return contentStream

        if (uri.scheme == "file") {
            val file = uri.path?.let(::File)?.takeIf { it.isFile }
            if (file != null) {
                return runCatching { file.inputStream() }.getOrNull()
            }
        }
        return null
    }

    private fun queryUriMeta(
        context: Context,
        uri: Uri,
        fallbackName: String,
    ): Pair<String, Long> {
        var displayName: String? = null
        var sizeBytes = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        if (sizeBytes < 0L) {
            sizeBytes = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    afd.length
                } ?: -1L
            }.getOrDefault(-1L)
        }
        if (sizeBytes < 0L && uri.scheme == "file") {
            sizeBytes = uri.path?.let(::File)?.takeIf { it.isFile }?.length() ?: 0L
        }

        val resolvedName = displayName
            ?: fallbackName.trim().ifBlank { "document.pdf" }
        return resolvedName to sizeBytes.coerceAtLeast(0L)
    }

    private class CountingOutputStream(
        private val delegate: OutputStream,
    ) : OutputStream() {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            delegate.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            bytesWritten += len
        }

        override fun flush() {
            delegate.flush()
        }
    }

    private class CountingInputStream(
        private val delegate: InputStream,
    ) : InputStream() {
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val value = delegate.read()
            if (value >= 0) bytesRead++
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = delegate.read(b, off, len)
            if (count > 0) bytesRead += count
            return count
        }

        override fun close() {
            delegate.close()
        }
    }
}
