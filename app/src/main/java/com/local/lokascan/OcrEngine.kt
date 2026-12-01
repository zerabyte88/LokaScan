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
    // Lazily initialized bundled Latin recognizer; operates 100% offline.
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractText(context: Context, imageUri: Uri): String = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val image = InputImage.fromFilePath(context, imageUri)
        recognize(image)
    }

    suspend fun extractAllPages(context: Context, pageUris: List<Uri>): String = withContext(Dispatchers.IO) {
        if (pageUris.isEmpty()) return@withContext ""
        val pageTexts = pageUris.map { uri ->
            coroutineContext.ensureActive()
            extractText(context, uri)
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
