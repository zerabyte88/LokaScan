package com.local.lokascan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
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
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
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

enum class PdfPageNumberPosition {
    BOTTOM_CENTER,
    BOTTOM_RIGHT,
    BOTTOM_LEFT,
}

enum class PdfPageNumberFormat {
    NUMBER_ONLY,
    PAGE_OF_TOTAL,
}

@Immutable
data class PdfRedactionRect(
    val pageIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

@Immutable
data class PdfSignaturePlacement(
    val bitmap: Bitmap,
    val pageIndex: Int,
    val centerXFraction: Float,
    val centerYFraction: Float,
    val widthFraction: Float,
)

/**
 * Text or checkmark annotation placed in visual page space.
 * [normalizedX] and [normalizedY] are normalized 0f..1f top-left anchor coordinates with top-left
 * page origin, matching [com.local.lokascan.ui.UiTextStamp] in FillSignTextOverlay.
 */
@Immutable
data class PdfTextAnnotation(
    val pageIndex: Int,
    val text: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val fontSizePt: Float = 14f,
    val isBlueInk: Boolean = false,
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

fun defaultSanitizedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_sanitized")

fun defaultNumberedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_numbered")

fun defaultRedactedPdfName(originalName: String, timestamp: String): String =
    buildSuffixedPdfName(originalName, timestamp, "_redacted")

fun formatPdfPageNumberLabel(
    pageNumber: Int,
    totalPages: Int,
    format: PdfPageNumberFormat,
): String {
    val safePage = pageNumber.coerceAtLeast(1)
    val safeTotal = totalPages.coerceAtLeast(safePage)
    return when (format) {
        PdfPageNumberFormat.NUMBER_ONLY -> safePage.toString()
        PdfPageNumberFormat.PAGE_OF_TOTAL -> "$safePage / $safeTotal"
    }
}

fun calculatePdfPageNumberPosition(
    pageWidthPt: Float,
    pageHeightPt: Float,
    textWidthPt: Float,
    position: PdfPageNumberPosition,
    fontSizePt: Float = 10f,
): Pair<Float, Float> {
    if (!pageWidthPt.isFinite() || !pageHeightPt.isFinite() || pageWidthPt <= 0f || pageHeightPt <= 0f) {
        return 0f to 0f
    }
    val safeTextWidth = (if (textWidthPt.isFinite()) textWidthPt else 0f).coerceIn(0f, pageWidthPt)
    val safeFontSize = (if (fontSizePt.isFinite()) fontSizePt else 10f).coerceIn(6f, 48f)
    val marginX = (pageWidthPt * 0.055f).coerceIn(18f, 42f).coerceAtMost(pageWidthPt * 0.25f)
    val rawX = when (position) {
        PdfPageNumberPosition.BOTTOM_LEFT -> marginX
        PdfPageNumberPosition.BOTTOM_CENTER -> (pageWidthPt - safeTextWidth) / 2f
        PdfPageNumberPosition.BOTTOM_RIGHT -> pageWidthPt - marginX - safeTextWidth
    }
    val maxX = (pageWidthPt - safeTextWidth).coerceAtLeast(0f)
    val x = rawX.coerceIn(0f, maxX)
    val rawY = (pageHeightPt * 0.032f).coerceIn(14f, 34f)
    val minY = (safeFontSize * 0.4f).coerceAtMost(pageHeightPt)
    val maxY = (pageHeightPt - safeFontSize).coerceAtLeast(minY)
    val y = rawY.coerceIn(minY, maxY)
    return x to y
}

fun normalizeRedactionRect(rect: PdfRedactionRect): PdfRedactionRect? {
    if (rect.pageIndex < 0) return null
    if (!rect.left.isFinite() || !rect.top.isFinite() || !rect.right.isFinite() || !rect.bottom.isFinite()) {
        return null
    }
    val left = minOf(rect.left, rect.right).coerceIn(0f, 1f)
    val right = maxOf(rect.left, rect.right).coerceIn(0f, 1f)
    val top = minOf(rect.top, rect.bottom).coerceIn(0f, 1f)
    val bottom = maxOf(rect.top, rect.bottom).coerceIn(0f, 1f)
    if (right - left <= 0.001f || bottom - top <= 0.001f) return null
    return PdfRedactionRect(
        pageIndex = rect.pageIndex,
        left = left,
        top = top,
        right = right,
        bottom = bottom,
    )
}

fun calculateRedactionPixelRect(
    rect: PdfRedactionRect,
    bitmapWidth: Int,
    bitmapHeight: Int,
): IntArray? {
    if (bitmapWidth <= 0 || bitmapHeight <= 0) return null
    val normalized = normalizeRedactionRect(rect) ?: return null
    val left = (normalized.left * bitmapWidth).toInt().coerceIn(0, bitmapWidth - 1)
    val top = (normalized.top * bitmapHeight).toInt().coerceIn(0, bitmapHeight - 1)
    val right = ceil((normalized.right * bitmapWidth).toDouble()).toInt().coerceIn(left + 1, bitmapWidth)
    val bottom = ceil((normalized.bottom * bitmapHeight).toDouble()).toInt().coerceIn(top + 1, bitmapHeight)
    return intArrayOf(left, top, right, bottom)
}

fun isCheckmarkOnlyText(text: String): Boolean = when (text.trim()) {
    "\u2713", "\u2714", "\u2611", "\u2705" -> true
    else -> false
}

fun sanitizePdfWinAnsiText(raw: String): String {
    if (raw.isEmpty()) return ""
    val sb = StringBuilder(raw.length)
    var lastWasSpace = false
    for (ch in raw) {
        val mapped: String? = when (ch) {
            '\r', '\n', '\t', '\u00A0' -> " "
            '\u2013', '\u2014', '\u2212' -> "-"
            '\u2018', '\u2019' -> "'"
            '\u201C', '\u201D' -> "\""
            '\u2026' -> "..."
            '\u2713', '\u2714', '\u2611', '\u2705' -> "v"
            '\u2717', '\u2718', '\u00D7' -> "x"
            else -> {
                val code = ch.code
                if (code in 0x20..0x7E || (code in 0xA1..0xFF && code != 0xAD)) {
                    ch.toString()
                } else {
                    null
                }
            }
        }
        if (mapped == null) continue
        if (mapped == " ") {
            if (!lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        } else {
            sb.append(mapped)
            lastWasSpace = false
        }
    }
    return sb.toString().trim()
}

fun calculateTextAnnotationPosition(
    pageWidthPt: Float,
    pageHeightPt: Float,
    textWidthPt: Float,
    fontSizePt: Float,
    normalizedX: Float,
    normalizedY: Float,
): Pair<Float, Float> {
    if (!pageWidthPt.isFinite() || !pageHeightPt.isFinite() || pageWidthPt <= 0f || pageHeightPt <= 0f) {
        return 0f to 0f
    }
    val safeFontSize = (if (fontSizePt.isFinite()) fontSizePt else 14f).coerceIn(6f, 72f)
    val safeTextWidth = (if (textWidthPt.isFinite()) textWidthPt else 0f).coerceIn(0f, pageWidthPt)
    val safeX = (if (normalizedX.isFinite()) normalizedX else 0f).coerceIn(0f, 1f)
    val safeYTop = (if (normalizedY.isFinite()) normalizedY else 0f).coerceIn(0f, 1f)

    val maxX = (pageWidthPt - safeTextWidth).coerceAtLeast(0f)
    val x = (safeX * pageWidthPt).coerceIn(0f, maxX)

    val topYPt = (1f - safeYTop) * pageHeightPt
    val minY = (safeFontSize * 0.2f).coerceAtMost(pageHeightPt)
    val maxY = (pageHeightPt - safeFontSize * 0.85f).coerceAtLeast(minY)
    val baselineY = (topYPt - safeFontSize * 0.85f).coerceIn(minY, maxY)
    return x to baselineY
}

fun calculateCheckmarkPdfBox(
    pageWidthPt: Float,
    pageHeightPt: Float,
    normalizedX: Float,
    normalizedY: Float,
    fontSizePt: Float,
): FloatArray {
    if (!pageWidthPt.isFinite() || !pageHeightPt.isFinite() || pageWidthPt <= 0f || pageHeightPt <= 0f) {
        return floatArrayOf(0f, 0f, 0f)
    }
    val safeFontSize = (if (fontSizePt.isFinite()) fontSizePt else 14f).coerceIn(6f, 72f)
    val size = (safeFontSize * 1.15f).coerceAtMost(minOf(pageWidthPt, pageHeightPt))
    val safeX = (if (normalizedX.isFinite()) normalizedX else 0f).coerceIn(0f, 1f)
    val safeYTop = (if (normalizedY.isFinite()) normalizedY else 0f).coerceIn(0f, 1f)
    val x = (safeX * pageWidthPt).coerceIn(0f, (pageWidthPt - size).coerceAtLeast(0f))
    val topYPt = (1f - safeYTop) * pageHeightPt
    val y = (topYPt - size).coerceIn(0f, (pageHeightPt - size).coerceAtLeast(0f))
    return floatArrayOf(x, y, size)
}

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
    private const val REDACT_MAX_DIMENSION_PX = 2048
    private const val REDACT_JPEG_QUALITY = 0.92f
    private val stagedImportCounter = AtomicInteger(0)
    private val STANDARD_METADATA_KEYS = setOf(
        COSName.TITLE,
        COSName.AUTHOR,
        COSName.SUBJECT,
        COSName.KEYWORDS,
        COSName.CREATOR,
        COSName.PRODUCER,
        COSName.CREATION_DATE,
        COSName.MOD_DATE,
        COSName.TRAPPED,
    )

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

    fun tryExtractEmbeddedPdfPageTexts(
        context: Context,
        sourceUri: Uri,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): List<String>? {
        ensureInitialized(context)
        val doc = try {
            loadDocumentWithByteCount(context, sourceUri).first
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            throw e
        } catch (_: Throwable) {
            return null
        }
        return try {
            extractEmbeddedPdfPageTextsFromDoc(
                doc = doc,
                onPageProgress = onPageProgress,
                isCancelled = isCancelled,
            )
        } finally {
            runCatching { doc.close() }
        }
    }

    internal fun extractEmbeddedPdfPageTextsFromDoc(
        doc: PDDocument,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): List<String> {
        val totalPages = doc.numberOfPages
        if (totalPages <= 0) return emptyList()
        val results = ArrayList<String>(totalPages)
        val stripper = PDFTextStripper().apply {
            sortByPosition = true
        }
        for (pageIndex in 0 until totalPages) {
            if (isCancelled()) {
                throw CancellationException("PDF text extraction cancelled")
            }
            onPageProgress(pageIndex + 1, totalPages)
            val pageNumber = pageIndex + 1
            stripper.startPage = pageNumber
            stripper.endPage = pageNumber
            val stripped = runCatching { stripper.getText(doc) }.getOrNull()?.trim().orEmpty()
            results.add(stripped)
        }
        return results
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
        val results: MutableList<String> = try {
            extractEmbeddedPdfPageTextsFromDoc(
                doc = doc,
                onPageProgress = onPageProgress,
                isCancelled = {
                    coroutineContext.ensureActive()
                    isCancelled()
                },
            ).toMutableList()
        } finally {
            runCatching { doc.close() }
        }

        val totalPages = results.size
        if (totalPages <= 0) return@withContext emptyList()
        val blankPageIndices = results.indices.filter { results[it].isBlank() }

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

    fun readPdfMetadataSummary(
        context: Context,
        sourceUri: Uri,
        language: AppLanguage = AppLanguage.ID,
    ): Map<String, String> {
        ensureInitialized(context)
        val doc = loadDocumentWithByteCount(context, sourceUri, language).first
        return try {
            extractDocumentMetadataSummary(doc)
        } finally {
            runCatching { doc.close() }
        }
    }

    fun sanitizePdfMetadata(
        context: Context,
        sourceUri: Uri,
        outputStream: OutputStream,
        language: AppLanguage = AppLanguage.ID,
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (isCancelled()) {
            throw CancellationException("PDF metadata sanitize cancelled")
        }
        ensureInitialized(context)
        val doc = loadDocumentWithByteCount(context, sourceUri, language).first
        try {
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages, language = language))
            }
            if (isCancelled()) {
                throw CancellationException("PDF metadata sanitize cancelled")
            }
            stripDocumentMetadata(doc)
            if (isCancelled()) {
                throw CancellationException("PDF metadata sanitize cancelled")
            }
            doc.save(outputStream)
            outputStream.flush()
            return totalPages
        } finally {
            runCatching { doc.close() }
        }
    }

    internal fun extractDocumentMetadataSummary(doc: PDDocument): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val info = doc.documentInformation
        if (info != null) {
            fun putIfNonBlank(label: String, value: String?) {
                val cleaned = value?.trim()
                if (!cleaned.isNullOrEmpty()) {
                    result[label] = cleaned
                }
            }
            putIfNonBlank("Title", info.title)
            putIfNonBlank("Author", info.author)
            putIfNonBlank("Subject", info.subject)
            putIfNonBlank("Keywords", info.keywords)
            putIfNonBlank("Creator", info.creator)
            putIfNonBlank("Producer", info.producer)
            putIfNonBlank("CreationDate", formatMetadataCalendar(info.creationDate))
            putIfNonBlank("ModDate", formatMetadataCalendar(info.modificationDate))
            putIfNonBlank("Trapped", info.trapped)

            val keys = info.cosObject.keySet().orEmpty()
            for (key in keys) {
                if (key in STANDARD_METADATA_KEYS) continue
                val customVal = runCatching {
                    info.getCustomMetadataValue(key.name) ?: info.cosObject.getString(key)
                }.getOrNull()?.trim()
                if (!customVal.isNullOrEmpty()) {
                    result[key.name] = customVal
                }
            }
        }
        if (doc.documentCatalog.metadata != null) {
            result["XMP"] = "Embedded XMP"
        }
        return result
    }

    internal fun stripDocumentMetadata(doc: PDDocument) {
        val info = doc.documentInformation
        if (info != null) {
            info.title = null
            info.author = null
            info.subject = null
            info.keywords = null
            info.creator = null
            info.producer = null
            info.creationDate = null
            info.modificationDate = null
            info.trapped = null
            info.cosObject.clear()
        }
        doc.documentInformation = PDDocumentInformation()
        doc.document.trailer.removeItem(COSName.INFO)
        doc.documentCatalog.metadata = null
        doc.documentCatalog.cosObject.removeItem(COSName.METADATA)
    }

    fun addPageNumbersToPdf(
        context: Context,
        sourceUri: Uri,
        outputStream: OutputStream,
        position: PdfPageNumberPosition = PdfPageNumberPosition.BOTTOM_CENTER,
        format: PdfPageNumberFormat = PdfPageNumberFormat.PAGE_OF_TOTAL,
        language: AppLanguage = AppLanguage.ID,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (isCancelled()) {
            throw CancellationException("PDF page numbering cancelled")
        }
        ensureInitialized(context)
        val doc = loadDocumentWithByteCount(context, sourceUri, language).first
        try {
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages, language = language))
            }
            stampPageNumbersOnDocument(
                doc = doc,
                position = position,
                format = format,
                onPageProgress = onPageProgress,
                isCancelled = isCancelled,
            )
            if (isCancelled()) {
                throw CancellationException("PDF page numbering cancelled")
            }
            doc.save(outputStream)
            outputStream.flush()
            return totalPages
        } finally {
            runCatching { doc.close() }
        }
    }

    internal fun stampPageNumbersOnDocument(
        doc: PDDocument,
        position: PdfPageNumberPosition,
        format: PdfPageNumberFormat,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): Int {
        val totalPages = doc.numberOfPages
        val font = PDType1Font.HELVETICA
        for (pageIndex in 0 until totalPages) {
            if (isCancelled()) {
                throw CancellationException("PDF page numbering cancelled")
            }
            onPageProgress(pageIndex + 1, totalPages)
            val page = doc.getPage(pageIndex)
            val geometry = resolvePageVisualGeometry(page) ?: continue
            val label = formatPdfPageNumberLabel(pageIndex + 1, totalPages, format)
            val fontSizePt = (minOf(geometry.visualWidthPt, geometry.visualHeightPt) * 0.017f)
                .coerceIn(9f, 14f)
            val textWidthPt = runCatching {
                font.getStringWidth(label) / 1000f * fontSizePt
            }.getOrElse { label.length * fontSizePt * 0.55f }
            val (x, y) = calculatePdfPageNumberPosition(
                pageWidthPt = geometry.visualWidthPt,
                pageHeightPt = geometry.visualHeightPt,
                textWidthPt = textWidthPt,
                position = position,
                fontSizePt = fontSizePt,
            )
            PDPageContentStream(
                doc,
                page,
                PDPageContentStream.AppendMode.APPEND,
                true,
                true,
            ).use { contentStream ->
                contentStream.saveGraphicsState()
                contentStream.transform(geometry.visualToPageMatrix)
                contentStream.beginText()
                contentStream.setFont(font, fontSizePt)
                contentStream.setNonStrokingColor(60f / 255f, 60f / 255f, 60f / 255f)
                contentStream.newLineAtOffset(x, y)
                contentStream.showText(label)
                contentStream.endText()
                contentStream.restoreGraphicsState()
            }
        }
        return totalPages
    }

    fun redactPdf(
        context: Context,
        sourceUri: Uri,
        outputStream: OutputStream,
        redactions: List<PdfRedactionRect>,
        language: AppLanguage = AppLanguage.ID,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (isCancelled()) {
            throw CancellationException("PDF redaction cancelled")
        }
        ensureInitialized(context)

        val srcDoc = loadDocumentWithByteCount(context, sourceUri, language).first
        val outDoc = PDDocument(MemoryUsageSetting.setupTempFileOnly())
        try {
            val totalPages = srcDoc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages, language = language))
            }

            val normalizedByPage = redactions
                .mapNotNull(::normalizeRedactionRect)
                .filter { it.pageIndex in 0 until totalPages }
                .groupBy { it.pageIndex }

            val blackPaint = Paint().apply {
                color = Color.BLACK
                style = Paint.Style.FILL
                isAntiAlias = false
            }

            val writePages: (PdfRenderer?) -> Unit = { renderer ->
                for (pageIndex in 0 until totalPages) {
                    if (isCancelled()) {
                        throw CancellationException("PDF redaction cancelled")
                    }
                    onPageProgress(pageIndex + 1, totalPages)
                    val pageBoxes = normalizedByPage[pageIndex]
                    if (pageBoxes.isNullOrEmpty()) {
                        outDoc.importPage(srcDoc.getPage(pageIndex))
                    } else {
                        val activeRenderer = renderer
                            ?: throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))
                        if (pageIndex !in 0 until activeRenderer.pageCount) {
                            throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))
                        }
                        val (pageWidthPt, pageHeightPt, bitmap) = activeRenderer.openPage(pageIndex).use { pdfPage ->
                            val wPt = pdfPage.width.coerceAtLeast(1).toFloat()
                            val hPt = pdfPage.height.coerceAtLeast(1).toFloat()
                            val rendered = PageImageProcessor.renderPdfPageToBitmap(
                                page = pdfPage,
                                maxDimensionPx = REDACT_MAX_DIMENSION_PX,
                                renderMode = PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                            )
                            Triple(wPt, hPt, rendered)
                        }
                        try {
                            if (isCancelled()) {
                                throw CancellationException("PDF redaction cancelled")
                            }
                            val canvas = Canvas(bitmap)
                            for (box in pageBoxes) {
                                val px = calculateRedactionPixelRect(box, bitmap.width, bitmap.height) ?: continue
                                canvas.drawRect(
                                    px[0].toFloat(),
                                    px[1].toFloat(),
                                    px[2].toFloat(),
                                    px[3].toFloat(),
                                    blackPaint,
                                )
                            }
                            val flattenedPage = PDPage(PDRectangle(pageWidthPt, pageHeightPt))
                            outDoc.addPage(flattenedPage)
                            val pdImage = JPEGFactory.createFromImage(outDoc, bitmap, REDACT_JPEG_QUALITY)
                            PDPageContentStream(outDoc, flattenedPage).use { contentStream ->
                                contentStream.drawImage(pdImage, 0f, 0f, pageWidthPt, pageHeightPt)
                            }
                        } finally {
                            if (!bitmap.isRecycled) {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }

            if (normalizedByPage.isNotEmpty()) {
                PageImageProcessor.withPdfRenderer(context, sourceUri) { renderer ->
                    writePages(renderer)
                }
            } else {
                writePages(null)
            }

            if (isCancelled()) {
                throw CancellationException("PDF redaction cancelled")
            }
            outDoc.save(outputStream)
            outputStream.flush()
            return totalPages
        } finally {
            runCatching { outDoc.close() }
            runCatching { srcDoc.close() }
        }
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
    ): Int = applyFillAndSign(
        context = context,
        sourceUri = sourceUri,
        outputStream = outputStream,
        signatures = listOf(
            PdfSignaturePlacement(
                bitmap = signatureBitmap,
                pageIndex = pageIndex,
                centerXFraction = centerXFraction,
                centerYFraction = centerYFraction,
                widthFraction = widthFraction,
            ),
        ),
        textAnnotations = emptyList(),
        language = language,
        isCancelled = isCancelled,
    )

    fun applyFillAndSign(
        context: Context,
        sourceUri: Uri,
        outputStream: OutputStream,
        signatures: List<PdfSignaturePlacement> = emptyList(),
        textAnnotations: List<PdfTextAnnotation> = emptyList(),
        language: AppLanguage = AppLanguage.ID,
        isCancelled: () -> Boolean = { false },
    ): Int {
        if (isCancelled()) {
            throw CancellationException("PDF signing cancelled")
        }
        for (sig in signatures) {
            if (sig.bitmap.isRecycled || sig.bitmap.width <= 0 || sig.bitmap.height <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))
            }
        }
        ensureInitialized(context)

        val doc = loadDocumentWithByteCount(context, sourceUri, language).first
        try {
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw IOException(localizedError(context, R.string.error_pdf_empty_pages, language = language))
            }
            for (sig in signatures) {
                if (sig.pageIndex !in 0 until totalPages) {
                    throw IOException(
                        localizedError(
                            context,
                            R.string.error_reorder_invalid_page,
                            sig.pageIndex + 1,
                            language = language,
                        ),
                    )
                }
            }
            if (isCancelled()) {
                throw CancellationException("PDF signing cancelled")
            }

            val sigsByPage = signatures.groupBy { it.pageIndex }
            val textsByPage = textAnnotations
                .filter { it.pageIndex in 0 until totalPages && it.text.isNotBlank() }
                .groupBy { it.pageIndex }
            val touchedPages = (sigsByPage.keys + textsByPage.keys).sorted()

            for (pageIdx in touchedPages) {
                if (isCancelled()) {
                    throw CancellationException("PDF signing cancelled")
                }
                val page = doc.getPage(pageIdx)
                val geometry = resolvePageVisualGeometry(page)
                    ?: throw IOException(localizedError(context, R.string.error_pdf_unreadable, language = language))

                val pageSigs = sigsByPage[pageIdx].orEmpty()
                val pageTexts = textsByPage[pageIdx].orEmpty()
                val pdImages = pageSigs.map { placement ->
                    placement to LosslessFactory.createFromImage(doc, placement.bitmap)
                }

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true,
                ).use { contentStream ->
                    contentStream.saveGraphicsState()
                    contentStream.transform(geometry.visualToPageMatrix)

                    for ((placement, pdImage) in pdImages) {
                        val sigAspectRatio = placement.bitmap.width.toFloat() / placement.bitmap.height.toFloat()
                        val rect = calculateSignaturePdfRect(
                            pageWidthPt = geometry.visualWidthPt,
                            pageHeightPt = geometry.visualHeightPt,
                            sigAspectRatio = sigAspectRatio,
                            centerXFraction = placement.centerXFraction,
                            centerYFraction = placement.centerYFraction,
                            widthFraction = placement.widthFraction,
                        )
                        contentStream.drawImage(pdImage, rect[0], rect[1], rect[2], rect[3])
                    }

                    for (annotation in pageTexts) {
                        drawTextAnnotation(
                            contentStream = contentStream,
                            annotation = annotation,
                            pageWidthPt = geometry.visualWidthPt,
                            pageHeightPt = geometry.visualHeightPt,
                        )
                    }

                    contentStream.restoreGraphicsState()
                }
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

    internal fun stampTextAnnotationsOnDocument(
        doc: PDDocument,
        textAnnotations: List<PdfTextAnnotation>,
    ): Int {
        val totalPages = doc.numberOfPages
        val textsByPage = textAnnotations
            .filter { it.pageIndex in 0 until totalPages && it.text.isNotBlank() }
            .groupBy { it.pageIndex }
        var stampedCount = 0
        for ((pageIdx, annotations) in textsByPage) {
            val page = doc.getPage(pageIdx)
            val geometry = resolvePageVisualGeometry(page) ?: continue
            PDPageContentStream(
                doc,
                page,
                PDPageContentStream.AppendMode.APPEND,
                true,
                true,
            ).use { contentStream ->
                contentStream.saveGraphicsState()
                contentStream.transform(geometry.visualToPageMatrix)
                for (annotation in annotations) {
                    if (drawTextAnnotation(contentStream, annotation, geometry.visualWidthPt, geometry.visualHeightPt)) {
                        stampedCount++
                    }
                }
                contentStream.restoreGraphicsState()
            }
        }
        return stampedCount
    }

    private data class PageVisualGeometry(
        val visualWidthPt: Float,
        val visualHeightPt: Float,
        val visualToPageMatrix: PdfMatrix,
    )

    private fun resolvePageVisualGeometry(page: PDPage): PageVisualGeometry? {
        val cropBox = page.cropBox?.takeIf { it.width > 0f && it.height > 0f }
            ?: page.mediaBox?.takeIf { it.width > 0f && it.height > 0f }
            ?: return null
        val llx = cropBox.lowerLeftX
        val lly = cropBox.lowerLeftY
        val cbW = cropBox.width
        val cbH = cropBox.height
        val rotation = PageImageProcessor.normalizeRotation(page.rotation)
        val visualWidthPt = if (rotation == 90 || rotation == 270) cbH else cbW
        val visualHeightPt = if (rotation == 90 || rotation == 270) cbW else cbH
        val visualToPageMatrix = when (rotation) {
            90 -> PdfMatrix(0f, 1f, -1f, 0f, llx + cbW, lly)
            180 -> PdfMatrix(-1f, 0f, 0f, -1f, llx + cbW, lly + cbH)
            270 -> PdfMatrix(0f, -1f, 1f, 0f, llx, lly + cbH)
            else -> PdfMatrix(1f, 0f, 0f, 1f, llx, lly)
        }
        return PageVisualGeometry(
            visualWidthPt = visualWidthPt,
            visualHeightPt = visualHeightPt,
            visualToPageMatrix = visualToPageMatrix,
        )
    }

    private fun drawTextAnnotation(
        contentStream: PDPageContentStream,
        annotation: PdfTextAnnotation,
        pageWidthPt: Float,
        pageHeightPt: Float,
    ): Boolean {
        val trimmed = annotation.text.trim()
        if (trimmed.isEmpty()) return false

        val fontSizePt = (if (annotation.fontSizePt.isFinite()) annotation.fontSizePt else 14f)
            .coerceIn(6f, 72f)
        val inkR = if (annotation.isBlueInk) 22f / 255f else 18f / 255f
        val inkG = if (annotation.isBlueInk) 74f / 255f else 24f / 255f
        val inkB = if (annotation.isBlueInk) 168f / 255f else 38f / 255f

        if (isCheckmarkOnlyText(trimmed)) {
            val box = calculateCheckmarkPdfBox(
                pageWidthPt = pageWidthPt,
                pageHeightPt = pageHeightPt,
                normalizedX = annotation.normalizedX,
                normalizedY = annotation.normalizedY,
                fontSizePt = fontSizePt,
            )
            val x = box[0]
            val y = box[1]
            val size = box[2]
            if (size <= 0f) return false
            contentStream.saveGraphicsState()
            contentStream.setStrokingColor(inkR, inkG, inkB)
            contentStream.setLineWidth((fontSizePt * 0.15f).coerceIn(1.2f, 4.5f))
            contentStream.setLineCapStyle(1)
            contentStream.setLineJoinStyle(1)
            contentStream.moveTo(x + size * 0.14f, y + size * 0.48f)
            contentStream.lineTo(x + size * 0.40f, y + size * 0.18f)
            contentStream.lineTo(x + size * 0.88f, y + size * 0.82f)
            contentStream.stroke()
            contentStream.restoreGraphicsState()
            return true
        }

        val font = PDType1Font.HELVETICA
        val safeText = encodeSafeForWinAnsiFont(sanitizePdfWinAnsiText(trimmed), font)
        if (safeText.isEmpty()) return false

        val textWidthPt = runCatching {
            font.getStringWidth(safeText) / 1000f * fontSizePt
        }.getOrElse { safeText.length * fontSizePt * 0.52f }

        val (x, baselineY) = calculateTextAnnotationPosition(
            pageWidthPt = pageWidthPt,
            pageHeightPt = pageHeightPt,
            textWidthPt = textWidthPt,
            fontSizePt = fontSizePt,
            normalizedX = annotation.normalizedX,
            normalizedY = annotation.normalizedY,
        )

        contentStream.beginText()
        contentStream.setFont(font, fontSizePt)
        contentStream.setNonStrokingColor(inkR, inkG, inkB)
        contentStream.newLineAtOffset(x, baselineY)
        contentStream.showText(safeText)
        contentStream.endText()
        return true
    }

    private fun encodeSafeForWinAnsiFont(text: String, font: PDType1Font): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val canEncode = runCatching {
                font.encode(ch.toString())
                true
            }.getOrDefault(false)
            if (canEncode) {
                sb.append(ch)
            }
        }
        return sb.toString().trim()
    }

    private fun formatMetadataCalendar(calendar: Calendar?): String? {
        if (calendar == null) return null
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(calendar.time)
        }.getOrNull()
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
