package com.local.lokascan.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.local.lokascan.R

fun copyTextToClipboard(
    context: Context,
    label: String,
    text: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun openPdfExternally(
    activity: Activity,
    uri: Uri,
    onError: (String) -> Unit,
) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        activity.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onError(activity.getString(R.string.error_open_pdf_unavailable))
    }
}

fun sharePdfExternally(
    activity: Activity,
    uri: Uri,
    onError: (String) -> Unit,
) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(
        sendIntent,
        activity.getString(R.string.share_pdf_chooser_title),
    )
    try {
        activity.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
        onError(activity.getString(R.string.error_share_pdf_unavailable))
    }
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
