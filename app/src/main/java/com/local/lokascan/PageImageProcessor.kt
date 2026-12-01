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

object PageImageProcessor {
    private const val A4_SHORT_SIDE_PX = 1240
    private const val A4_LONG_SIDE_PX = 1754
    private const val PDF_PAGE_MARGIN_PX = 36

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

    fun decodeTransformedBitmap(
        context: Context,
        uri: Uri,
        rotationDegrees: Int,
        filter: PageFilter,
        maxDimensionPx: Int,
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
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(srcWidth, srcHeight, safeMaxDim)
            inPreferredConfig = Bitmap.Config.ARGB_8888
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
                    Bitmap.Config.ARGB_8888,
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
                    maxDimensionPx = A4_LONG_SIDE_PX,
                ) ?: throw IOException("Gagal membaca gambar halaman ${index + 1}")

                try {
                    val isLandscape = bitmap.width > bitmap.height
                    val pageWidth = if (isLandscape) A4_LONG_SIDE_PX else A4_SHORT_SIDE_PX
                    val pageHeight = if (isLandscape) A4_SHORT_SIDE_PX else A4_LONG_SIDE_PX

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
                        margin = PDF_PAGE_MARGIN_PX,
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

    private fun buildFilterMatrix(filter: PageFilter): ColorMatrix? = when (filter) {
        PageFilter.ORIGINAL -> null
        PageFilter.COLOR_ENHANCE -> ColorMatrix().apply {
            setSaturation(1.12f)
            postConcat(contrastMatrix(scale = 1.22f, brightnessOffset = 12f))
        }
        PageFilter.GRAYSCALE -> ColorMatrix().apply {
            setSaturation(0f)
            postConcat(contrastMatrix(scale = 1.08f, brightnessOffset = -4f))
        }
        PageFilter.DOCUMENT_CONTRAST -> ColorMatrix().apply {
            setSaturation(0f)
            postConcat(contrastMatrix(scale = 1.45f, brightnessOffset = -32f))
        }
        PageFilter.BLACK_AND_WHITE -> ColorMatrix().apply {
            setSaturation(0f)
            postConcat(contrastMatrix(scale = 2.4f, brightnessOffset = -145f))
        }
        PageFilter.WARM_PAPER -> contrastMatrix(scale = 1.10f, brightnessOffset = 4f).apply {
            postConcat(rgbScaleMatrix(red = 1.04f, green = 1.0f, blue = 0.92f))
        }
    }

    private fun contrastMatrix(scale: Float, brightnessOffset: Float): ColorMatrix = ColorMatrix(
        floatArrayOf(
            scale, 0f, 0f, 0f, brightnessOffset,
            0f, scale, 0f, 0f, brightnessOffset,
            0f, 0f, scale, 0f, brightnessOffset,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    private fun rgbScaleMatrix(red: Float, green: Float, blue: Float): ColorMatrix = ColorMatrix(
        floatArrayOf(
            red, 0f, 0f, 0f, 0f,
            0f, green, 0f, 0f, 0f,
            0f, 0f, blue, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}
