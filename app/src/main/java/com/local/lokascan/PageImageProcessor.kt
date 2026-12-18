package com.local.lokascan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

enum class PdfQuality(
    val shortSidePx: Int,
    val longSidePx: Int,
    val marginPx: Int,
    val preferRgb565: Boolean,
) {
    STANDARD(shortSidePx = 1240, longSidePx = 1754, marginPx = 36, preferRgb565 = false),
    COMPACT(shortSidePx = 827, longSidePx = 1169, marginPx = 24, preferRgb565 = true),
}

enum class PdfLayoutMode {
    STANDARD,
    ID_CARD,
}

enum class PdfPaperSize {
    A4,
    F4,
    FIT_IMAGE,
}

/**
 * Normalized crop rectangle in rotated display space (0f..1f on both axes).
 * Applied after quarter-turn rotation so preview coordinates match exported PDF/JPEG 1:1.
 */
@Immutable
data class PageCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float
        get() = (right - left).coerceAtLeast(0f)

    val height: Float
        get() = (bottom - top).coerceAtLeast(0f)

    val isFullFrame: Boolean
        get() = left <= FULL_FRAME_EPSILON &&
            top <= FULL_FRAME_EPSILON &&
            right >= 1f - FULL_FRAME_EPSILON &&
            bottom >= 1f - FULL_FRAME_EPSILON

    fun normalized(minSize: Float = MIN_CROP_SIZE): PageCropRect {
        val safeMin = minSize.coerceIn(0.05f, 1f)
        var l = left.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        var t = top.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        var r = right.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        var b = bottom.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f

        if (l > r) {
            val tmp = l
            l = r
            r = tmp
        }
        if (t > b) {
            val tmp = t
            t = b
            b = tmp
        }

        if (r - l < safeMin) {
            val centerX = ((l + r) * 0.5f).coerceIn(safeMin * 0.5f, 1f - safeMin * 0.5f)
            l = (centerX - safeMin * 0.5f).coerceIn(0f, 1f - safeMin)
            r = (l + safeMin).coerceAtMost(1f)
        }
        if (b - t < safeMin) {
            val centerY = ((t + b) * 0.5f).coerceIn(safeMin * 0.5f, 1f - safeMin * 0.5f)
            t = (centerY - safeMin * 0.5f).coerceIn(0f, 1f - safeMin)
            b = (t + safeMin).coerceAtMost(1f)
        }

        return PageCropRect(left = l, top = t, right = r, bottom = b)
    }

    fun rotateClockwise(degrees: Int): PageCropRect {
        val norm = normalized()
        if (norm.isFullFrame) return FULL
        return when (PageImageProcessor.normalizeRotation(degrees)) {
            90 -> PageCropRect(
                left = 1f - norm.bottom,
                top = norm.left,
                right = 1f - norm.top,
                bottom = norm.right,
            ).normalized()
            180 -> PageCropRect(
                left = 1f - norm.right,
                top = 1f - norm.bottom,
                right = 1f - norm.left,
                bottom = 1f - norm.top,
            ).normalized()
            270 -> PageCropRect(
                left = norm.top,
                top = 1f - norm.right,
                right = norm.bottom,
                bottom = 1f - norm.left,
            ).normalized()
            else -> norm
        }
    }

    companion object {
        const val MIN_CROP_SIZE: Float = 0.1f
        private const val FULL_FRAME_EPSILON: Float = 0.002f
        val FULL: PageCropRect = PageCropRect()
    }
}

/**
 * Per-page manual adjustments applied on top of [PageFilter] and rotation.
 * - [brightness]: normalized shift in [-0.5f, 0.5f] (0f = neutral).
 * - [contrast]: multiplier around mid-gray in [0.5f, 1.8f] (1f = neutral).
 * - [cropRect]: normalized crop box in rotated display space.
 */
@Immutable
data class PageAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val cropRect: PageCropRect = PageCropRect.FULL,
) {
    val hasDefaultTone: Boolean
        get() = abs(brightness) <= TONE_EPSILON && abs(contrast - 1f) <= TONE_EPSILON

    val isDefault: Boolean
        get() = hasDefaultTone && cropRect.isFullFrame

    fun normalized(): PageAdjustments {
        val safeBrightness = brightness.takeIf { it.isFinite() }
            ?.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
            ?: 0f
        val safeContrast = contrast.takeIf { it.isFinite() }
            ?.coerceIn(MIN_CONTRAST, MAX_CONTRAST)
            ?: 1f
        return PageAdjustments(
            brightness = if (abs(safeBrightness) <= TONE_EPSILON) 0f else safeBrightness,
            contrast = if (abs(safeContrast - 1f) <= TONE_EPSILON) 1f else safeContrast,
            cropRect = cropRect.normalized(),
        )
    }

    companion object {
        const val MIN_BRIGHTNESS: Float = -0.5f
        const val MAX_BRIGHTNESS: Float = 0.5f
        const val MIN_CONTRAST: Float = 0.5f
        const val MAX_CONTRAST: Float = 1.8f
        private const val TONE_EPSILON: Float = 0.005f
        val DEFAULT: PageAdjustments = PageAdjustments()
    }
}

@Immutable
data class ScanPageNumberOptions(
    val enabled: Boolean = false,
    val bottomRight: Boolean = false,
    val includeTotal: Boolean = true,
)

object PageImageProcessor {
    private val WHITESPACE_RUN_REGEX = Regex("\\s+")

    fun sanitizeWatermarkText(raw: String, maxLength: Int = 80): String {
        if (maxLength <= 0) return ""
        val collapsed = raw.replace(WHITESPACE_RUN_REGEX, " ").trim()
        return if (collapsed.length <= maxLength) {
            collapsed
        } else {
            collapsed.take(maxLength).trimEnd()
        }
    }

    fun calculateIdCardSlotRects(
        pageWidth: Int,
        pageHeight: Int,
        margin: Int,
        gap: Int,
    ): Pair<IntArray, IntArray> {
        val safeWidth = pageWidth.coerceAtLeast(1)
        val safeHeight = pageHeight.coerceAtLeast(1)
        val safeMargin = margin.coerceAtLeast(0)
        val safeGap = gap.coerceAtLeast(0)

        val availWidth = (safeWidth - safeMargin * 2).coerceAtLeast(1)
        val availHeight = (safeHeight - safeMargin * 2).coerceAtLeast(1)

        val slotWidth = (availWidth * 0.72f).roundToInt().coerceIn(1, availWidth)
        val left = safeMargin + (availWidth - slotWidth) / 2
        val right = left + slotWidth

        val effectiveGap = safeGap.coerceAtMost((availHeight - 2).coerceAtLeast(0))
        val slotHeight = ((availHeight - effectiveGap) / 2).coerceAtLeast(1)
        val totalSlotsHeight = slotHeight * 2 + effectiveGap
        val topStart = safeMargin + ((availHeight - totalSlotsHeight) / 2).coerceAtLeast(0)

        val topSlot = intArrayOf(left, topStart, right, topStart + slotHeight)
        val bottomTop = topStart + slotHeight + effectiveGap
        val bottomSlot = intArrayOf(left, bottomTop, right, bottomTop + slotHeight)
        return topSlot to bottomSlot
    }

