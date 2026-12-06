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
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix as PdfMatrix
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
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

fun defaultProtectedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_protected")

fun defaultSignedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_signed")

fun defaultUnlockedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_unlocked")

fun defaultSplitPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_split")

/**
 * Parses 1-based page ranges such as "1-3, 5, 8-10" into deduplicated 0-based page indices.
 * Returns null if syntax is invalid, empty, reversed, or out of [1..totalPages].
 */
fun parsePageRanges(raw: String, totalPages: Int): List<Int>? {
    if (totalPages <= 0) return null
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val tokens = trimmed.split(",")
    val result = LinkedHashSet<Int>()
    for (token in tokens) {
        val part = token.trim()
        if (part.isEmpty()) return null
        val dashIdx = part.indexOf('-')
        if (dashIdx < 0) {
            val pageNum = part.toIntOrNull() ?: return null
            if (pageNum !in 1..totalPages) return null
            result.add(pageNum - 1)
        } else {
            if (part.indexOf('-', dashIdx + 1) >= 0) return null
            val start = part.substring(0, dashIdx).trim().toIntOrNull() ?: return null
            val end = part.substring(dashIdx + 1).trim().toIntOrNull() ?: return null
            if (start < 1 || end > totalPages || start > end) return null
            for (p in start..end) {
                result.add(p - 1)
            }
        }
    }
    return result.takeIf { it.isNotEmpty() }?.toList()
}

fun calculateSignaturePdfRect(
    pageWidthPt: Float,
    pageHeightPt: Float,
    sigAspectRatio: Float,
    centerXFraction: Float,
    centerYFraction: Float,
    widthFraction: Float,
): FloatArray {
    if (
        !pageWidthPt.isFinite() ||
        !pageHeightPt.isFinite() ||
        pageWidthPt <= 0f ||
        pageHeightPt <= 0f
    ) {
        return floatArrayOf(0f, 0f, 0f, 0f)
    }

    val safeAspect = if (sigAspectRatio.isFinite() && sigAspectRatio > 0f) sigAspectRatio else 2.5f
    val clampedWidthFraction = (if (widthFraction.isFinite()) widthFraction else 0.28f)
        .coerceIn(0.05f, 1.0f)
    var widthPt = pageWidthPt * clampedWidthFraction
    var heightPt = widthPt / safeAspect
    if (heightPt > pageHeightPt) {
        heightPt = pageHeightPt
        widthPt = (heightPt * safeAspect).coerceAtMost(pageWidthPt)
    }

    val safeCenterX = (if (centerXFraction.isFinite()) centerXFraction else 0.5f).coerceIn(0f, 1f)
    val safeCenterYTop = (if (centerYFraction.isFinite()) centerYFraction else 0.5f).coerceIn(0f, 1f)
    val centerXPt = safeCenterX * pageWidthPt
    val centerYPt = (1f - safeCenterYTop) * pageHeightPt

    val maxX = (pageWidthPt - widthPt).coerceAtLeast(0f)
    val maxY = (pageHeightPt - heightPt).coerceAtLeast(0f)
    val xPt = (centerXPt - widthPt / 2f).coerceIn(0f, maxX)
    val yPt = (centerYPt - heightPt / 2f).coerceIn(0f, maxY)
    return floatArrayOf(xPt, yPt, widthPt, heightPt)
}

fun buildInitialPdfPageOperations(pageCount: Int): List<PdfPageOperation> =
    (0 until pageCount.coerceAtLeast(0)).map { PdfPageOperation(it) }

