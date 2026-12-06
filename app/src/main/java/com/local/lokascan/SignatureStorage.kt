package com.local.lokascan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import java.io.File
import java.io.FileOutputStream

enum class SignatureInkColor(val key: String, val argb: Int) {
    BLACK("black", 0xFF121826.toInt()),
    BLUE("blue", 0xFF164AA8.toInt());

    companion object {
        fun fromKey(key: String?): SignatureInkColor =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: BLACK
    }
}

object SignatureStorage {
    private const val SIGNATURE_FILE_NAME = "lokascan_signature.png"
    private const val SIGNATURE_TEMP_FILE_NAME = "lokascan_signature.png.tmp"
    private const val TRIM_PADDING_PX = 16

    private fun signatureFile(context: Context): File =
        File(context.filesDir, SIGNATURE_FILE_NAME)

    fun hasSavedSignature(context: Context): Boolean {
        val file = signatureFile(context)
        return file.isFile && file.length() > 0L
    }

    fun loadSignatureBitmap(context: Context): Bitmap? {
        val file = signatureFile(context)
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    fun saveSignatureBitmap(context: Context, bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
        val dir = context.filesDir
        if (!dir.exists() && !dir.mkdirs()) return false
        val targetFile = File(dir, SIGNATURE_FILE_NAME)
        val tempFile = File(dir, SIGNATURE_TEMP_FILE_NAME)
        return try {
            val written = FileOutputStream(tempFile).use { out ->
                val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                if (ok) {
                    out.flush()
                }
                ok
            }
            if (!written || tempFile.length() <= 0L) {
                runCatching { tempFile.delete() }
                return false
            }
            val renamed = tempFile.renameTo(targetFile) || run {
                runCatching { targetFile.delete() }
                tempFile.renameTo(targetFile)
            }
            if (!renamed) {
                runCatching { tempFile.delete() }
            }
            renamed
        } catch (_: Throwable) {
            runCatching { tempFile.delete() }
            false
        }
    }

    fun deleteSavedSignature(context: Context) {
        runCatching { signatureFile(context).delete() }
        runCatching { File(context.filesDir, SIGNATURE_TEMP_FILE_NAME).delete() }
    }

    fun renderStrokesToBitmap(
        strokes: List<List<Pair<Float, Float>>>,
        widthPx: Int = 900,
        heightPx: Int = 360,
        strokeColor: Int = Color.rgb(18, 24, 38),
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0) return null
        val sanitizedStrokes = strokes.mapNotNull { stroke ->
            val valid = stroke.mapNotNull { (x, y) ->
                if (!x.isFinite() || !y.isFinite()) {
                    null
                } else {
                    (x.coerceIn(0f, 1f) * (widthPx - 1)) to (y.coerceIn(0f, 1f) * (heightPx - 1))
                }
            }
            valid.takeIf { it.isNotEmpty() }
        }
        if (sanitizedStrokes.isEmpty()) return null

        val fullBitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        var keepFullBitmap = false
        try {
            val canvas = Canvas(fullBitmap)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                color = strokeColor
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                strokeWidth = (minOf(widthPx, heightPx) * 0.024f).coerceIn(4f, 16f)
            }

            val path = Path()
            for (points in sanitizedStrokes) {
                when (points.size) {
                    1 -> canvas.drawPoint(points[0].first, points[0].second, strokePaint)
                    2 -> {
                        path.reset()
                        path.moveTo(points[0].first, points[0].second)
                        path.lineTo(points[1].first, points[1].second)
                        canvas.drawPath(path, strokePaint)
                    }
                    else -> {
                        path.reset()
                        path.moveTo(points[0].first, points[0].second)
                        for (i in 1 until points.size) {
                            val prev = points[i - 1]
                            val curr = points[i]
                            val midX = (prev.first + curr.first) * 0.5f
                            val midY = (prev.second + curr.second) * 0.5f
                            path.quadTo(prev.first, prev.second, midX, midY)
                        }
                        val last = points.last()
                        path.lineTo(last.first, last.second)
                        canvas.drawPath(path, strokePaint)
                    }
                }
            }

            val pixels = IntArray(widthPx * heightPx)
            fullBitmap.getPixels(pixels, 0, widthPx, 0, 0, widthPx, heightPx)

            var minX = widthPx
            var minY = heightPx
            var maxX = -1
            var maxY = -1
            for (y in 0 until heightPx) {
                val rowOffset = y * widthPx
                for (x in 0 until widthPx) {
                    if ((pixels[rowOffset + x] ushr 24) != 0) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < minX || maxY < minY) return null

            val left = (minX - TRIM_PADDING_PX).coerceAtLeast(0)
            val top = (minY - TRIM_PADDING_PX).coerceAtLeast(0)
            val right = (maxX + TRIM_PADDING_PX).coerceAtMost(widthPx - 1)
            val bottom = (maxY + TRIM_PADDING_PX).coerceAtMost(heightPx - 1)
            val cropWidth = (right - left + 1).coerceAtLeast(1)
            val cropHeight = (bottom - top + 1).coerceAtLeast(1)

            return if (left == 0 && top == 0 && cropWidth == widthPx && cropHeight == heightPx) {
                keepFullBitmap = true
                fullBitmap
            } else {
                Bitmap.createBitmap(fullBitmap, left, top, cropWidth, cropHeight)
            }
        } finally {
            if (!keepFullBitmap && !fullBitmap.isRecycled) {
                fullBitmap.recycle()
            }
        }
    }
}
