package com.local.lokascan.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private const val REDACT_PREVIEW_MAX_DIMENSION_PX = 1440
private const val REDACT_MIN_BOX_SIZE_NORMALIZED = 0.01f
private const val REDACT_MAX_UNDO_HISTORY = 50

@Immutable
data class UiRedactionBox(
    val pageIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

@Immutable
data class PdfRedactStrings(
    val title: String = "Sensor PDF",
    val back: String = "Kembali",
    val privacyBanner: String = "Halaman yang disensor akan diratakan secara permanen agar teks di baliknya tidak dapat disalin atau dipulihkan.",
    val dragHint: String = "Seret di halaman untuk menutup data sensitif. Ketuk kotak hitam untuk memilih atau menghapus.",
    val undo: String = "Urungkan",
    val clearPage: String = "Bersihkan halaman",
    val removeSelected: String = "Hapus kotak",
    val previousPage: String = "Halaman sebelumnya",
    val nextPage: String = "Halaman berikutnya",
    val saveAction: String = "Simpan PDF Tersensor",
    val loadingPage: String = "Memuat halaman...",
    val passwordProtectedError: String = "PDF dilindungi kata sandi. Buka kunci PDF terlebih dahulu.",
    val loadError: String = "PDF tidak dapat dibuka atau file rusak.",
    val pageIndicator: (current: Int, total: Int) -> String = { current, total -> "$current / $total" },
    val totalRedactionsLabel: (totalCount: Int, currentPageCount: Int) -> String = { total, onPage ->
        "$total area disensor ($onPage di halaman ini)"
    },
    val pagePreviewDescription: (pageNumber: Int) -> String = { pageNumber -> "Pratinjau halaman $pageNumber" },
)

private enum class RedactLoadError {
    PASSWORD_PROTECTED,
    UNREADABLE,
}

private class RedactRenderedPage(
    val pageIndex: Int,
    val rawBitmap: Bitmap,
    val imageBitmap: ImageBitmap,
)

@Composable
fun PdfRedactScreen(
    pdfUri: Uri,
    displayName: String,
    isBusy: Boolean,
    onSave: (List<UiRedactionBox>) -> Unit,
    onBack: () -> Unit,
    initialBoxes: List<UiRedactionBox> = emptyList(),
    bannerContent: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    strings: PdfRedactStrings = PdfRedactStrings(),
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val density = LocalDensity.current

    var pageCount by remember(pdfUri) { mutableIntStateOf(0) }
    var currentPageIndex by remember(pdfUri) { mutableIntStateOf(0) }
    var renderedPage by remember(pdfUri) { mutableStateOf<RedactRenderedPage?>(null) }
    var isLoadingPage by remember(pdfUri) { mutableStateOf(true) }
    var loadError by remember(pdfUri) { mutableStateOf<RedactLoadError?>(null) }

    var boxes by remember(pdfUri) { mutableStateOf(initialBoxes) }
    var undoStack by remember(pdfUri) { mutableStateOf<List<List<UiRedactionBox>>>(emptyList()) }
    var selectedBoxGlobalIndex by remember(pdfUri) { mutableStateOf<Int?>(null) }

    var dragStartNormalized by remember { mutableStateOf<Offset?>(null) }
    var dragCurrentNormalized by remember { mutableStateOf<Offset?>(null) }

    fun commitBoxes(nextBoxes: List<UiRedactionBox>) {
        undoStack = (undoStack + listOf(boxes)).takeLast(REDACT_MAX_UNDO_HISTORY)
        boxes = nextBoxes
        selectedBoxGlobalIndex = null
    }

    fun undoLastChange() {
        val previous = undoStack.lastOrNull() ?: return
        undoStack = undoStack.dropLast(1)
        boxes = previous
        selectedBoxGlobalIndex = null
    }

    fun clearCurrentPage() {
        val remaining = boxes.filterNot { it.pageIndex == currentPageIndex }
        if (remaining.size != boxes.size) {
            commitBoxes(remaining)
        }
    }

    fun removeBoxAt(globalIndex: Int) {
        if (globalIndex !in boxes.indices) return
        val next = boxes.toMutableList().apply { removeAt(globalIndex) }
        commitBoxes(next)
    }

    LaunchedEffect(currentPageIndex) {
        selectedBoxGlobalIndex = null
        dragStartNormalized = null
        dragCurrentNormalized = null
    }

    DisposableEffect(pdfUri) {
        onDispose {
            val last = renderedPage
            renderedPage = null
            if (last != null && !last.rawBitmap.isRecycled) {
                last.rawBitmap.recycle()
            }
        }
    }

    LaunchedEffect(pdfUri) {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            isLoadingPage = true
            loadError = null

            val openedRenderer = withContext(Dispatchers.IO) {
                val descriptor = context.contentResolver.openFileDescriptor(pdfUri, "r")
                    ?: throw IllegalStateException("Unable to open PDF descriptor")
                pfd = descriptor
                PdfRenderer(descriptor).also { renderer = it }
            }

            val total = openedRenderer.pageCount
            if (total <= 0) {
                loadError = RedactLoadError.UNREADABLE
                isLoadingPage = false
                return@LaunchedEffect
            }
            pageCount = total

            snapshotFlow { currentPageIndex.coerceIn(0, total - 1) }
                .conflate()
                .collect { targetIndex ->
                    if (renderedPage?.pageIndex == targetIndex) {
                        isLoadingPage = false
                        return@collect
                    }
                    isLoadingPage = true
                    val bitmap = withContext(Dispatchers.IO) {
                        val rendered = renderRedactPreviewPage(
                            renderer = openedRenderer,
                            pageIndex = targetIndex,
                            maxDimensionPx = REDACT_PREVIEW_MAX_DIMENSION_PX,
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
                        loadError = RedactLoadError.UNREADABLE
                        isLoadingPage = false
                        return@collect
                    }

                    val previous = renderedPage
                    renderedPage = RedactRenderedPage(
                        pageIndex = targetIndex,
                        rawBitmap = bitmap,
                        imageBitmap = bitmap.asImageBitmap(),
                    )
                    isLoadingPage = false

                    if (previous != null && previous.rawBitmap !== bitmap) {
                        try {
                            withFrameNanos { }
                        } finally {
                            if (!previous.rawBitmap.isRecycled) {
                                previous.rawBitmap.recycle()
                            }
                        }
                    }
                }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SecurityException) {
            loadError = RedactLoadError.PASSWORD_PROTECTED
            isLoadingPage = false
        } catch (_: Throwable) {
            loadError = RedactLoadError.UNREADABLE
            isLoadingPage = false
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
        }
    }

    val currentPageIndexedBoxes = remember(boxes, currentPageIndex) {
        boxes.mapIndexedNotNull { idx, box ->
            if (box.pageIndex == currentPageIndex) idx to box else null
        }
    }

    val pageAspectRatio = remember(renderedPage) {
        val bmp = renderedPage?.imageBitmap
        if (bmp != null && bmp.width > 0 && bmp.height > 0) {
            bmp.width.toFloat() / bmp.height.toFloat()
        } else {
            A4_ASPECT_RATIO
        }
    }

    val latestIsBusy by rememberUpdatedState(isBusy)
    val latestCurrentPageIndex by rememberUpdatedState(currentPageIndex)
    val latestBoxes by rememberUpdatedState(boxes)
    val latestCurrentPageIndexedBoxes by rememberUpdatedState(currentPageIndexedBoxes)
    val latestSelectedIndex by rememberUpdatedState(selectedBoxGlobalIndex)

    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onBack,
                        enabled = !isBusy,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = strings.back,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (displayName.isNotBlank()) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = lokaColors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(
                        onClick = { undoLastChange() },
                        enabled = !isBusy && undoStack.isNotEmpty(),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = strings.undo,
                            tint = if (!isBusy && undoStack.isNotEmpty()) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                lokaColors.muted.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(
                        onClick = { clearCurrentPage() },
                        enabled = !isBusy && currentPageIndexedBoxes.isNotEmpty(),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = strings.clearPage,
                            tint = if (!isBusy && currentPageIndexedBoxes.isNotEmpty()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                lokaColors.muted.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = lokaColors.hairline)
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    HorizontalDivider(thickness = 1.dp, color = lokaColors.hairline)
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 600.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Button(
                                onClick = { onSave(boxes) },
                                enabled = boxes.isNotEmpty() && !isBusy && loadError == null,
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.saveAction,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = snackbarHost,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
            ) {
                bannerContent()

                // Short privacy banner explaining permanent flattening
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VisibilityOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp),
                        )
                        Text(
                            text = strings.privacyBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (loadError != null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, lokaColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = if (loadError == RedactLoadError.PASSWORD_PROTECTED) {
                                        Icons.Outlined.Lock
                                    } else {
                                        Icons.Outlined.ErrorOutline
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(32.dp),
                                )
                                Text(
                                    text = if (loadError == RedactLoadError.PASSWORD_PROTECTED) {
                                        strings.passwordProtectedError
                                    } else {
                                        strings.loadError
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = strings.dragHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = lokaColors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                    )

                    // Interactive PDF page redaction canvas
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val containerAspect = if (maxHeight.value > 0f) {
                            maxWidth.value / maxHeight.value
                        } else {
                            pageAspectRatio
                        }
                        val pageBoxModifier = if (containerAspect > pageAspectRatio) {
                            Modifier
                                .fillMaxHeight()
                                .aspectRatio(pageAspectRatio)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(pageAspectRatio)
                        }

                        BoxWithConstraints(
                            modifier = pageBoxModifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(lokaColors.raised)
                                .border(
                                    width = 1.dp,
                                    color = lokaColors.hairline,
                                    shape = RoundedCornerShape(8.dp),
                                ),
                        ) {
                            val pageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            val pageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            val hitSlopPx = with(density) { 10.dp.toPx() }
                            val activePage = renderedPage

                            if (activePage != null) {
                                Image(
                                    bitmap = activePage.imageBitmap,
                                    contentDescription = strings.pagePreviewDescription(currentPageIndex + 1),
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            // Drawing & hit-testing overlay
                            ComposeCanvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(pageWidthPx, pageHeightPx) {
                                        detectTapGestures { tapOffset ->
                                            if (latestIsBusy) return@detectTapGestures
                                            val padX = hitSlopPx / pageWidthPx
                                            val padY = hitSlopPx / pageHeightPx
                                            val nx = (tapOffset.x / pageWidthPx).coerceIn(0f, 1f)
                                            val ny = (tapOffset.y / pageHeightPx).coerceIn(0f, 1f)
                                            val hit = latestCurrentPageIndexedBoxes
                                                .asReversed()
                                                .firstOrNull { (_, box) ->
                                                    nx >= (box.left - padX) &&
                                                        nx <= (box.right + padX) &&
                                                        ny >= (box.top - padY) &&
                                                        ny <= (box.bottom + padY)
                                                }
                                            selectedBoxGlobalIndex = when {
                                                hit == null -> null
                                                latestSelectedIndex == hit.first -> null
                                                else -> hit.first
                                            }
                                        }
                                    }
                                    .pointerInput(pageWidthPx, pageHeightPx) {
                                        detectDragGestures(
                                            onDragStart = { startOffset ->
                                                if (latestIsBusy) return@detectDragGestures
                                                selectedBoxGlobalIndex = null
                                                val startNorm = Offset(
                                                    x = (startOffset.x / pageWidthPx).coerceIn(0f, 1f),
                                                    y = (startOffset.y / pageHeightPx).coerceIn(0f, 1f),
                                                )
                                                dragStartNormalized = startNorm
                                                dragCurrentNormalized = startNorm
                                            },
                                            onDrag = { change, _ ->
                                                if (latestIsBusy) return@detectDragGestures
                                                change.consume()
                                                val pos = change.position
                                                dragCurrentNormalized = Offset(
                                                    x = (pos.x / pageWidthPx).coerceIn(0f, 1f),
                                                    y = (pos.y / pageHeightPx).coerceIn(0f, 1f),
                                                )
                                            },
                                            onDragEnd = {
                                                val start = dragStartNormalized
                                                val end = dragCurrentNormalized
                                                dragStartNormalized = null
                                                dragCurrentNormalized = null
                                                if (start != null && end != null && !latestIsBusy) {
                                                    val left = min(start.x, end.x).coerceIn(0f, 1f)
                                                    val right = max(start.x, end.x).coerceIn(0f, 1f)
                                                    val top = min(start.y, end.y).coerceIn(0f, 1f)
                                                    val bottom = max(start.y, end.y).coerceIn(0f, 1f)
                                                    if (
                                                        (right - left) >= REDACT_MIN_BOX_SIZE_NORMALIZED &&
                                                        (bottom - top) >= REDACT_MIN_BOX_SIZE_NORMALIZED
                                                    ) {
                                                        val newBox = UiRedactionBox(
                                                            pageIndex = latestCurrentPageIndex,
                                                            left = left,
                                                            top = top,
                                                            right = right,
                                                            bottom = bottom,
                                                        )
                                                        commitBoxes(latestBoxes + newBox)
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                dragStartNormalized = null
                                                dragCurrentNormalized = null
                                            },
                                        )
                                    },
                            ) {
                                val strokeWidthPx = 2.dp.toPx()

                                currentPageIndexedBoxes.forEach { (globalIdx, box) ->
                                    val rectLeft = box.left * size.width
                                    val rectTop = box.top * size.height
                                    val rectWidth = (box.right - box.left) * size.width
                                    val rectHeight = (box.bottom - box.top) * size.height
                                    drawRect(
                                        color = Color.Black,
                                        topLeft = Offset(rectLeft, rectTop),
                                        size = Size(rectWidth, rectHeight),
                                    )
                                    if (globalIdx == selectedBoxGlobalIndex) {
                                        drawRect(
                                            color = errorColor,
                                            topLeft = Offset(rectLeft, rectTop),
                                            size = Size(rectWidth, rectHeight),
                                            style = Stroke(width = strokeWidthPx),
                                        )
                                    }
                                }

                                val draftStart = dragStartNormalized
                                val draftEnd = dragCurrentNormalized
                                if (draftStart != null && draftEnd != null) {
                                    val left = min(draftStart.x, draftEnd.x) * size.width
                                    val top = min(draftStart.y, draftEnd.y) * size.height
                                    val width = (max(draftStart.x, draftEnd.x) - min(draftStart.x, draftEnd.x)) * size.width
                                    val height = (max(draftStart.y, draftEnd.y) - min(draftStart.y, draftEnd.y)) * size.height
                                    drawRect(
                                        color = Color.Black.copy(alpha = 0.72f),
                                        topLeft = Offset(left, top),
                                        size = Size(width, height),
                                    )
                                    drawRect(
                                        color = primaryColor,
                                        topLeft = Offset(left, top),
                                        size = Size(width, height),
                                        style = Stroke(width = strokeWidthPx),
                                    )
                                }
                            }

                            // Quick remove badge anchored to the selected redaction box
                            val activeSelectedIdx = selectedBoxGlobalIndex
                            if (activeSelectedIdx != null) {
                                val selectedBox = boxes.getOrNull(activeSelectedIdx)
                                    ?.takeIf { it.pageIndex == currentPageIndex }
                                if (selectedBox != null) {
                                    val badgeSizeDp = 28.dp
                                    val badgeSizePx = with(density) { badgeSizeDp.toPx() }
                                    val rawX = (selectedBox.right * pageWidthPx - badgeSizePx / 2f)
                                        .coerceIn(0f, (pageWidthPx - badgeSizePx).coerceAtLeast(0f))
                                    val rawY = (selectedBox.top * pageHeightPx - badgeSizePx / 2f)
                                        .coerceIn(0f, (pageHeightPx - badgeSizePx).coerceAtLeast(0f))

                                    Surface(
                                        onClick = { removeBoxAt(activeSelectedIdx) },
                                        enabled = !isBusy,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .offset { IntOffset(rawX.roundToInt(), rawY.roundToInt()) }
                                            .size(badgeSizeDp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = strings.removeSelected,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (isLoadingPage) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(lokaColors.raised.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.5.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = strings.loadingPage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = lokaColors.muted,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom controls panel: redaction count, selected remove action, page switcher
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.totalRedactionsLabel(
                                        boxes.size,
                                        currentPageIndexedBoxes.size,
                                    ),
                                    style = MaterialTheme.typography.labelMedium.withTabularFigures(),
                                    color = if (boxes.isNotEmpty()) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        lokaColors.muted
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )

                                val selIdx = selectedBoxGlobalIndex
                                if (selIdx != null && selIdx in boxes.indices) {
                                    TextButton(
                                        onClick = { removeBoxAt(selIdx) },
                                        enabled = !isBusy,
                                        modifier = Modifier.heightIn(min = 40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = strings.removeSelected,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }

                            if (pageCount > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (currentPageIndex > 0) currentPageIndex -= 1
                                        },
                                        enabled = !isBusy && currentPageIndex > 0,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                            contentDescription = strings.previousPage,
                                            tint = if (!isBusy && currentPageIndex > 0) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                lokaColors.muted.copy(alpha = 0.35f)
                                            },
                                        )
                                    }
                                    Text(
                                        text = strings.pageIndicator(currentPageIndex + 1, pageCount),
                                        style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    IconButton(
                                        onClick = {
                                            if (currentPageIndex < pageCount - 1) currentPageIndex += 1
                                        },
                                        enabled = !isBusy && currentPageIndex < pageCount - 1,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = strings.nextPage,
                                            tint = if (!isBusy && currentPageIndex < pageCount - 1) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                lokaColors.muted.copy(alpha = 0.35f)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun renderRedactPreviewPage(
    renderer: PdfRenderer,
    pageIndex: Int,
    maxDimensionPx: Int,
): Bitmap? {
    if (pageIndex !in 0 until renderer.pageCount) return null
    return renderer.openPage(pageIndex).use { page ->
        val srcW = page.width.coerceAtLeast(1)
        val srcH = page.height.coerceAtLeast(1)
        val maxSide = max(srcW, srcH).toFloat()
        val scale = (maxDimensionPx.toFloat() / maxSide).coerceAtMost(2.5f)
        val outW = (srcW * scale).roundToInt().coerceAtLeast(1)
        val outH = (srcH * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(android.graphics.Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }
}
