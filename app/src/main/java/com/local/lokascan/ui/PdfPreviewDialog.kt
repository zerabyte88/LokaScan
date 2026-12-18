package com.local.lokascan.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.withTabularFigures
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val PDF_PREVIEW_MIN_SCALE = 1f
private const val PDF_PREVIEW_MAX_SCALE = 4f
private const val PDF_PREVIEW_DOUBLE_TAP_SCALE = 2.5f
private const val PDF_PREVIEW_MAX_BITMAP_DIMENSION_PX = 2048

@Immutable
data class PdfPreviewStrings(
    val close: String = "Tutup",
    val share: String = "Bagikan",
    val openExternal: String = "Buka di aplikasi lain",
    val previousPage: String = "Halaman sebelumnya",
    val nextPage: String = "Halaman berikutnya",
    val resetZoom: String = "Reset zoom",
    val loading: String = "Memuat halaman...",
    val passwordProtectedError: String = "PDF ini dilindungi kata sandi dan tidak dapat dipratinjau di sini.",
    val corruptOrUnreadableError: String = "PDF tidak dapat dibuka atau file rusak.",
    val pageIndicator: (current: Int, total: Int) -> String = { current, total -> "$current / $total" },
    val pagePreviewDescription: (pageNumber: Int) -> String = { pageNumber -> "Pratinjau halaman $pageNumber" },
)

private enum class PdfPreviewErrorKind {
    PASSWORD_PROTECTED,
    UNREADABLE,
}

private class RenderedPdfPageHolder(
    val pageIndex: Int,
    val rawBitmap: Bitmap,
    val imageBitmap: ImageBitmap,
)

