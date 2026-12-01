package com.local.lokascan

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

object OcrEngine {
    private const val OCR_MAX_DIMENSION_PX = 2048

    // Lazily initialized bundled Latin recognizer; operates 100% offline.
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractText(context: Context, imageUri: Uri): String = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val image = InputImage.fromFilePath(context, imageUri)
        recognize(image)
    }

    suspend fun extractPage(context: Context, page: ScannedPage): String = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val normalizedRotation = PageImageProcessor.normalizeRotation(page.rotationDegrees)
        if (normalizedRotation == 0 && page.filter == PageFilter.ORIGINAL) {
            return@withContext extractText(context, page.uri)
        }

        val bitmap = PageImageProcessor.decodeTransformedBitmap(
            context = context,
            uri = page.uri,
            rotationDegrees = normalizedRotation,
            filter = page.filter,
            maxDimensionPx = OCR_MAX_DIMENSION_PX,
        ) ?: return@withContext ""

        try {
            coroutineContext.ensureActive()
            recognize(InputImage.fromBitmap(bitmap, 0))
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    suspend fun extractAllPages(context: Context, pageUris: List<Uri>): String = withContext(Dispatchers.IO) {
        if (pageUris.isEmpty()) return@withContext ""
        val pageTexts = pageUris.map { uri ->
            coroutineContext.ensureActive()
            extractText(context, uri)
        }
        formatOcrPages(pageTexts)
    }

    suspend fun extractAllScannedPages(context: Context, pages: List<ScannedPage>): String =
        withContext(Dispatchers.IO) {
            if (pages.isEmpty()) return@withContext ""
            val pageTexts = pages.map { page ->
                coroutineContext.ensureActive()
                extractPage(context, page)
            }
            formatOcrPages(pageTexts)
        }

    private suspend fun recognize(image: InputImage): String = suspendCancellableCoroutine { cont ->
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                if (cont.isActive) {
                    cont.resume(visionText.text.trim())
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