fun isStaleCacheFile(
    lastModifiedMillis: Long,
    nowMillis: Long,
    maxAgeMillis: Long,
): Boolean = lastModifiedMillis > 0L && maxAgeMillis >= 0L && (nowMillis - lastModifiedMillis) > maxAgeMillis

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
    private const val SHARED_IMPORTS_DIR_NAME = "shared_imports"
    private const val MAX_STAGED_IMPORTS = 20
    private const val DEFAULT_STAGED_MAX_AGE_MILLIS = 24L * 60L * 60L * 1000L
    private const val TEMP_PDF_MAX_AGE_MILLIS = 60L * 60L * 1000L
    private val stagedImportCounter = AtomicInteger(0)

    fun cleanupStaleCache(
        context: Context,
        maxAgeMillis: Long = DEFAULT_STAGED_MAX_AGE_MILLIS,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val importDir = File(context.cacheDir, SHARED_IMPORTS_DIR_NAME)
        if (importDir.isDirectory) {
            importDir.listFiles()?.forEach { file ->
                if (file.isFile && isStaleCacheFile(file.lastModified(), nowMillis, maxAgeMillis)) {
                    runCatching { file.delete() }
                }
            }
        }
        context.cacheDir.listFiles()?.forEach { file ->
            if (file.isFile &&
                (file.name.startsWith("lokascan_pdf_render_") || file.name.startsWith("lokascan_merge_src_")) &&
                file.name.endsWith(".pdf", ignoreCase = true) &&
                isStaleCacheFile(file.lastModified(), nowMillis, TEMP_PDF_MAX_AGE_MILLIS)
            ) {
                runCatching { file.delete() }
            }
        }
    }

    fun computeAppCacheSizeBytes(
        context: Context,
        protectedPaths: Set<String> = emptySet(),
    ): Long {
        val dirs = listOfNotNull(context.cacheDir, context.externalCacheDir)
            .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        var total = 0L
        for (dir in dirs) {
            total += computeDirectorySizeBytes(dir, protectedPaths)
        }
        return total
    }

    fun clearAppCache(
        context: Context,
        protectedPaths: Set<String> = emptySet(),
    ): Long {
        val dirs = listOfNotNull(context.cacheDir, context.externalCacheDir)
            .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        var freedBytes = 0L
        for (dir in dirs) {
            freedBytes += clearDirectoryContents(dir, protectedPaths, deleteRoot = false)
        }
        return freedBytes
    }

    internal fun computeDirectorySizeBytes(
        root: File,
        protectedPaths: Set<String>,
    ): Long {
        if (!root.exists()) return 0L
        if (root.isFile) {
            val path = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
            return if (path in protectedPaths) 0L else root.length().coerceAtLeast(0L)
        }
        val children = root.listFiles() ?: return 0L
        var total = 0L
        for (child in children) {
            total += computeDirectorySizeBytes(child, protectedPaths)
        }
        return total
    }

    internal fun clearDirectoryContents(
        dir: File,
        protectedPaths: Set<String>,
        deleteRoot: Boolean,
    ): Long {
        if (!dir.exists() || !dir.isDirectory) return 0L
        val children = dir.listFiles() ?: return 0L
        var freedBytes = 0L
        for (child in children) {
            if (child.isDirectory) {
                freedBytes += clearDirectoryContents(child, protectedPaths, deleteRoot = true)
            } else if (child.isFile) {
                val path = runCatching { child.canonicalPath }.getOrDefault(child.absolutePath)
                if (path !in protectedPaths) {
                    val size = child.length().coerceAtLeast(0L)
                    if (runCatching { child.delete() }.getOrDefault(false)) {
                        freedBytes += size
                    }
                }
            }
        }
        if (deleteRoot && dir.listFiles()?.isEmpty() == true) {
            runCatching { dir.delete() }
        }
        return freedBytes
    }

    @Volatile
    private var initialized: Boolean = false

    fun stageIncomingUriToCache(
        context: Context,
        uri: Uri,
        extensionHint: String,
    ): Uri? {
        val cleanExtension = extensionHint
            .trim()
            .trimStart('.')
            .filter { it.isLetterOrDigit() }
            .lowercase(Locale.US)
            .ifEmpty { "bin" }
        val importDir = File(context.cacheDir, SHARED_IMPORTS_DIR_NAME)
        if (!importDir.exists() && !importDir.mkdirs()) return null

        val seq = stagedImportCounter.incrementAndGet()
        val targetFile = File(importDir, "import_${System.currentTimeMillis()}_$seq.$cleanExtension")
        return try {
            val input = openPdfInputStream(context, uri) ?: return null
            val bytesCopied = input.use { src ->
                targetFile.outputStream().use { dst ->
                    val copied = src.copyTo(dst)
                    dst.flush()
                    copied
                }
            }
            if (bytesCopied <= 0L) {
                runCatching { targetFile.delete() }
                return null
            }
            pruneStagedImports(importDir)
            Uri.fromFile(targetFile)
        } catch (_: Throwable) {
            runCatching { targetFile.delete() }
            null
        }
    }

    private fun pruneStagedImports(importDir: File) {
        val files = importDir.listFiles()?.filter { it.isFile }.orEmpty()
        if (files.size <= MAX_STAGED_IMPORTS) return
        files
            .sortedByDescending { it.lastModified() }
            .drop(MAX_STAGED_IMPORTS)
            .forEach { oldFile -> runCatching { oldFile.delete() } }
    }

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

        val tempFiles = ArrayList<File>()
        val merger = PDFMergerUtility()
        try {
            var totalPages = 0
            sourceUris.forEachIndexed { index, uri ->
                if (isCancelled()) {
                    throw CancellationException("PDF merge cancelled")
                }
                onFileProgress(index + 1, sourceUris.size)

                val sourceFile = resolveSeekableSourceFile(context, uri, tempFiles)
                val pageCount = try {
                    PDDocument.load(sourceFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                        doc.numberOfPages
                    }
                } catch (e: InvalidPasswordException) {
                    throw SecurityException("Password-protected PDF", e)
                }
                if (isCancelled()) {
                    throw CancellationException("PDF merge cancelled")
                }
                totalPages += pageCount
                merger.addSource(sourceFile)
            }

            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages))
            }
            if (isCancelled()) {
                throw CancellationException("PDF merge cancelled")
            }

            val nonClosingOut = object : OutputStream() {
                override fun write(b: Int) = outputStream.write(b)
                override fun write(b: ByteArray, off: Int, len: Int) = outputStream.write(b, off, len)
                override fun flush() = outputStream.flush()
                override fun close() = outputStream.flush()
            }
            merger.destinationStream = nonClosingOut
            try {
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            } catch (e: InvalidPasswordException) {
                throw SecurityException("Password-protected PDF", e)
            }
            outputStream.flush()
            return totalPages
        } finally {
            for (tempFile in tempFiles) {
                runCatching { tempFile.delete() }
            }
        }
    }

    private fun resolveSeekableSourceFile(
        context: Context,
        uri: Uri,
        tempFiles: MutableList<File>,
    ): File {
        if (uri.scheme == "file") {
            val directFile = uri.path?.let(::File)?.takeIf { it.isFile }
            if (directFile != null) return directFile
        }
        val tempFile = File.createTempFile("lokascan_merge_src_", ".pdf", context.cacheDir)
        tempFiles.add(tempFile)
        val input = openPdfInputStream(context, uri)
            ?: throw IOException(localizedError(context, R.string.error_pdf_unreadable))
        input.use { src ->
            tempFile.outputStream().use { dst ->
                src.copyTo(dst)
                dst.flush()
            }
        }
        return tempFile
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

    fun protectPdfToStream(
        context: Context,
        sourceUri: Uri,
        password: String,
        outputStream: OutputStream,
        language: AppLanguage = AppLanguage.ID,
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (isCancelled()) {
            throw CancellationException("PDF protection cancelled")
        }
        if (password.isEmpty()) {
            throw IOException(localizedError(context, R.string.protect_dialog_password_empty, language = language))
        }
        ensureInitialized(context)

        val doc = loadDocumentWithByteCount(context, sourceUri, language).first
        try {
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages, language = language))
            }
            if (isCancelled()) {
                throw CancellationException("PDF protection cancelled")
            }

            val accessPermission = AccessPermission()
            val policy = StandardProtectionPolicy(password, password, accessPermission).apply {
                encryptionKeyLength = 128
                isPreferAES = true
            }
            doc.protect(policy)

            if (isCancelled()) {
                throw CancellationException("PDF protection cancelled")
            }

            doc.save(outputStream)
            outputStream.flush()
            return totalPages
        } finally {
            runCatching { doc.close() }
        }
    }

    fun unlockPdfToStream(
        context: Context,
        sourceUri: Uri,
        password: String,
        outputStream: OutputStream,
        language: AppLanguage = AppLanguage.ID,
        isCancelled: () -> Boolean = { false },
    ): Int {
        ensureInitialized(context)
        if (isCancelled()) {
            throw CancellationException("PDF unlock cancelled")
        }
        val input = openPdfInputStream(context, sourceUri)
            ?: throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))
        val doc = try {
            input.use { stream ->
                PDDocument.load(stream, password, MemoryUsageSetting.setupTempFileOnly())
            }
        } catch (e: InvalidPasswordException) {
            throw SecurityException("Incorrect PDF password", e)
        }
        try {
            if (isCancelled()) {
                throw CancellationException("PDF unlock cancelled")
            }
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages, language = language))
            }
            doc.isAllSecurityToBeRemoved = true
            doc.save(outputStream)
            outputStream.flush()
            return totalPages
        } finally {
            runCatching { doc.close() }
        }
    }

    fun signPdfToStream(
        context: Context,
        sourceUri: Uri,
        signatureBitmap: Bitmap,
        pageIndex: Int,
        centerXFraction: Float,
        centerYFraction: Float,
        widthFraction: Float,
        outputStream: OutputStream,
        language: AppLanguage = AppLanguage.ID,
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (isCancelled()) {
            throw CancellationException("PDF signing cancelled")
        }
        if (signatureBitmap.isRecycled || signatureBitmap.width <= 0 || signatureBitmap.height <= 0) {
            throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))
        }
        ensureInitialized(context)

        val doc = loadDocumentWithByteCount(context, sourceUri, language).first
        try {
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages, language = language))
            }
            if (pageIndex !in 0 until totalPages) {
                throw IOException(
                    localizedError(
                        context,
                        R.string.error_reorder_invalid_page,
                        pageIndex + 1,
                        language = language,
                    ),
                )
            }
            if (isCancelled()) {
                throw CancellationException("PDF signing cancelled")
            }

            val page = doc.getPage(pageIndex)
            val cropBox = page.cropBox?.takeIf { it.width > 0f && it.height > 0f }
                ?: page.mediaBox?.takeIf { it.width > 0f && it.height > 0f }
                ?: throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))

            val llx = cropBox.lowerLeftX
            val lly = cropBox.lowerLeftY
            val cbW = cropBox.width
            val cbH = cropBox.height
            val rotation = PageImageProcessor.normalizeRotation(page.rotation)
            val visualWidthPt = if (rotation == 90 || rotation == 270) cbH else cbW
            val visualHeightPt = if (rotation == 90 || rotation == 270) cbW else cbH

            val sigAspectRatio = signatureBitmap.width.toFloat() / signatureBitmap.height.toFloat()
            val rect = calculateSignaturePdfRect(
                pageWidthPt = visualWidthPt,
                pageHeightPt = visualHeightPt,
                sigAspectRatio = sigAspectRatio,
                centerXFraction = centerXFraction,
                centerYFraction = centerYFraction,
                widthFraction = widthFraction,
            )

            val visualToPageMatrix = when (rotation) {
                90 -> PdfMatrix(0f, 1f, -1f, 0f, llx + cbW, lly)
                180 -> PdfMatrix(-1f, 0f, 0f, -1f, llx + cbW, lly + cbH)
                270 -> PdfMatrix(0f, -1f, 1f, 0f, llx, lly + cbH)
                else -> PdfMatrix(1f, 0f, 0f, 1f, llx, lly)
            }

            val pdImage = LosslessFactory.createFromImage(doc, signatureBitmap)
            PDPageContentStream(
                doc,
                page,
                PDPageContentStream.AppendMode.APPEND,
                true,
                true,
            ).use { contentStream ->
                contentStream.saveGraphicsState()
                contentStream.transform(visualToPageMatrix)
                contentStream.drawImage(pdImage, rect[0], rect[1], rect[2], rect[3])
                contentStream.restoreGraphicsState()
            }

            if (isCancelled()) {
                throw CancellationException("PDF signing cancelled")
            }

            doc.save(outputStream)
            outputStream.flush()
            return totalPages
        } finally {
            runCatching { doc.close() }
        }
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
        language: AppLanguage = AppPreferences.getLanguage(context),
    ): String = AppPreferences.createLocalizedContext(
        context,
        language,
    ).getString(resId, *args)

    private fun loadDocumentWithByteCount(
        context: Context,
        uri: Uri,
        language: AppLanguage = AppPreferences.getLanguage(context),
    ): Pair<PDDocument, Long> {
        val rawStream = openPdfInputStream(context, uri)
            ?: throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))
        val countingStream = CountingInputStream(rawStream)
        return try {
            countingStream.use { input ->
                val doc = PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly())
                doc to input.bytesRead
            }
        } catch (e: InvalidPasswordException) {
            throw SecurityException(
                localizedError(context, R.string.error_pdf_password_protected, language = language),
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