@Composable
fun PdfPreviewDialog(
    pdfUri: Uri,
    title: String,
    onDismiss: () -> Unit,
    onShare: (() -> Unit)? = null,
    onOpenExternal: (() -> Unit)? = null,
    initialPageIndex: Int = 0,
    strings: PdfPreviewStrings = PdfPreviewStrings(),
) {
    val context = LocalContext.current

    var pageCount by remember(pdfUri) { mutableIntStateOf(0) }
    var currentPageIndex by remember(pdfUri) { mutableIntStateOf(initialPageIndex.coerceAtLeast(0)) }
    var renderedHolder by remember(pdfUri) { mutableStateOf<RenderedPdfPageHolder?>(null) }
    var isRenderingPage by remember(pdfUri) { mutableStateOf(true) }
    var errorKind by remember(pdfUri) { mutableStateOf<PdfPreviewErrorKind?>(null) }

    var scale by remember(pdfUri) { mutableFloatStateOf(PDF_PREVIEW_MIN_SCALE) }
    var offset by remember(pdfUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(candidate: Offset, targetScale: Float): Offset {
        if (targetScale <= PDF_PREVIEW_MIN_SCALE || containerSize.width <= 0 || containerSize.height <= 0) {
            return Offset.Zero
        }
        val maxX = (containerSize.width * (targetScale - 1f)) / 2f
        val maxY = (containerSize.height * (targetScale - 1f)) / 2f
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY),
        )
    }

    LaunchedEffect(currentPageIndex) {
        scale = PDF_PREVIEW_MIN_SCALE
        offset = Offset.Zero
    }

    DisposableEffect(pdfUri) {
        onDispose {
            val lastHolder = renderedHolder
            renderedHolder = null
            if (lastHolder != null && !lastHolder.rawBitmap.isRecycled) {
                lastHolder.rawBitmap.recycle()
            }
        }
    }

    LaunchedEffect(pdfUri) {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            isRenderingPage = true
            errorKind = null

            val openedRenderer = withContext(Dispatchers.IO) {
                val descriptor = context.contentResolver.openFileDescriptor(pdfUri, "r")
                    ?: throw IllegalStateException("Unable to open PDF descriptor")
                pfd = descriptor
                PdfRenderer(descriptor).also { renderer = it }
            }

            val total = openedRenderer.pageCount
            if (total <= 0) {
                errorKind = PdfPreviewErrorKind.UNREADABLE
                isRenderingPage = false
                return@LaunchedEffect
            }

            pageCount = total
            val clampedInitial = currentPageIndex.coerceIn(0, total - 1)
            if (currentPageIndex != clampedInitial) {
                currentPageIndex = clampedInitial
            }

            snapshotFlow { currentPageIndex.coerceIn(0, total - 1) }
                .conflate()
                .collect { targetIndex ->
                    if (renderedHolder?.pageIndex == targetIndex) {
                        isRenderingPage = false
                        return@collect
                    }
                    isRenderingPage = true
                    val bitmap = withContext(Dispatchers.IO) {
                        val rendered = renderPdfRendererPage(
                            renderer = openedRenderer,
                            pageIndex = targetIndex,
                            maxDimensionPx = PDF_PREVIEW_MAX_BITMAP_DIMENSION_PX,
                        )
                        if (!isActive) {
                            if (rendered != null && !rendered.isRecycled) {
                                rendered.recycle()
                            }
                            null
                        } else {
                            rendered
                        }
                    }
                    if (bitmap == null) {
                        errorKind = PdfPreviewErrorKind.UNREADABLE
                        isRenderingPage = false
                        return@collect
                    }

                    val previousHolder = renderedHolder
                    renderedHolder = RenderedPdfPageHolder(
                        pageIndex = targetIndex,
                        rawBitmap = bitmap,
                        imageBitmap = bitmap.asImageBitmap(),
                    )
                    isRenderingPage = false

                    if (previousHolder != null && previousHolder.rawBitmap !== bitmap) {
                        try {
                            withFrameNanos { }
                        } finally {
                            if (!previousHolder.rawBitmap.isRecycled) {
                                previousHolder.rawBitmap.recycle()
                            }
                        }
                    }
                }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SecurityException) {
            errorKind = PdfPreviewErrorKind.PASSWORD_PROTECTED
            isRenderingPage = false
        } catch (_: Throwable) {
            errorKind = PdfPreviewErrorKind.UNREADABLE
            isRenderingPage = false
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
        }
    }

    val viewerBackdrop = Color(0xFF0E1218)
    val pillBackground = Color(0xCC151B24)
    val pillBorder = Color.White.copy(alpha = 0.14f)
    val zoomPercent = (scale * 100f).roundToInt()
    val isZoomed = scale > 1.02f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(viewerBackdrop),
        ) {
            when (val activeError = errorKind) {
                null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { containerSize = it }
                            .pointerInput(currentPageIndex) {
                                detectTapGestures(
                                    onDoubleTap = { tapOffset ->
                                        if (scale > 1.05f) {
                                            scale = PDF_PREVIEW_MIN_SCALE
                                            offset = Offset.Zero
                                        } else {
                                            val nextScale = PDF_PREVIEW_DOUBLE_TAP_SCALE
                                            val center = Offset(
                                                x = containerSize.width / 2f,
                                                y = containerSize.height / 2f,
                                            )
                                            val deltaFromCenter = (center - tapOffset) * (nextScale - 1f)
                                            scale = nextScale
                                            offset = clampOffset(deltaFromCenter, nextScale)
                                        }
                                    },
                                )
                            }
                            .pointerInput(currentPageIndex) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    val oldScale = scale
                                    val newScale = (oldScale * zoom).coerceIn(
                                        PDF_PREVIEW_MIN_SCALE,
                                        PDF_PREVIEW_MAX_SCALE,
                                    )
                                    scale = newScale
                                    offset = if (newScale <= PDF_PREVIEW_MIN_SCALE) {
                                        Offset.Zero
                                    } else {
                                        val center = Offset(
                                            x = containerSize.width / 2f,
                                            y = containerSize.height / 2f,
                                        )
                                        val centroidFromCenter = centroid - center
                                        val scaleRatio = newScale / oldScale
                                        val nextOffset = (offset * scaleRatio) +
                                            (centroidFromCenter * (1f - scaleRatio)) +
                                            pan
                                        clampOffset(nextOffset, newScale)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val activeHolder = renderedHolder
                        if (activeHolder != null) {
                            Image(
                                bitmap = activeHolder.imageBitmap,
                                contentDescription = strings.pagePreviewDescription(activeHolder.pageIndex + 1),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp, vertical = 80.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = offset.x
                                        translationY = offset.y
                                    },
                            )
                        }

                        if (isRenderingPage) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = pillBackground,
                                border = BorderStroke(1.dp, pillBorder),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = strings.loading,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }

                PdfPreviewErrorKind.PASSWORD_PROTECTED,
                PdfPreviewErrorKind.UNREADABLE,
                -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.widthIn(max = 420.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (activeError == PdfPreviewErrorKind.PASSWORD_PROTECTED) {
                                            Icons.Outlined.Lock
                                        } else {
                                            Icons.Outlined.ErrorOutline
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Text(
                                    text = if (activeError == PdfPreviewErrorKind.PASSWORD_PROTECTED) {
                                        strings.passwordProtectedError
                                    } else {
                                        strings.corruptOrUnreadableError
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (onOpenExternal != null) {
                                        OutlinedButton(
                                            onClick = onOpenExternal,
                                            shape = MaterialTheme.shapes.medium,
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = strings.openExternal,
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = onDismiss,
                                        shape = MaterialTheme.shapes.medium,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = strings.close,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Top overlay bar
            Surface(
                color = pillBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = strings.close,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (onShare != null) {
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = strings.share,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    if (onOpenExternal != null) {
                        IconButton(
                            onClick = onOpenExternal,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = strings.openExternal,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Bottom zoom + page controls
            if (errorKind == null && pageCount > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Zoom percentage pill + reset button
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pillBackground,
                        border = BorderStroke(1.dp, pillBorder),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                        ) {
                            Text(
                                text = "$zoomPercent%",
                                style = LokaMonoTabularStyle,
                                color = Color.White,
                                maxLines = 1,
                            )
                            IconButton(
                                onClick = {
                                    scale = PDF_PREVIEW_MIN_SCALE
                                    offset = Offset.Zero
                                },
                                enabled = isZoomed,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = strings.resetZoom,
                                    tint = if (isZoomed) Color.White else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    // Page navigation pill (< 1 / N >)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pillBackground,
                        border = BorderStroke(1.dp, pillBorder),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentPageIndex > 0) {
                                        currentPageIndex -= 1
                                    }
                                },
                                enabled = currentPageIndex > 0,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                    contentDescription = strings.previousPage,
                                    tint = if (currentPageIndex > 0) {
                                        Color.White
                                    } else {
                                        Color.White.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = strings.pageIndicator(currentPageIndex + 1, pageCount),
                                style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            IconButton(
                                onClick = {
                                    if (currentPageIndex < pageCount - 1) {
                                        currentPageIndex += 1
                                    }
                                },
                                enabled = currentPageIndex < pageCount - 1,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = strings.nextPage,
                                    tint = if (currentPageIndex < pageCount - 1) {
                                        Color.White
                                    } else {
                                        Color.White.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun renderPdfRendererPage(
    renderer: PdfRenderer,
    pageIndex: Int,
    maxDimensionPx: Int,
): Bitmap? {
    if (pageIndex !in 0 until renderer.pageCount) return null
    return renderer.openPage(pageIndex).use { page ->
        val srcW = page.width.coerceAtLeast(1)
        val srcH = page.height.coerceAtLeast(1)
        val maxSide = max(srcW, srcH).toFloat()
        val scale = (maxDimensionPx.toFloat() / maxSide).coerceAtMost(3f)
        val outW = (srcW * scale).roundToInt().coerceAtLeast(1)
        val outH = (srcH * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }
}
