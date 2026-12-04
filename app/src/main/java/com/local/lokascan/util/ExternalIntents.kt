package com.local.lokascan.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.local.lokascan.MIME_PDF
import com.local.lokascan.R

fun copyTextToClipboard(
    context: Context,
    label: String,
    text: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun openDocumentExternally(
    activity: Activity,
    uri: Uri,
    mimeType: String,
    onError: (String) -> Unit,
) {
    val resolvedMime = mimeType.trim().ifBlank { MIME_PDF }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, resolvedMime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        activity.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        val errorRes = if (resolvedMime == MIME_PDF) {
            R.string.error_open_pdf_unavailable
        } else {
            R.string.error_open_document_unavailable
        }
        onError(activity.getString(errorRes))
    } catch (_: SecurityException) {
        val errorRes = if (resolvedMime == MIME_PDF) {
            R.string.error_pdf_unreadable
        } else {
            R.string.error_recent_file_missing
        }
        onError(activity.getString(errorRes))
    }
}

fun shareDocumentExternally(
    activity: Activity,
    uri: Uri,
    mimeType: String,
    onError: (String) -> Unit,
) {
    val resolvedMime = mimeType.trim().ifBlank { MIME_PDF }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = resolvedMime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooserTitleRes = if (resolvedMime == MIME_PDF) {
        R.string.share_pdf_chooser_title
    } else {
        R.string.share_document_chooser_title
    }
    val chooser = Intent.createChooser(
        sendIntent,
        activity.getString(chooserTitleRes),
    )
    try {
        activity.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
        val errorRes = if (resolvedMime == MIME_PDF) {
            R.string.error_share_pdf_unavailable
        } else {
            R.string.error_share_document_unavailable
        }
        onError(activity.getString(errorRes))
    } catch (_: SecurityException) {
        val errorRes = if (resolvedMime == MIME_PDF) {
            R.string.error_pdf_unreadable
        } else {
            R.string.error_recent_file_missing
        }
        onError(activity.getString(errorRes))
    }
}

fun openPdfExternally(
    activity: Activity,
    uri: Uri,
    onError: (String) -> Unit,
) {
    openDocumentExternally(activity, uri, MIME_PDF, onError)
}

fun sharePdfExternally(
    activity: Activity,
    uri: Uri,
    onError: (String) -> Unit,
) {
    shareDocumentExternally(activity, uri, MIME_PDF, onError)
}

fun shareTextExternally(
    activity: Activity,
    text: String,
    onError: (String) -> Unit,
) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(
        sendIntent,
        activity.getString(R.string.share_text_chooser_title),
    )
    try {
        activity.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
        onError(activity.getString(R.string.error_share_text_unavailable))
    }
}
