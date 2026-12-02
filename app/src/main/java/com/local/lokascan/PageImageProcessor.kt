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
import android.graphics.pdf.PdfDocument
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class PdfQuality(
    val shortSidePx: Int,
    val longSidePx: Int,
    val marginPx: Int,
    val preferRgb565: Boolean,
) {
    STANDARD(shortSidePx = 1240, longSidePx = 1754, marginPx = 36, preferRgb565 = false),
    COMPACT(shortSidePx = 827, longSidePx = 1169, marginPx = 24, preferRgb565 = true),
}

object PageImageProcessor {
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

    fun decodeTransformedBitmap(
        context: Context,
        uri: Uri,
        rotationDegrees: Int,
        filter: PageFilter,
        maxDimensionPx: Int,
        preferRgb565: Boolean = false,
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
        val bitmapConfig = if (preferRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(srcWidth, srcHeight, safeMaxDim)
            inPreferredConfig = bitmapConfig
        }

        val decodeStream = openUriInputStream(context, uri) ?: return null
        var current = decodeStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        try {
            val longestEdge = max(current.width, current.height)
            if (longestEdge > safeMaxDim) {
                val scale = safeMaxDim.toFloat() / longestEdge.toFloat()
                val scaledWidth = (current.width * scale).roundToInt().coerceAtLeast(1)
                val scaledHeight = (current.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(current, scaledWidth, scaledHeight, true)
                if (scaled !== current) {
                    current.recycle()
                    current = scaled
                }
            }

            val normalizedRotation = normalizeRotation(rotationDegrees)
            if (normalizedRotation != 0) {
                val matrix = Matrix().apply {
                    postRotate(normalizedRotation.toFloat())
                }
                val rotated = Bitmap.createBitmap(
                    current,
                    0,
                    0,
                    current.width,
                    current.height,
                    matrix,
                    true,
                )
                if (rotated !== current) {
                    current.recycle()
                    current = rotated
                }
            }

            val colorMatrix = buildFilterMatrix(filter)
            if (colorMatrix != null) {
                val filtered = Bitmap.createBitmap(
                    current.width,
                    current.height,
                    bitmapConfig,
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(colorMatrix)
                }
                Canvas(filtered).drawBitmap(current, 0f, 0f, paint)
                current.recycle()
                current = filtered
            }

            return current
        } catch (t: Throwable) {
            if (!current.isRecycled) {
                current.recycle()
            }
            throw t
        }
    }

    fun writePdfToStream(
        context: Context,
        pages: List<ScannedPage>,
        outputStream: OutputStream,
        quality: PdfQuality = PdfQuality.STANDARD,
    ) {
        if (pages.isEmpty()) {
            throw IOException("Tidak ada halaman untuk dibuat PDF")
        }

        val pdfDocument = PdfDocument()
        val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        try {
            pages.forEachIndexed { index, page ->
                val bitmap = decodeTransformedBitmap(
                    context = context,
                    uri = page.uri,
                    rotationDegrees = page.rotationDegrees,
                    filter = page.filter,
                    maxDimensionPx = quality.longSidePx,
                    preferRgb565 = quality.preferRgb565,
                ) ?: throw IOException("Gagal membaca gambar halaman ${index + 1}")

                try {
                    val isLandscape = bitmap.width > bitmap.height
                    val pageWidth = if (isLandscape) quality.longSidePx else quality.shortSidePx
                    val pageHeight = if (isLandscape) quality.shortSidePx else quality.longSidePx

                    val pageInfo = PdfDocument.PageInfo.Builder(
                        pageWidth,
                        pageHeight,
                        index + 1,
                    ).create()
                    val pdfPage = pdfDocument.startPage(pageInfo)
                    pdfPage.canvas.drawColor(Color.WHITE)

                    val fit = calculateFitRect(
                        srcWidth = bitmap.width,
                        srcHeight = bitmap.height,
                        dstWidth = pageWidth,
                        dstHeight = pageHeight,
                        margin = quality.marginPx,
                    )
                    val dstRect = Rect(fit[0], fit[1], fit[2], fit[3])
                    pdfPage.canvas.drawBitmap(bitmap, null, dstRect, drawPaint)
                    pdfDocument.finishPage(pdfPage)
                } finally {
                    if (!bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            }

            pdfDocument.writeTo(outputStream)
            outputStream.flush()
        } finally {
            pdfDocument.close()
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

    private fun buildFilterMatrix(filter: PageFilter): ColorMatrix? =
        filterColorMatrixValues(filter)?.let(::ColorMatrix)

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