    fun calculatePdfRenderSize(
        pageWidthPt: Int,
        pageHeightPt: Int,
        maxDimensionPx: Int,
    ): Pair<Int, Int> {
        val safeMax = maxDimensionPx.coerceAtLeast(1)
        if (pageWidthPt <= 0 || pageHeightPt <= 0) {
            return safeMax to safeMax
        }
        val longest = max(pageWidthPt, pageHeightPt)
        val scale = safeMax.toFloat() / longest.toFloat()
        val outWidth = (pageWidthPt * scale).roundToInt().coerceIn(1, safeMax)
        val outHeight = (pageHeightPt * scale).roundToInt().coerceIn(1, safeMax)
        return outWidth to outHeight
    }

    fun drawWatermarkOnCanvas(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        text: String,
    ) {
        val cleanText = sanitizeWatermarkText(text)
        if (cleanText.isEmpty() || pageWidth <= 0 || pageHeight <= 0) return

        val minDim = minOf(pageWidth, pageHeight).toFloat()
        val baseTextSize = (minDim * 0.042f).coerceIn(14f, 64f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(52, 48, 48, 48)
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val maxStampWidth = pageWidth * 0.82f
        val measuredWidth = paint.measureText(cleanText)
        if (measuredWidth > maxStampWidth && measuredWidth > 0f) {
            paint.textSize = (baseTextSize * (maxStampWidth / measuredWidth)).coerceAtLeast(12f)
        }

        val finalTextWidth = paint.measureText(cleanText).coerceAtLeast(paint.textSize * 2f)
        val stepX = (finalTextWidth + minDim * 0.22f).coerceAtLeast(minDim * 0.35f)
        val stepY = (paint.textSize * 5.2f).coerceAtLeast(minDim * 0.20f)
        val diagonal = hypot(pageWidth.toDouble(), pageHeight.toDouble()).toFloat()

        canvas.save()
        try {
            canvas.translate(pageWidth / 2f, pageHeight / 2f)
            canvas.rotate(-35f)

            var rowIndex = 0
            var y = -diagonal
            while (y <= diagonal) {
                val xOffset = if (rowIndex % 2 == 0) 0f else stepX / 2f
                var x = -diagonal + xOffset
                while (x <= diagonal) {
                    canvas.drawText(cleanText, x, y, paint)
                    x += stepX
                }
                y += stepY
                rowIndex++
            }
        } finally {
            canvas.restore()
        }
    }

    fun formatPageNumberLabel(
        pageNumber: Int,
        totalPages: Int,
        includeTotal: Boolean = true,
    ): String {
        val safePage = pageNumber.coerceAtLeast(1)
        val safeTotal = totalPages.coerceAtLeast(safePage)
        return if (includeTotal) "$safePage / $safeTotal" else "$safePage"
    }

    fun drawPageNumberOnCanvas(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        pageNumber: Int,
        totalPages: Int,
        options: ScanPageNumberOptions,
    ) {
        if (!options.enabled || pageWidth <= 0 || pageHeight <= 0 || pageNumber <= 0 || totalPages <= 0) {
            return
        }

        val label = formatPageNumberLabel(
            pageNumber = pageNumber,
            totalPages = totalPages,
            includeTotal = options.includeTotal,
        )
        val minDim = minOf(pageWidth, pageHeight).toFloat()
        val textSizePx = (minDim * 0.018f).coerceIn(11f, 28f)
        val sideMargin = (minDim * 0.032f).coerceIn(14f, 48f)
        val bottomMargin = (minDim * 0.016f).coerceIn(8f, 24f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 38, 43, 52)
            textSize = textSizePx
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = if (options.bottomRight) Paint.Align.RIGHT else Paint.Align.CENTER
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(205, 255, 255, 255)
            style = Paint.Style.FILL
        }

        val fm = textPaint.fontMetrics
        val padX = textSizePx * 0.55f
        val padY = textSizePx * 0.28f
        val cornerRadius = textSizePx * 0.35f

        val textWidth = textPaint.measureText(label)
        val anchorX = if (options.bottomRight) pageWidth - sideMargin else pageWidth / 2f
        val baselineY = (pageHeight - bottomMargin - fm.descent - padY)
            .coerceAtLeast(-fm.ascent + padY)

        val textLeft = if (options.bottomRight) anchorX - textWidth else anchorX - textWidth / 2f
        val textRight = textLeft + textWidth
        val pillRect = RectF(
            (textLeft - padX).coerceAtLeast(0f),
            (baselineY + fm.ascent - padY).coerceAtLeast(0f),
            (textRight + padX).coerceAtMost(pageWidth.toFloat()),
            (baselineY + fm.descent + padY).coerceAtMost(pageHeight.toFloat()),
        )

        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, bgPaint)
        canvas.drawText(label, anchorX, baselineY, textPaint)
    }

    fun calculateCropPixelBounds(
        width: Int,
        height: Int,
        cropRect: PageCropRect,
    ): IntArray {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val normalized = cropRect.normalized()
        if (normalized.isFullFrame) {
            return intArrayOf(0, 0, safeW, safeH)
        }
        val left = (normalized.left * safeW).roundToInt().coerceIn(0, safeW - 1)
        val top = (normalized.top * safeH).roundToInt().coerceIn(0, safeH - 1)
        val right = (normalized.right * safeW).roundToInt().coerceIn(left + 1, safeW)
        val bottom = (normalized.bottom * safeH).roundToInt().coerceIn(top + 1, safeH)
        return intArrayOf(left, top, right, bottom)
    }

    fun normalizeRotation(degrees: Int): Int {
        val normalized = ((degrees % 360) + 360) % 360
        return ((normalized + 45) / 90 * 90) % 360
    }

    fun calculateFitRect(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
        margin: Int,
    ): IntArray {
        val safeMargin = margin.coerceAtLeast(0)
        val availWidth = (dstWidth - safeMargin * 2).coerceAtLeast(1)
        val availHeight = (dstHeight - safeMargin * 2).coerceAtLeast(1)
        if (srcWidth <= 0 || srcHeight <= 0) {
            return intArrayOf(
                safeMargin,
                safeMargin,
                safeMargin + availWidth,
                safeMargin + availHeight,
            )
        }

        val scale = minOf(
            availWidth.toFloat() / srcWidth.toFloat(),
            availHeight.toFloat() / srcHeight.toFloat(),
        )
        val drawnWidth = (srcWidth * scale).roundToInt().coerceIn(1, availWidth)
        val drawnHeight = (srcHeight * scale).roundToInt().coerceIn(1, availHeight)
        val left = safeMargin + (availWidth - drawnWidth) / 2
        val top = safeMargin + (availHeight - drawnHeight) / 2
        return intArrayOf(left, top, left + drawnWidth, top + drawnHeight)
    }

    fun requiresLocalProcessing(filter: PageFilter): Boolean = when (filter) {
        PageFilter.DOCUMENT_CONTRAST,
        PageFilter.BLACK_AND_WHITE,
        PageFilter.COLOR_ENHANCE,
        -> true
        PageFilter.ORIGINAL,
        PageFilter.GRAYSCALE,
        PageFilter.WARM_PAPER,
        -> false
    }

    fun filterColorMatrixValues(filter: PageFilter): FloatArray? = when (filter) {
        PageFilter.ORIGINAL -> null
        PageFilter.COLOR_ENHANCE -> concatColorMatrices(
            post = contrastMatrixValues(scale = 1.22f, brightnessOffset = 12f),
            base = saturationMatrixValues(1.12f),
        )
        PageFilter.GRAYSCALE -> concatColorMatrices(
            post = contrastMatrixValues(scale = 1.08f, brightnessOffset = -4f),
            base = saturationMatrixValues(0f),
        )
        PageFilter.DOCUMENT_CONTRAST -> concatColorMatrices(
            post = contrastMatrixValues(scale = 1.45f, brightnessOffset = -32f),
            base = saturationMatrixValues(0f),
        )
        PageFilter.BLACK_AND_WHITE -> concatColorMatrices(
            post = contrastMatrixValues(scale = 2.4f, brightnessOffset = -145f),
            base = saturationMatrixValues(0f),
        )
        PageFilter.WARM_PAPER -> concatColorMatrices(
            post = rgbScaleMatrixValues(red = 1.04f, green = 1.0f, blue = 0.92f),
            base = contrastMatrixValues(scale = 1.10f, brightnessOffset = 4f),
        )
    }

    fun adjustmentColorMatrixValues(adjustments: PageAdjustments): FloatArray? {
        val normalized = adjustments.normalized()
        if (normalized.hasDefaultTone) return null
        val scale = normalized.contrast
        val offset = 128f * (1f - scale) + normalized.brightness * 255f
        return contrastMatrixValues(scale = scale, brightnessOffset = offset)
    }

    fun combinedColorMatrixValues(
        filter: PageFilter,
        adjustments: PageAdjustments = PageAdjustments.DEFAULT,
    ): FloatArray? {
        val filterMatrix = filterColorMatrixValues(filter)
        val adjustMatrix = adjustmentColorMatrixValues(adjustments)
        return when {
            filterMatrix == null -> adjustMatrix
            adjustMatrix == null -> filterMatrix
            else -> concatColorMatrices(post = adjustMatrix, base = filterMatrix)
        }
    }

    internal fun buildToneAdjustmentLut(adjustments: PageAdjustments): IntArray? {
        val normalized = adjustments.normalized()
        if (normalized.hasDefaultTone) return null
        val scale = normalized.contrast
        val offset = 128f * (1f - scale) + normalized.brightness * 255f
        return IntArray(256) { v ->
            (v * scale + offset).roundToInt().coerceIn(0, 255)
        }
    }

    /**
     * Decodes and transforms a scanned page in deterministic order:
     * 1. Rotate by quarter-turn [rotationDegrees].
     * 2. Crop in rotated display space using [adjustments.cropRect].
     * 3. Scale so the cropped longest edge fits within [maxDimensionPx].
     * 4. Apply [filter] (ColorMatrix or local background-division filter).
     * 5. Apply manual brightness and contrast from [adjustments].
     */
    fun decodeTransformedBitmap(
        context: Context,
        uri: Uri,
        rotationDegrees: Int,
        filter: PageFilter,
        maxDimensionPx: Int,
        preferRgb565: Boolean = false,
        adjustments: PageAdjustments = PageAdjustments.DEFAULT,
    ): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        val boundsStream = openUriInputStream(context, uri) ?: return null
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }

        val srcWidth = boundsOptions.outWidth
        val srcHeight = boundsOptions.outHeight
        if (srcWidth <= 0 || srcHeight <= 0) return null

        val safeMaxDim = maxDimensionPx.coerceAtLeast(1)
        val normalizedAdjustments = adjustments.normalized()
        val crop = normalizedAdjustments.cropRect
        val hasCrop = !crop.isFullFrame
        val decodeTargetDim = if (hasCrop) {
            val cropSpan = max(crop.width, crop.height).coerceAtLeast(0.25f)
            (safeMaxDim / cropSpan).roundToInt().coerceAtMost(safeMaxDim * 2)
        } else {
            safeMaxDim
        }

        val bitmapConfig = if (preferRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val localProcessing = requiresLocalProcessing(filter)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(srcWidth, srcHeight, decodeTargetDim)
            inPreferredConfig = bitmapConfig
            inMutable = localProcessing
        }

        val decodeStream = openUriInputStream(context, uri) ?: return null
        val decoded = decodeStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val normalizedRotation = normalizeRotation(rotationDegrees)
        val decodedWidth = decoded.width
        val decodedHeight = decoded.height
        val swapDimensions = normalizedRotation == 90 || normalizedRotation == 270
        val rotWidth = if (swapDimensions) decodedHeight else decodedWidth
        val rotHeight = if (swapDimensions) decodedWidth else decodedHeight

        val cropBounds = calculateCropPixelBounds(rotWidth, rotHeight, crop)
        val cropLeft = cropBounds[0]
        val cropTop = cropBounds[1]
        val cropWidth = (cropBounds[2] - cropBounds[0]).coerceAtLeast(1)
        val cropHeight = (cropBounds[3] - cropBounds[1]).coerceAtLeast(1)

        val longestCroppedEdge = max(cropWidth, cropHeight)
        val needsScale = longestCroppedEdge > safeMaxDim
        val colorMatrix = if (localProcessing) {
            null
        } else {
            combinedColorMatrixValues(filter, normalizedAdjustments)?.let(::ColorMatrix)
        }
        val toneLut = if (localProcessing) buildToneAdjustmentLut(normalizedAdjustments) else null
        val needsConfigConversion = preferRgb565 && decoded.config != Bitmap.Config.RGB_565
        val needsTransformPass =
            needsScale ||
                normalizedRotation != 0 ||
                hasCrop ||
                colorMatrix != null ||
                needsConfigConversion ||
                (localProcessing && !decoded.isMutable)

        val workingBitmap: Bitmap = if (!needsTransformPass) {
            decoded
        } else {
            val outWidth: Int
            val outHeight: Int
            if (needsScale) {
                val scale = safeMaxDim.toFloat() / longestCroppedEdge.toFloat()
                outWidth = (cropWidth * scale).roundToInt().coerceAtLeast(1)
                outHeight = (cropHeight * scale).roundToInt().coerceAtLeast(1)
            } else {
                outWidth = cropWidth
                outHeight = cropHeight
            }

            val matrix = Matrix().apply {
                if (normalizedRotation != 0) {
                    postRotate(normalizedRotation.toFloat())
                    when (normalizedRotation) {
                        90 -> postTranslate(rotWidth.toFloat(), 0f)
                        180 -> postTranslate(rotWidth.toFloat(), rotHeight.toFloat())
                        270 -> postTranslate(0f, rotHeight.toFloat())
                    }
                }
                if (hasCrop) {
                    postTranslate(-cropLeft.toFloat(), -cropTop.toFloat())
                }
                if (outWidth != cropWidth || outHeight != cropHeight) {
                    postScale(
                        outWidth.toFloat() / cropWidth.toFloat(),
                        outHeight.toFloat() / cropHeight.toFloat(),
                    )
                }
            }

            val paint = Paint(
                Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG,
            ).apply {
                if (colorMatrix != null) {
                    colorFilter = ColorMatrixColorFilter(colorMatrix)
                }
            }

            var output: Bitmap? = null
            try {
                output = Bitmap.createBitmap(outWidth, outHeight, bitmapConfig)
                val canvas = Canvas(output)
                if (preferRgb565 && decoded.hasAlpha()) {
                    canvas.drawColor(Color.WHITE)
                }
                canvas.drawBitmap(decoded, matrix, paint)
                output
            } catch (t: Throwable) {
                if (output != null && !output.isRecycled) {
                    output.recycle()
                }
                throw t
            } finally {
                if (!decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        }

        if (!localProcessing) {
            return workingBitmap
        }

        return try {
            applyLocalDocumentFilter(workingBitmap, filter)
            if (toneLut != null) {
                applyToneAdjustmentLut(workingBitmap, toneLut)
            }
            workingBitmap
        } catch (t: Throwable) {
            if (!workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
            throw t
        }
    }

    fun resolvePaperDimensions(
        paperSize: PdfPaperSize,
        quality: PdfQuality,
        bitmapWidth: Int,
        bitmapHeight: Int,
        layoutMode: PdfLayoutMode = PdfLayoutMode.STANDARD,
    ): Pair<Int, Int> {
        val safeW = bitmapWidth.coerceAtLeast(1)
        val safeH = bitmapHeight.coerceAtLeast(1)
        val f4LongSidePx = (quality.shortSidePx * 330f / 215f).roundToInt()

        if (layoutMode == PdfLayoutMode.ID_CARD) {
            return when (paperSize) {
                PdfPaperSize.F4 -> quality.shortSidePx to f4LongSidePx
                PdfPaperSize.A4,
                PdfPaperSize.FIT_IMAGE,
                -> quality.shortSidePx to quality.longSidePx
            }
        }

        val isLandscape = safeW > safeH
        return when (paperSize) {
            PdfPaperSize.A4 -> if (isLandscape) {
                quality.longSidePx to quality.shortSidePx
            } else {
                quality.shortSidePx to quality.longSidePx
            }
            PdfPaperSize.F4 -> if (isLandscape) {
                f4LongSidePx to quality.shortSidePx
            } else {
                quality.shortSidePx to f4LongSidePx
            }
            PdfPaperSize.FIT_IMAGE -> safeW to safeH
        }
    }

    private fun drawSearchableTextLayer(
        canvas: Canvas,
        lines: List<OcrTextLine>,
        srcWidth: Int,
        srcHeight: Int,
        dstRect: Rect,
    ) {
        if (lines.isEmpty() || srcWidth <= 0 || srcHeight <= 0 || dstRect.width() <= 0 || dstRect.height() <= 0) {
            return
        }
        val scaleX = dstRect.width().toFloat() / srcWidth.toFloat()
        val scaleY = dstRect.height().toFloat() / srcHeight.toFloat()
        // Alpha = 1 (0.4%) ensures Skia emits PDF text operators while remaining invisible behind the page bitmap.
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(1, 0, 0, 0)
            style = Paint.Style.FILL
        }
        for (line in lines) {
            val boxW = (line.right - line.left) * scaleX
            val boxH = (line.bottom - line.top) * scaleY
            if (boxW <= 1f || boxH <= 1f) continue
            textPaint.textScaleX = 1f
            textPaint.textSize = (boxH * 0.85f).coerceIn(4f, 240f)
            val measured = textPaint.measureText(line.text)
            if (measured > 1f) {
                textPaint.textScaleX = (boxW / measured).coerceIn(0.4f, 2.5f)
            }
            val x = dstRect.left + line.left * scaleX
            val baselineY = dstRect.top + line.bottom * scaleY - boxH * 0.15f
            canvas.drawText(line.text, x, baselineY, textPaint)
        }
    }

    fun writePdfToStream(
        context: Context,
        pages: List<ScannedPage>,
        outputStream: OutputStream,
        quality: PdfQuality = PdfQuality.STANDARD,
        language: AppLanguage = AppLanguage.ID,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
        layoutMode: PdfLayoutMode = PdfLayoutMode.STANDARD,
        watermarkText: String = "",
        paperSize: PdfPaperSize = PdfPaperSize.A4,
        searchablePdf: Boolean = false,
        pageNumberOptions: ScanPageNumberOptions = ScanPageNumberOptions(),
        pageAdjustments: (ScannedPage) -> PageAdjustments = { PageAdjustments.DEFAULT },
    ) {
        if (pages.isEmpty()) {
            throw IOException(localizedError(context, language, R.string.error_no_pages_for_pdf))
        }

        val cleanWatermark = sanitizeWatermarkText(watermarkText)
        val pdfDocument = PdfDocument()
        val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        try {
            when (layoutMode) {
                PdfLayoutMode.STANDARD -> {
                    pages.forEachIndexed { index, page ->
                        if (isCancelled()) {
                            throw CancellationException("PDF export cancelled")
                        }
                        onPageProgress(index + 1, pages.size)

                        val bitmap = decodeTransformedBitmap(
                            context = context,
                            uri = page.uri,
                            rotationDegrees = page.rotationDegrees,
                            filter = page.filter,
                            maxDimensionPx = quality.longSidePx,
                            preferRgb565 = quality.preferRgb565 && !searchablePdf,
                            adjustments = pageAdjustments(page),
                        ) ?: throw IOException(
                            localizedError(
                                context,
                                language,
                                R.string.error_read_page_image_failed,
                                index + 1,
                            ),
                        )

                        try {
                            if (isCancelled()) {
                                throw CancellationException("PDF export cancelled")
                            }

                            val ocrLines = if (searchablePdf) {
                                runBlocking {
                                    runCatching { OcrEngine.extractBitmapLines(bitmap) }.getOrDefault(emptyList())
                                }
                            } else {
                                emptyList()
                            }
                            if (isCancelled()) {
                                throw CancellationException("PDF export cancelled")
                            }

                            val (pageWidth, pageHeight) = resolvePaperDimensions(
                                paperSize = paperSize,
                                quality = quality,
                                bitmapWidth = bitmap.width,
                                bitmapHeight = bitmap.height,
                                layoutMode = PdfLayoutMode.STANDARD,
                            )

                            val pageInfo = PdfDocument.PageInfo.Builder(
                                pageWidth,
                                pageHeight,
                                index + 1,
                            ).create()
                            val pdfPage = pdfDocument.startPage(pageInfo)
                            pdfPage.canvas.drawColor(Color.WHITE)

                            val effectiveMargin = if (paperSize == PdfPaperSize.FIT_IMAGE) 0 else quality.marginPx
                            val fit = calculateFitRect(
                                srcWidth = bitmap.width,
                                srcHeight = bitmap.height,
                                dstWidth = pageWidth,
                                dstHeight = pageHeight,
                                margin = effectiveMargin,
                            )
                            val dstRect = Rect(fit[0], fit[1], fit[2], fit[3])
                            if (ocrLines.isNotEmpty()) {
                                drawSearchableTextLayer(
                                    canvas = pdfPage.canvas,
                                    lines = ocrLines,
                                    srcWidth = bitmap.width,
                                    srcHeight = bitmap.height,
                                    dstRect = dstRect,
                                )
                            }
                            pdfPage.canvas.drawBitmap(bitmap, null, dstRect, drawPaint)
                            if (cleanWatermark.isNotEmpty()) {
                                drawWatermarkOnCanvas(
                                    canvas = pdfPage.canvas,
                                    pageWidth = pageWidth,
                                    pageHeight = pageHeight,
                                    text = cleanWatermark,
                                )
                            }
                            if (pageNumberOptions.enabled) {
                                drawPageNumberOnCanvas(
                                    canvas = pdfPage.canvas,
                                    pageWidth = pageWidth,
                                    pageHeight = pageHeight,
                                    pageNumber = index + 1,
                                    totalPages = pages.size,
                                    options = pageNumberOptions,
                                )
                            }
                            pdfDocument.finishPage(pdfPage)
                        } finally {
                            if (!bitmap.isRecycled) {
                                bitmap.recycle()
                            }
                        }
                    }
                }

                PdfLayoutMode.ID_CARD -> {
                    val (pageWidth, pageHeight) = resolvePaperDimensions(
                        paperSize = paperSize,
                        quality = quality,
                        bitmapWidth = quality.shortSidePx,
                        bitmapHeight = quality.longSidePx,
                        layoutMode = PdfLayoutMode.ID_CARD,
                    )
                    val gapPx = (quality.marginPx * 1.5f).roundToInt().coerceAtLeast(24)
                    val (topSlot, bottomSlot) = calculateIdCardSlotRects(
                        pageWidth = pageWidth,
                        pageHeight = pageHeight,
                        margin = quality.marginPx,
                        gap = gapPx,
                    )
                    val slots = arrayOf(topSlot, bottomSlot)
                    val slotMaxDim = max(topSlot[2] - topSlot[0], topSlot[3] - topSlot[1])

                    var inputPageIndex = 0
                    val chunks = pages.chunked(2)
                    chunks.forEachIndexed { sheetIndex, chunk ->
                        val decodedBitmaps = ArrayList<Bitmap>(chunk.size)
                        val decodedOcrLines = ArrayList<List<OcrTextLine>>(chunk.size)
                        try {
                            for (page in chunk) {
                                if (isCancelled()) {
                                    throw CancellationException("PDF export cancelled")
                                }
                                val pageNumber = inputPageIndex + 1
                                onPageProgress(pageNumber, pages.size)
                                val bitmap = decodeTransformedBitmap(
                                    context = context,
                                    uri = page.uri,
                                    rotationDegrees = page.rotationDegrees,
                                    filter = page.filter,
                                    maxDimensionPx = slotMaxDim,
                                    preferRgb565 = quality.preferRgb565 && !searchablePdf,
                                    adjustments = pageAdjustments(page),
                                ) ?: throw IOException(
                                    localizedError(
                                        context,
                                        language,
                                        R.string.error_read_page_image_failed,
                                        pageNumber,
                                    ),
                                )
                                decodedBitmaps.add(bitmap)
                                val lines = if (searchablePdf) {
                                    runBlocking {
                                        runCatching { OcrEngine.extractBitmapLines(bitmap) }.getOrDefault(emptyList())
                                    }
                                } else {
                                    emptyList()
                                }
                                decodedOcrLines.add(lines)
                                inputPageIndex++
                            }

                            if (isCancelled()) {
                                throw CancellationException("PDF export cancelled")
                            }

                            val pageInfo = PdfDocument.PageInfo.Builder(
                                pageWidth,
                                pageHeight,
                                sheetIndex + 1,
                            ).create()
                            val pdfPage = pdfDocument.startPage(pageInfo)
                            pdfPage.canvas.drawColor(Color.WHITE)

                            decodedBitmaps.forEachIndexed { slotIndex, bitmap ->
                                val slot = slots[slotIndex]
                                val slotWidth = slot[2] - slot[0]
                                val slotHeight = slot[3] - slot[1]
                                val fit = calculateFitRect(
                                    srcWidth = bitmap.width,
                                    srcHeight = bitmap.height,
                                    dstWidth = slotWidth,
                                    dstHeight = slotHeight,
                                    margin = 0,
                                )
                                val dstRect = Rect(
                                    slot[0] + fit[0],
                                    slot[1] + fit[1],
                                    slot[0] + fit[2],
                                    slot[1] + fit[3],
                                )
                                val lines = decodedOcrLines.getOrElse(slotIndex) { emptyList() }
                                if (lines.isNotEmpty()) {
                                    drawSearchableTextLayer(
                                        canvas = pdfPage.canvas,
                                        lines = lines,
                                        srcWidth = bitmap.width,
                                        srcHeight = bitmap.height,
                                        dstRect = dstRect,
                                    )
                                }
                                pdfPage.canvas.drawBitmap(bitmap, null, dstRect, drawPaint)
                            }

                            if (cleanWatermark.isNotEmpty()) {
                                drawWatermarkOnCanvas(
                                    canvas = pdfPage.canvas,
                                    pageWidth = pageWidth,
                                    pageHeight = pageHeight,
                                    text = cleanWatermark,
                                )
                            }
                            if (pageNumberOptions.enabled) {
                                drawPageNumberOnCanvas(
                                    canvas = pdfPage.canvas,
                                    pageWidth = pageWidth,
                                    pageHeight = pageHeight,
                                    pageNumber = sheetIndex + 1,
                                    totalPages = chunks.size,
                                    options = pageNumberOptions,
                                )
                            }
                            pdfDocument.finishPage(pdfPage)
                        } finally {
                            for (bitmap in decodedBitmaps) {
                                if (!bitmap.isRecycled) {
                                    bitmap.recycle()
                                }
                            }
                        }
                    }
                }
            }

            if (isCancelled()) {
                throw CancellationException("PDF export cancelled")
            }

            pdfDocument.writeTo(outputStream)
            outputStream.flush()
        } finally {
            pdfDocument.close()
        }
    }

    @PublishedApi
    internal class PdfRendererHandle(
        val renderer: PdfRenderer,
        private val pfd: ParcelFileDescriptor,
        private val tempFile: File?,
    ) {
        fun closeQuietly() {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
            tempFile?.let { file -> runCatching { file.delete() } }
        }
    }

    @PublishedApi
    internal fun openPdfRendererHandle(context: Context, pdfUri: Uri): PdfRendererHandle {
        var tempFile: File? = null
        var activePfd: ParcelFileDescriptor? = null
        try {
            val directPfd = try {
                openPdfFileDescriptor(context, pdfUri)
            } catch (_: IOException) {
                null
            }

            if (directPfd != null) {
                activePfd = directPfd
                try {
                    return PdfRendererHandle(PdfRenderer(directPfd), directPfd, null)
                } catch (e: IOException) {
                    runCatching { directPfd.close() }
                    activePfd = null
                    val copied = copyUriToTempPdf(context, pdfUri) ?: throw e
                    tempFile = copied
                    val fallbackPfd = ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)
                    activePfd = fallbackPfd
                    return PdfRendererHandle(PdfRenderer(fallbackPfd), fallbackPfd, copied)
                }
            } else {
                val copied = copyUriToTempPdf(context, pdfUri)
                    ?: throw IOException(
                        localizedError(
                            context,
                            AppPreferences.getLanguage(context),
                            R.string.error_pdf_unreadable,
                        ),
                    )
                tempFile = copied
                val fallbackPfd = ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)
                activePfd = fallbackPfd
                return PdfRendererHandle(PdfRenderer(fallbackPfd), fallbackPfd, copied)
            }
        } catch (t: Throwable) {
            runCatching { activePfd?.close() }
            tempFile?.let { file -> runCatching { file.delete() } }
            throw t
        }
    }

    inline fun <T> withPdfRenderer(
        context: Context,
        pdfUri: Uri,
        block: (PdfRenderer) -> T,
    ): T {
        val handle = openPdfRendererHandle(context, pdfUri)
        return try {
            block(handle.renderer)
        } finally {
            handle.closeQuietly()
        }
    }

    internal fun renderPdfPageToBitmap(
        page: PdfRenderer.Page,
        maxDimensionPx: Int,
        renderMode: Int = PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
    ): Bitmap {
        val (renderWidth, renderHeight) = calculatePdfRenderSize(
            pageWidthPt = page.width,
            pageHeightPt = page.height,
            maxDimensionPx = maxDimensionPx,
        )
        val bitmap = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
        return try {
            Canvas(bitmap).drawColor(Color.WHITE)
            page.render(bitmap, null, null, renderMode)
            bitmap
        } catch (t: Throwable) {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
            throw t
        }
    }

    fun writeWatermarkedPdfFromPdf(
        context: Context,
        sourcePdfUri: Uri,
        outputStream: OutputStream,
        watermarkText: String,
        quality: PdfQuality = PdfQuality.STANDARD,
        language: AppLanguage = AppLanguage.ID,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): Int {
        val cleanWatermark = sanitizeWatermarkText(watermarkText)
        return withPdfRenderer(context, sourcePdfUri) { renderer ->
            val totalPages = renderer.pageCount
            if (totalPages <= 0) {
                throw IOException(localizedError(context, language, R.string.error_pdf_empty_pages))
            }

            val pdfDocument = PdfDocument()
            val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
            try {
                for (pageIndex in 0 until totalPages) {
                    if (isCancelled()) {
                        throw CancellationException("PDF watermark cancelled")
                    }
                    onPageProgress(pageIndex + 1, totalPages)

                    val bitmap = renderer.openPage(pageIndex).use { page ->
                        renderPdfPageToBitmap(
                            page = page,
                            maxDimensionPx = quality.longSidePx,
                            renderMode = PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                        )
                    }

                    try {
                        if (isCancelled()) {
                            throw CancellationException("PDF watermark cancelled")
                        }
                        val pageWidth = bitmap.width
                        val pageHeight = bitmap.height
                        val pageInfo = PdfDocument.PageInfo.Builder(
                            pageWidth,
                            pageHeight,
                            pageIndex + 1,
                        ).create()
                        val pdfPage = pdfDocument.startPage(pageInfo)
                        pdfPage.canvas.drawColor(Color.WHITE)
                        pdfPage.canvas.drawBitmap(bitmap, 0f, 0f, drawPaint)
                        if (cleanWatermark.isNotEmpty()) {
                            drawWatermarkOnCanvas(
                                canvas = pdfPage.canvas,
                                pageWidth = pageWidth,
                                pageHeight = pageHeight,
                                text = cleanWatermark,
                            )
                        }
                        pdfDocument.finishPage(pdfPage)
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                }

                if (isCancelled()) {
                    throw CancellationException("PDF watermark cancelled")
                }

                pdfDocument.writeTo(outputStream)
                outputStream.flush()
                totalPages
            } finally {
                pdfDocument.close()
            }
        }
    }

    fun renderPdfPagesAsJpeg(
        context: Context,
        sourcePdfUri: Uri,
        maxDimensionPx: Int = 2048,
        jpegQuality: Int = 92,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
        onWritePage: (pageIndex: Int, totalPages: Int, writeTo: (OutputStream) -> Unit) -> Unit,
    ): Int {
        val clampedQuality = jpegQuality.coerceIn(1, 100)
        return withPdfRenderer(context, sourcePdfUri) { renderer ->
            val totalPages = renderer.pageCount
            if (totalPages <= 0) return@withPdfRenderer 0

            var writtenCount = 0
            for (pageIndex in 0 until totalPages) {
                if (isCancelled()) {
                    throw CancellationException("PDF to images cancelled")
                }
                onPageProgress(pageIndex + 1, totalPages)

                val bitmap = renderer.openPage(pageIndex).use { page ->
                    renderPdfPageToBitmap(
                        page = page,
                        maxDimensionPx = maxDimensionPx,
                        renderMode = PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                    )
                }

                try {
                    if (isCancelled()) {
                        throw CancellationException("PDF to images cancelled")
                    }
                    onWritePage(pageIndex, totalPages) { outputStream ->
                        val compressed = bitmap.compress(
                            Bitmap.CompressFormat.JPEG,
                            clampedQuality,
                            outputStream,
                        )
                        if (!compressed) {
                            throw IOException(
                                localizedError(
                                    context,
                                    AppPreferences.getLanguage(context),
                                    R.string.error_encode_pdf_page_jpeg_failed,
                                    pageIndex + 1,
                                ),
                            )
                        }
                        outputStream.flush()
                    }
                    writtenCount++
                } finally {
                    if (!bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            }
            writtenCount
        }
    }

    fun writePageAsJpegToStream(
        context: Context,
        page: ScannedPage,
        outputStream: OutputStream,
        maxDimensionPx: Int = 2048,
        jpegQuality: Int = 92,
        adjustments: PageAdjustments = PageAdjustments.DEFAULT,
    ): Boolean {
        val bitmap = decodeTransformedBitmap(
            context = context,
            uri = page.uri,
            rotationDegrees = page.rotationDegrees,
            filter = page.filter,
            maxDimensionPx = maxDimensionPx,
            preferRgb565 = false,
            adjustments = adjustments,
        ) ?: return false

        return try {
            val clampedQuality = jpegQuality.coerceIn(1, 100)
            val compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, clampedQuality, outputStream)
            if (compressed) {
                outputStream.flush()
            }
            compressed
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    // 12-bit fixed-point reciprocal table for fast (channel * 255 / localBg) without division.
    private val INV_BG_FIXED_12: IntArray = IntArray(256) { bg ->
        if (bg <= 0) 255 shl 12 else (255 shl 12) / bg
    }

    private val DOCUMENT_CONTRAST_LUT: IntArray = buildStretchGammaLut(
        blackPoint = 36f,
        whitePoint = 232f,
        gamma = 1.25f,
    )

    private val BLACK_AND_WHITE_LUT: IntArray = buildSmoothThresholdLut(
        blackPoint = 128f,
        whitePoint = 212f,
    )

    private val COLOR_ENHANCE_LUT: IntArray = buildStretchGammaLut(
        blackPoint = 20f,
        whitePoint = 236f,
        gamma = 1.12f,
    )

    private fun buildStretchGammaLut(
        blackPoint: Float,
        whitePoint: Float,
        gamma: Float,
    ): IntArray {
        val span = (whitePoint - blackPoint).coerceAtLeast(1f)
        return IntArray(256) { v ->
            val t = ((v - blackPoint) / span).coerceIn(0f, 1f)
            (t.pow(gamma) * 255f).roundToInt().coerceIn(0, 255)
        }
    }

    private fun buildSmoothThresholdLut(
        blackPoint: Float,
        whitePoint: Float,
    ): IntArray {
        val span = (whitePoint - blackPoint).coerceAtLeast(1f)
        return IntArray(256) { v ->
            val t = ((v - blackPoint) / span).coerceIn(0f, 1f)
            val smooth = t * t * (3f - 2f * t)
            (smooth * 255f).roundToInt().coerceIn(0, 255)
        }
    }

    /**
     * Pure-Kotlin Fast Background Division for document filters:
     * 1. Estimates a ~1/16-scale (16..96px longest side) local paper illumination map using
     *    robust bright-sample pooling, morphological dilation, and two-pass separable box blur.
     * 2. Bilinearly upscales the map on-the-fly per scanline (avoiding extra full-size bitmaps)
     *    and divides each pixel by its local paper background with filter-specific tone mapping.
     */
    private fun applyLocalDocumentFilter(bitmap: Bitmap, filter: PageFilter) {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val longest = max(width, height)
        val targetBgLong = (longest / 16).coerceIn(16, 96).coerceAtMost(longest)
        val bgScale = targetBgLong.toFloat() / longest.toFloat()
        val bgW = (width * bgScale).roundToInt().coerceIn(1, width)
        val bgH = (height * bgScale).roundToInt().coerceIn(1, height)

        val xIdx0 = IntArray(width)
        val xIdx1 = IntArray(width)
        val xFrac = IntArray(width)
        for (x in 0 until width) {
            val fxFloat = ((x + 0.5f) * bgW / width - 0.5f).coerceIn(0f, (bgW - 1).toFloat())
            val i0 = fxFloat.toInt()
            xIdx0[x] = i0
            xIdx1[x] = (i0 + 1).coerceAtMost(bgW - 1)
            xFrac[x] = ((fxFloat - i0) * 256f).roundToInt().coerceIn(0, 256)
        }

        if (filter == PageFilter.COLOR_ENHANCE) {
            applyLocalColorEnhance(pixels, width, height, bgW, bgH, xIdx0, xIdx1, xFrac)
        } else {
            val lut = if (filter == PageFilter.BLACK_AND_WHITE) {
                BLACK_AND_WHITE_LUT
            } else {
                DOCUMENT_CONTRAST_LUT
            }
            applyLocalGrayscaleDocument(pixels, width, height, bgW, bgH, xIdx0, xIdx1, xFrac, lut)
        }

        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    }

    private fun applyToneAdjustmentLut(bitmap: Bitmap, lut: IntArray) {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = p and (0xFF shl 24)
            val r = lut[(p shr 16) and 0xFF]
            val g = lut[(p shr 8) and 0xFF]
            val b = lut[p and 0xFF]
            pixels[i] = a or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
    }

    private fun applyLocalGrayscaleDocument(
        pixels: IntArray,
        width: Int,
        height: Int,
        bgW: Int,
        bgH: Int,
        xIdx0: IntArray,
        xIdx1: IntArray,
        xFrac: IntArray,
        lut: IntArray,
    ) {
        val bgSize = bgW * bgH
        val bg = IntArray(bgSize)
        val scratch = IntArray(bgSize)

        for (by in 0 until bgH) {
            val yStart = by * height / bgH
            val yEnd = ((by + 1) * height / bgH).coerceAtLeast(yStart + 1)
            val stepY = max(1, (yEnd - yStart) / 4)
            val bgRow = by * bgW
            for (bx in 0 until bgW) {
                val xStart = bx * width / bgW
                val xEnd = ((bx + 1) * width / bgW).coerceAtLeast(xStart + 1)
                val stepX = max(1, (xEnd - xStart) / 4)

                var max1 = 0
                var max2 = 0
                var count = 0
                var y = yStart
                while (y < yEnd) {
                    val rowOffset = y * width
                    var x = xStart
                    while (x < xEnd) {
                        val p = pixels[rowOffset + x]
                        val r = (p shr 16) and 0xFF
                        val g = (p shr 8) and 0xFF
                        val b = p and 0xFF
                        val lum = (77 * r + 150 * g + 29 * b) shr 8
                        if (lum >= max1) {
                            max2 = max1
                            max1 = lum
                        } else if (lum > max2) {
                            max2 = lum
                        }
                        count++
                        x += stepX
                    }
                    y += stepY
                }
                bg[bgRow + bx] = if (count >= 4) max2 else max1
            }
        }

        smoothBackgroundChannel(bg, scratch, bgW, bgH)

        val rowBg = IntArray(bgW)
        val invBg = INV_BG_FIXED_12
        for (y in 0 until height) {
            val fyFloat = ((y + 0.5f) * bgH / height - 0.5f).coerceIn(0f, (bgH - 1).toFloat())
            val y0 = fyFloat.toInt()
            val y1 = (y0 + 1).coerceAtMost(bgH - 1)
            val fy = ((fyFloat - y0) * 256f).roundToInt().coerceIn(0, 256)
            val invFy = 256 - fy
            val bgRow0 = y0 * bgW
            val bgRow1 = y1 * bgW
            for (bx in 0 until bgW) {
                rowBg[bx] = (bg[bgRow0 + bx] * invFy + bg[bgRow1 + bx] * fy + 128) shr 8
            }

            val rowOffset = y * width
            for (x in 0 until width) {
                val fx = xFrac[x]
                val localBg = (rowBg[xIdx0[x]] * (256 - fx) + rowBg[xIdx1[x]] * fx + 128) shr 8
                val p = pixels[rowOffset + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = (77 * r + 150 * g + 29 * b) shr 8
                val norm = ((lum * invBg[localBg] + 2048) shr 12).coerceAtMost(255)
                val out = lut[norm]
                pixels[rowOffset + x] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
            }
        }
    }

    private fun applyLocalColorEnhance(
        pixels: IntArray,
        width: Int,
        height: Int,
        bgW: Int,
        bgH: Int,
        xIdx0: IntArray,
        xIdx1: IntArray,
        xFrac: IntArray,
    ) {
        val bgSize = bgW * bgH
        val bgR = IntArray(bgSize)
        val bgG = IntArray(bgSize)
        val bgB = IntArray(bgSize)
        val scratch = IntArray(bgSize)

        for (by in 0 until bgH) {
            val yStart = by * height / bgH
            val yEnd = ((by + 1) * height / bgH).coerceAtLeast(yStart + 1)
            val stepY = max(1, (yEnd - yStart) / 4)
            val bgRow = by * bgW
            for (bx in 0 until bgW) {
                val xStart = bx * width / bgW
                val xEnd = ((bx + 1) * width / bgW).coerceAtLeast(xStart + 1)
                val stepX = max(1, (xEnd - xStart) / 4)

                var maxR1 = 0
                var maxR2 = 0
                var maxG1 = 0
                var maxG2 = 0
                var maxB1 = 0
                var maxB2 = 0
                var count = 0
                var y = yStart
                while (y < yEnd) {
                    val rowOffset = y * width
                    var x = xStart
                    while (x < xEnd) {
                        val p = pixels[rowOffset + x]
                        val r = (p shr 16) and 0xFF
                        val g = (p shr 8) and 0xFF
                        val b = p and 0xFF

                        if (r >= maxR1) {
                            maxR2 = maxR1
                            maxR1 = r
                        } else if (r > maxR2) {
                            maxR2 = r
                        }
                        if (g >= maxG1) {
                            maxG2 = maxG1
                            maxG1 = g
                        } else if (g > maxG2) {
                            maxG2 = g
                        }
                        if (b >= maxB1) {
                            maxB2 = maxB1
                            maxB1 = b
                        } else if (b > maxB2) {
                            maxB2 = b
                        }

                        count++
                        x += stepX
                    }
                    y += stepY
                }
                val idx = bgRow + bx
                if (count >= 4) {
                    bgR[idx] = maxR2
                    bgG[idx] = maxG2
                    bgB[idx] = maxB2
                } else {
                    bgR[idx] = maxR1
                    bgG[idx] = maxG1
                    bgB[idx] = maxB1
                }
            }
        }

        smoothBackgroundChannel(bgR, scratch, bgW, bgH)
        smoothBackgroundChannel(bgG, scratch, bgW, bgH)
        smoothBackgroundChannel(bgB, scratch, bgW, bgH)

        val rowBgR = IntArray(bgW)
        val rowBgG = IntArray(bgW)
        val rowBgB = IntArray(bgW)
        val lut = COLOR_ENHANCE_LUT
        val invBg = INV_BG_FIXED_12

        for (y in 0 until height) {
            val fyFloat = ((y + 0.5f) * bgH / height - 0.5f).coerceIn(0f, (bgH - 1).toFloat())
            val y0 = fyFloat.toInt()
            val y1 = (y0 + 1).coerceAtMost(bgH - 1)
            val fy = ((fyFloat - y0) * 256f).roundToInt().coerceIn(0, 256)
            val invFy = 256 - fy
            val bgRow0 = y0 * bgW
            val bgRow1 = y1 * bgW
            for (bx in 0 until bgW) {
                rowBgR[bx] = (bgR[bgRow0 + bx] * invFy + bgR[bgRow1 + bx] * fy + 128) shr 8
                rowBgG[bx] = (bgG[bgRow0 + bx] * invFy + bgG[bgRow1 + bx] * fy + 128) shr 8
                rowBgB[bx] = (bgB[bgRow0 + bx] * invFy + bgB[bgRow1 + bx] * fy + 128) shr 8
            }

            val rowOffset = y * width
            for (x in 0 until width) {
                val i0 = xIdx0[x]
                val i1 = xIdx1[x]
                val fx = xFrac[x]
                val invFx = 256 - fx
                val localR = (rowBgR[i0] * invFx + rowBgR[i1] * fx + 128) shr 8
                val localG = (rowBgG[i0] * invFx + rowBgG[i1] * fx + 128) shr 8
                val localB = (rowBgB[i0] * invFx + rowBgB[i1] * fx + 128) shr 8

                val p = pixels[rowOffset + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF

                val sr = lut[((r * invBg[localR] + 2048) shr 12).coerceAtMost(255)]
                val sg = lut[((g * invBg[localG] + 2048) shr 12).coerceAtMost(255)]
                val sb = lut[((b * invBg[localB] + 2048) shr 12).coerceAtMost(255)]

                val luma = (77 * sr + 150 * sg + 29 * sb) shr 8
                val outR = (luma + (((sr - luma) * 302) shr 8)).coerceIn(0, 255)
                val outG = (luma + (((sg - luma) * 302) shr 8)).coerceIn(0, 255)
                val outB = (luma + (((sb - luma) * 302) shr 8)).coerceIn(0, 255)

                pixels[rowOffset + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
    }

    private fun smoothBackgroundChannel(
        channel: IntArray,
        scratch: IntArray,
        width: Int,
        height: Int,
    ) {
        maxFilterSeparable(channel, scratch, width, height, radius = 1)
        boxBlurSeparable(channel, scratch, width, height, radius = 2)
        boxBlurSeparable(channel, scratch, width, height, radius = 2)

        val highBg = percentileFromChannel(channel, 0.90f)
        val minBg = (highBg * 0.35f).roundToInt().coerceIn(32, 88)
        for (i in channel.indices) {
            channel[i] = channel[i].coerceIn(minBg, 255)
        }
    }

    private fun maxFilterSeparable(
        data: IntArray,
        scratch: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        if (radius <= 0 || width <= 0 || height <= 0) return
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val xStart = (x - radius).coerceAtLeast(0)
                val xEnd = (x + radius).coerceAtMost(width - 1)
                var maxVal = data[rowOffset + xStart]
                for (kx in (xStart + 1)..xEnd) {
                    val v = data[rowOffset + kx]
                    if (v > maxVal) maxVal = v
                }
                scratch[rowOffset + x] = maxVal
            }
        }
        for (y in 0 until height) {
            val yStart = (y - radius).coerceAtLeast(0)
            val yEnd = (y + radius).coerceAtMost(height - 1)
            val dstRowOffset = y * width
            for (x in 0 until width) {
                var maxVal = scratch[yStart * width + x]
                for (ky in (yStart + 1)..yEnd) {
                    val v = scratch[ky * width + x]
                    if (v > maxVal) maxVal = v
                }
                data[dstRowOffset + x] = maxVal
            }
        }
    }

    private fun boxBlurSeparable(
        data: IntArray,
        scratch: IntArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        if (radius <= 0 || width <= 0 || height <= 0) return
        val kernelSize = radius * 2 + 1
        val halfKernel = kernelSize / 2

        for (y in 0 until height) {
            val rowOffset = y * width
            var sum = data[rowOffset] * (radius + 1)
            for (i in 1..radius) {
                sum += data[rowOffset + i.coerceAtMost(width - 1)]
            }
            for (x in 0 until width) {
                scratch[rowOffset + x] = (sum + halfKernel) / kernelSize
                val removeIdx = (x - radius).coerceAtLeast(0)
                val addIdx = (x + radius + 1).coerceAtMost(width - 1)
                sum += data[rowOffset + addIdx] - data[rowOffset + removeIdx]
            }
        }

        for (x in 0 until width) {
            var sum = scratch[x] * (radius + 1)
            for (i in 1..radius) {
                sum += scratch[i.coerceAtMost(height - 1) * width + x]
            }
            for (y in 0 until height) {
                data[y * width + x] = (sum + halfKernel) / kernelSize
                val removeY = (y - radius).coerceAtLeast(0)
                val addY = (y + radius + 1).coerceAtMost(height - 1)
                sum += scratch[addY * width + x] - scratch[removeY * width + x]
            }
        }
    }

    private fun percentileFromChannel(values: IntArray, percentile: Float): Int {
        if (values.isEmpty()) return 255
        val hist = IntArray(256)
        for (v in values) {
            hist[v.coerceIn(0, 255)]++
        }
        val target = ((values.size - 1) * percentile).roundToInt().coerceIn(0, values.size - 1)
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc > target) return i
        }
        return 255
    }

    private fun localizedError(
        context: Context,
        language: AppLanguage,
        @StringRes resId: Int,
        vararg args: Any,
    ): String = AppPreferences.createLocalizedContext(context, language).getString(resId, *args)

    private fun openPdfFileDescriptor(context: Context, pdfUri: Uri): ParcelFileDescriptor? {
        if (pdfUri.scheme == "file") {
            val file = pdfUri.path?.let(::File)?.takeIf { it.isFile }
            if (file != null) {
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
        }
        return context.contentResolver.openFileDescriptor(pdfUri, "r")
    }

    private fun copyUriToTempPdf(context: Context, pdfUri: Uri): File? {
        val input = openUriInputStream(context, pdfUri) ?: return null
        val tempFile = File.createTempFile("lokascan_pdf_", ".pdf", context.cacheDir)
        return try {
            input.use { src ->
                tempFile.outputStream().use { dst ->
                    src.copyTo(dst)
                    dst.flush()
                }
            }
            tempFile
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            throw t
        }
    }

    private fun openUriInputStream(context: Context, uri: Uri): InputStream? {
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

    private fun calculateInSampleSize(width: Int, height: Int, maxDimensionPx: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        while ((longest / (inSampleSize * 2)) >= maxDimensionPx) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun saturationMatrixValues(sat: Float): FloatArray {
        val invSat = 1f - sat
        val r = 0.213f * invSat
        val g = 0.715f * invSat
        val b = 0.072f * invSat
        return floatArrayOf(
            r + sat, g, b, 0f, 0f,
            r, g + sat, b, 0f, 0f,
            r, g, b + sat, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    private fun contrastMatrixValues(scale: Float, brightnessOffset: Float): FloatArray =
        floatArrayOf(
            scale, 0f, 0f, 0f, brightnessOffset,
            0f, scale, 0f, 0f, brightnessOffset,
            0f, 0f, scale, 0f, brightnessOffset,
            0f, 0f, 0f, 1f, 0f,
        )

    private fun rgbScaleMatrixValues(red: Float, green: Float, blue: Float): FloatArray =
        floatArrayOf(
            red, 0f, 0f, 0f, 0f,
            0f, green, 0f, 0f, 0f,
            0f, 0f, blue, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )

    private fun concatColorMatrices(post: FloatArray, base: FloatArray): FloatArray {
        val result = FloatArray(20)
        for (row in 0 until 4) {
            val rowOffset = row * 5
            for (col in 0 until 4) {
                result[rowOffset + col] =
                    post[rowOffset + 0] * base[0 + col] +
                    post[rowOffset + 1] * base[5 + col] +
                    post[rowOffset + 2] * base[10 + col] +
                    post[rowOffset + 3] * base[15 + col]
            }
            result[rowOffset + 4] =
                post[rowOffset + 0] * base[4] +
                post[rowOffset + 1] * base[9] +
                post[rowOffset + 2] * base[14] +
                post[rowOffset + 3] * base[19] +
                post[rowOffset + 4]
        }
        return result
    }
}
