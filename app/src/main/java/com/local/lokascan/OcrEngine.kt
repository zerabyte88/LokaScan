package com.local.lokascan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import androidx.compose.runtime.Immutable
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

@Immutable
data class OcrTextLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

object OcrEngine {
    private const val OCR_MAX_DIMENSION_PX = 2048

    // Lazily initialized bundled Latin recognizer; operates 100% offline.
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        recognizeRaw(InputImage.fromBitmap(bitmap, 0)).text.trim()
    }

    suspend fun extractBitmapLines(bitmap: Bitmap): List<OcrTextLine> = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val visionText = recognizeRaw(InputImage.fromBitmap(bitmap, 0))
        buildList {
            for (block in visionText.textBlocks) {
                for (line in block.lines) {
                    val clean = line.text.trim()
                    val box = line.boundingBox
                    if (clean.isNotEmpty() && box != null && box.width() > 0 && box.height() > 0) {
                        add(
                            OcrTextLine(
                                text = clean,
                                left = box.left,
                                top = box.top,
                                right = box.right,
                                bottom = box.bottom,
                            ),
                        )
                    }
                }
            }
        }
    }

    suspend fun extractText(context: Context, imageUri: Uri): String = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val image = InputImage.fromFilePath(context, imageUri)
        recognize(image)
    }

    suspend fun extractFromImageUris(
        context: Context,
        uris: List<Uri>,
        language: AppLanguage = AppLanguage.ID,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
    ): String = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext ""
        val total = uris.size
        val pageTexts = uris.mapIndexed { index, uri ->
            coroutineContext.ensureActive()
            onPageProgress(index + 1, total)
            extractText(context, uri)
        }
        formatOcrPages(pageTexts, language)
    }

    suspend fun extractFromPdfUri(
        context: Context,
        pdfUri: Uri,
        language: AppLanguage = AppLanguage.ID,
        onPageProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
    ): String = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        PageImageProcessor.withPdfRenderer(context, pdfUri) { renderer ->
            val total = renderer.pageCount
            if (total <= 0) return@withPdfRenderer ""
            val pageTexts = ArrayList<String>(total)
            for (index in 0 until total) {
                coroutineContext.ensureActive()
                onPageProgress(index + 1, total)
                val bitmap = renderer.openPage(index).use { page ->
                    PageImageProcessor.renderPdfPageToBitmap(
                        page = page,
                        maxDimensionPx = OCR_MAX_DIMENSION_PX,
                        renderMode = PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                    )
                }
                try {
                    coroutineContext.ensureActive()
                    pageTexts.add(extractBitmap(bitmap))
                } finally {
                    if (!bitmap.isRecycled) {
                        bitmap.recycle()
                    }
                }
            }
            formatOcrPages(pageTexts, language)
        }
    }

    private suspend fun recognize(image: InputImage): String = recognizeRaw(image).text.trim()

    private suspend fun recognizeRaw(image: InputImage): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (cont.isActive) {
                    cont.resume(visionText)
                }
            }
            .addOnFailureListener { error ->
                if (cont.isActive) {
                    cont.resumeWithException(error)
                }
            }
            .addOnCanceledListener {
                if (cont.isActive) {
                    cont.cancel()
                }
            }
    }
}
