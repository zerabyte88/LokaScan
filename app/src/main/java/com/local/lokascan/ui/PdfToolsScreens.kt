package com.local.lokascan.ui

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.local.lokascan.ExistingPdfPage
import com.local.lokascan.MergePdfItem
import com.local.lokascan.PdfToolsEngine
import com.local.lokascan.R
import com.local.lokascan.ReorderPdfSession
import com.local.lokascan.SignPdfSession
import com.local.lokascan.SignatureStorage
import com.local.lokascan.formatFileSizeBytes
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PDF_THUMBNAIL_MAX_DIMENSION_PX = 480
private const val SIGN_PREVIEW_MAX_DIMENSION_PX = 1080

@Composable
fun MergePdfScreen(
    items: List<MergePdfItem>,
    isBusy: Boolean,
    onMoveItem: (Long, Int) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onAddFiles: () -> Unit,
    onMergeAndSave: () -> Unit,
    onBack: () -> Unit,
    bannerContent: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
) {
    val lokaColors = LokaTheme.colors

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            PdfToolTopBar(
                title = stringResource(R.string.merge_screen_title),
                isBusy = isBusy,
                onBack = onBack,
                trailingAction = {
                    IconButton(
                        onClick = onAddFiles,
                        enabled = !isBusy,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = stringResource(R.string.merge_action_add_files),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
            )
        },
        bottomBar = {
            PdfToolBottomActionBar(
                icon = Icons.AutoMirrored.Outlined.MergeType,
                label = stringResource(R.string.merge_action_save),
                enabled = items.size >= 2 && !isBusy,
                onClick = onMergeAndSave,
            )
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

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "merge_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.merge_screen_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = lokaColors.muted,
                            )
                            if (items.size < 2) {
                                Text(
                                    text = stringResource(R.string.merge_need_two_files),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    itemsIndexed(
                        items = items,
                        key = { _, item -> item.id },
                    ) { index, item ->
                        MergePdfFileCard(
                            index = index,
                            totalCount = items.size,
                            item = item,
                            isBusy = isBusy,
                            onMoveUp = { onMoveItem(item.id, -1) },
                            onMoveDown = { onMoveItem(item.id, 1) },
                            onRemove = { onRemoveItem(item.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MergePdfFileCard(
    index: Int,
    totalCount: Int,
    item: MergePdfItem,
    isBusy: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors
    val safePageCount = item.pageCount.coerceAtLeast(1)
    val pageLabel = pluralStringResource(
        R.plurals.recent_page_count_short_plural,
        safePageCount,
        safePageCount,
    )
    val metadata = if (item.sizeBytes > 0L) {
        "$pageLabel • ${formatFileSizeBytes(item.sizeBytes)}"
    } else {
        pageLabel
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = lokaColors.raised,
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.PictureAsPdf,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metadata,
                    style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                    color = lokaColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = !isBusy && index > 0,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowUp,
                        contentDescription = stringResource(R.string.action_move_up),
                        tint = if (!isBusy && index > 0) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            lokaColors.muted.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = !isBusy && index < totalCount - 1,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.action_move_down),
                        tint = if (!isBusy && index < totalCount - 1) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            lokaColors.muted.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(
                    onClick = onRemove,
                    enabled = !isBusy,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_remove_file, item.displayName),
                        tint = if (isBusy) {
                            lokaColors.muted.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ReorderPdfScreen(
    session: ReorderPdfSession,
    thumbnailCache: LruCache<String, ImageBitmap>,
    isBusy: Boolean,
    onReorderPage: (Int, Int) -> Unit,
    onRotatePage: (Long) -> Unit,
    onDeletePage: (Long) -> Unit,
    onSavePdf: () -> Unit,
    onBack: () -> Unit,
    bannerContent: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
) {
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cardShape = MaterialTheme.shapes.large
    val horizontalPaddingPx = with(density) { 16.dp.toPx() }
    val edgeScrollThresholdPx = with(density) { 72.dp.toPx() }
    val maxAutoScrollStepPx = with(density) { 14.dp.toPx() }

    val latestPages by rememberUpdatedState(session.pages)
    val latestIsBusy by rememberUpdatedState(isBusy)
    val latestOnReorderPage by rememberUpdatedState(onReorderPage)

    var draggingPageId by remember { mutableStateOf<Long?>(null) }
    var pointerOffsetInItem by remember { mutableStateOf(Offset.Zero) }
    var currentPointerInGrid by remember { mutableStateOf(Offset.Zero) }
    var lastDraggedItemSize by remember { mutableStateOf(IntSize.Zero) }

    val pageCountFormatted = remember(session.pages.size) {
        String.format(Locale.US, "%02d", session.pages.size)
    }

    LaunchedEffect(isBusy) {
        if (isBusy) draggingPageId = null
    }

    fun trySwapDraggedPage(draggedId: Long, desiredTopLeft: Offset, itemSize: IntSize) {
        if (itemSize.width <= 0 || itemSize.height <= 0) return
        val centerX = desiredTopLeft.x + itemSize.width / 2f
        val centerY = desiredTopLeft.y + itemSize.height / 2f
        val target = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
            val targetId = info.key as? Long ?: return@firstOrNull false
            targetId != draggedId &&
                centerX >= info.offset.x &&
                centerX <= info.offset.x + info.size.width &&
                centerY >= info.offset.y &&
                centerY <= info.offset.y + info.size.height
        } ?: return
        val targetId = target.key as? Long ?: return
        val pagesNow = latestPages
        val fromIdx = pagesNow.indexOfFirst { it.id == draggedId }
        val toIdx = pagesNow.indexOfFirst { it.id == targetId }
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
            latestOnReorderPage(fromIdx, toIdx)
        }
    }

    LaunchedEffect(draggingPageId) {
        val activeId = draggingPageId ?: return@LaunchedEffect
        var lastFrameTimeMs = withFrameMillis { it }
        while (draggingPageId == activeId) {
            val frameTimeMs = withFrameMillis { it }
            val deltaFactor = ((frameTimeMs - lastFrameTimeMs).coerceIn(1L, 32L)) / 16f
            lastFrameTimeMs = frameTimeMs

            val layoutInfo = gridState.layoutInfo
            val viewportHeight = layoutInfo.viewportSize.height.toFloat()
            if (viewportHeight <= 0f) continue

            val pointerY = currentPointerInGrid.y + layoutInfo.beforeContentPadding
            val nearTop = pointerY < edgeScrollThresholdPx
            val nearBottom = pointerY > viewportHeight - edgeScrollThresholdPx
            if (!nearTop && !nearBottom) continue

            val scrollDelta = if (nearTop) {
                val ratio = ((edgeScrollThresholdPx - pointerY) / edgeScrollThresholdPx).coerceIn(0f, 1f)
                -maxAutoScrollStepPx * ratio * deltaFactor
            } else {
                val ratio = ((pointerY - (viewportHeight - edgeScrollThresholdPx)) / edgeScrollThresholdPx).coerceIn(0f, 1f)
                maxAutoScrollStepPx * ratio * deltaFactor
            }

            if (scrollDelta != 0f) {
                val scrolled = gridState.scrollBy(scrollDelta)
                if (scrolled != 0f) {
                    val info = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeId }
                    val size = info?.size ?: lastDraggedItemSize
                    trySwapDraggedPage(
                        draggedId = activeId,
                        desiredTopLeft = currentPointerInGrid - pointerOffsetInItem,
                        itemSize = size,
                    )
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            PdfToolTopBar(
                title = stringResource(R.string.reorder_screen_title),
                isBusy = isBusy,
                onBack = onBack,
            )
        },
        bottomBar = {
            PdfToolBottomActionBar(
                icon = Icons.Outlined.Download,
                label = stringResource(R.string.action_save_pdf),
                enabled = session.pages.isNotEmpty() && !isBusy,
                onClick = onSavePdf,
            )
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

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(2),
                    userScrollEnabled = draggingPageId == null,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    if (!latestIsBusy && latestPages.size >= 2) {
                                        val gridPos = Offset(
                                            x = startOffset.x - horizontalPaddingPx,
                                            y = startOffset.y - gridState.layoutInfo.beforeContentPadding,
                                        )
                                        val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                            info.key is Long &&
                                                gridPos.x >= info.offset.x &&
                                                gridPos.x <= info.offset.x + info.size.width &&
                                                gridPos.y >= info.offset.y &&
                                                gridPos.y <= info.offset.y + info.size.height
                                        }
                                        val hitId = hit?.key as? Long
                                        if (hit != null && hitId != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggingPageId = hitId
                                            pointerOffsetInItem = Offset(
                                                x = gridPos.x - hit.offset.x,
                                                y = gridPos.y - hit.offset.y,
                                            )
                                            currentPointerInGrid = gridPos
                                            lastDraggedItemSize = hit.size
                                        }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    val activeId = draggingPageId
                                    if (activeId != null) {
                                        change.consume()
                                        currentPointerInGrid += dragAmount
                                        val info = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeId }
                                        val size = info?.size ?: lastDraggedItemSize
                                        if (info != null) lastDraggedItemSize = info.size
                                        trySwapDraggedPage(
                                            draggedId = activeId,
                                            desiredTopLeft = currentPointerInGrid - pointerOffsetInItem,
                                            itemSize = size,
                                        )
                                    }
                                },
                                onDragEnd = { draggingPageId = null },
                                onDragCancel = { draggingPageId = null },
                            )
                        },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(
                        key = "reorder_header",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = session.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.page_count_plural,
                                    session.pages.size,
                                    pageCountFormatted,
                                ),
                                style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.reorder_screen_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = LokaTheme.colors.muted,
                            )
                        }
                    }

                    itemsIndexed(
                        items = session.pages,
                        key = { _, page -> page.id },
                    ) { index, page ->
                        val isDragging = draggingPageId == page.id
                        ExistingPdfPageCard(
                            sourceUri = session.sourceUri,
                            pageIndex = index,
                            page = page,
                            thumbnailCache = thumbnailCache,
                            isBusy = isBusy,
                            isDragging = isDragging,
                            canDelete = session.pages.size > 1,
                            onRotate = { onRotatePage(page.id) },
                            onDelete = { onDeletePage(page.id) },
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        val info = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == page.id }
                                        if (info != null) {
                                            val desiredTopLeft = currentPointerInGrid - pointerOffsetInItem
                                            translationX = desiredTopLeft.x - info.offset.x
                                            translationY = desiredTopLeft.y - info.offset.y
                                        }
                                        scaleX = 1.03f
                                        scaleY = 1.03f
                                        shadowElevation = 12.dp.toPx()
                                        shape = cardShape
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExistingPdfPageCard(
    sourceUri: Uri,
    pageIndex: Int,
    page: ExistingPdfPage,
    thumbnailCache: LruCache<String, ImageBitmap>,
    isBusy: Boolean,
    isDragging: Boolean,
    canDelete: Boolean,
    onRotate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val pageNumber = remember(pageIndex) {
        String.format(Locale.US, "%02d", pageIndex + 1)
    }

    val cacheKey = "pdf:$sourceUri:${page.originalPageIndex}:${page.extraRotationDegrees}"
    val immediateCached = thumbnailCache.get(cacheKey)
    var loadedEntry by remember(page.id) { mutableStateOf<Pair<String, ImageBitmap>?>(null) }

    LaunchedEffect(cacheKey, thumbnailCache) {
        if (thumbnailCache.get(cacheKey) != null) return@LaunchedEffect
        val rendered = loadPdfThumbnailBitmap(
            context = context,
            sourceUri = sourceUri,
            originalPageIndex = page.originalPageIndex,
            extraRotationDegrees = page.extraRotationDegrees,
        )
        if (rendered != null) {
            thumbnailCache.put(cacheKey, rendered)
            loadedEntry = cacheKey to rendered
        }
    }

    val displayedBitmap = immediateCached
        ?: loadedEntry?.takeIf { it.first == cacheKey }?.second
        ?: loadedEntry?.second

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) MaterialTheme.colorScheme.primary else lokaColors.hairline,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(A4_ASPECT_RATIO)
                    .clip(RoundedCornerShape(8.dp))
                    .background(lokaColors.raised)
                    .border(
                        width = 1.dp,
                        color = lokaColors.hairline,
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (displayedBitmap != null) {
                    Image(
                        bitmap = displayedBitmap,
                        contentDescription = stringResource(R.string.cd_page_preview, pageNumber),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = stringResource(R.string.cd_page_preview, pageNumber),
                        tint = lokaColors.muted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .padding(top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = pageNumber,
                    style = LokaMonoTabularStyle,
                    color = lokaColors.muted,
                    maxLines = 1,
                )
                if (page.extraRotationDegrees != 0) {
                    Text(
                        text = stringResource(R.string.editor_rotation_format, page.extraRotationDegrees),
                        style = MaterialTheme.typography.labelSmall.withTabularFigures(),
                        color = lokaColors.muted,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onRotate,
                    enabled = !isBusy && !isDragging,
                    modifier = Modifier.size(width = 44.dp, height = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.RotateRight,
                        contentDescription = stringResource(R.string.action_rotate),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDelete,
                    enabled = !isBusy && !isDragging && canDelete,
                    modifier = Modifier.size(width = 44.dp, height = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete_page, pageNumber),
                        tint = if (isBusy || !canDelete) {
                            lokaColors.muted.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfToolTopBar(
    title: String,
    isBusy: Boolean,
    onBack: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val lokaColors = LokaTheme.colors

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
                    contentDescription = stringResource(R.string.action_back),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            trailingAction?.invoke()
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = lokaColors.hairline,
        )
    }
}

@Composable
private fun PdfToolBottomActionBar(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = lokaColors.hairline,
            )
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
                        onClick = onClick,
                        enabled = enabled,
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
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = label,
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
}

private suspend fun loadPdfThumbnailBitmap(
    context: Context,
    sourceUri: Uri,
    originalPageIndex: Int,
    extraRotationDegrees: Int,
    maxDimensionPx: Int = PDF_THUMBNAIL_MAX_DIMENSION_PX,
): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        PdfToolsEngine.renderPdfPageThumbnail(
            context = context,
            pdfUri = sourceUri,
            pageIndex = originalPageIndex,
            extraRotationDegrees = extraRotationDegrees,
            maxDimensionPx = maxDimensionPx,
        )?.asImageBitmap()
    }.getOrNull()
}

@Composable
fun SignPdfScreen(
    session: SignPdfSession,
    thumbnailCache: LruCache<String, ImageBitmap>,
    isBusy: Boolean,
    onChangePage: (Int) -> Unit,
    onUpdatePlacement: (Float, Float) -> Unit,
    onUpdateWidth: (Float) -> Unit,
    onToggleIncludeSignature: (Boolean) -> Unit,
    onAddTextStamp: (UiTextStamp) -> Unit,
    onUpdateTextStamp: (UiTextStamp) -> Unit,
    onMoveTextStamp: (String, Float, Float) -> Unit,
    onRemoveTextStamp: (String) -> Unit,
    onRedrawSignature: () -> Unit,
    onSavePdf: () -> Unit,
    onBack: () -> Unit,
    bannerContent: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val density = LocalDensity.current

    var signatureBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(session.signatureRevision) {
        signatureBitmap = withContext(Dispatchers.IO) {
            runCatching {
                SignatureStorage.loadSignatureBitmap(context)?.asImageBitmap()
            }.getOrNull()
        }
    }

    var textIsBlueInk by remember { mutableStateOf(false) }
    var textFontSize by remember { mutableStateOf(FillSignFontSize.MEDIUM) }
    var selectedStampId by remember(session.sourceUri, session.currentPageIndex) {
        mutableStateOf<String?>(null)
    }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var editingStamp by remember { mutableStateOf<UiTextStamp?>(null) }

    val fillSignStrings = FillSignStrings(
        addTextButton = stringResource(R.string.fill_sign_add_text),
        todayDateChip = stringResource(R.string.fill_sign_chip_date),
        checkmarkChip = stringResource(R.string.fill_sign_chip_check),
        dialogTitleAdd = stringResource(R.string.fill_sign_dialog_add_title),
        dialogTitleEdit = stringResource(R.string.fill_sign_dialog_edit_title),
        textFieldLabel = stringResource(R.string.fill_sign_text_label),
        textFieldPlaceholder = stringResource(R.string.fill_sign_text_placeholder),
        quickPresetsLabel = stringResource(R.string.fill_sign_quick_presets),
        inkColorLabel = stringResource(R.string.signature_ink_label),
        inkBlack = stringResource(R.string.signature_ink_black),
        inkBlue = stringResource(R.string.signature_ink_blue),
        fontSizeLabel = stringResource(R.string.fill_sign_font_size_label),
        fontSizeSmall = stringResource(R.string.fill_sign_font_size_small),
        fontSizeMedium = stringResource(R.string.fill_sign_font_size_medium),
        fontSizeLarge = stringResource(R.string.fill_sign_font_size_large),
        confirmAdd = stringResource(R.string.fill_sign_action_add),
        confirmUpdate = stringResource(R.string.fill_sign_action_update),
        cancel = stringResource(R.string.action_cancel),
        removeStamp = stringResource(R.string.fill_sign_action_remove),
        presetStamps = listOf(
            formatTodayFillSignDate(),
            "✓",
            stringResource(R.string.fill_sign_preset_paid),
            stringResource(R.string.fill_sign_preset_copy),
        ),
    )

    val hasActiveSignature = session.includeSignature && signatureBitmap != null
    val canSave = !isBusy && (hasActiveSignature || session.textStamps.isNotEmpty())

    val pageCacheKey = "sign:${session.sourceUri}:${session.currentPageIndex}"
    val immediateCachedPage = thumbnailCache.get(pageCacheKey)
    var loadedPageEntry by remember(session.sourceUri) {
        mutableStateOf<Pair<String, ImageBitmap>?>(null)
    }

    LaunchedEffect(pageCacheKey, thumbnailCache) {
        if (thumbnailCache.get(pageCacheKey) != null) return@LaunchedEffect
        val rendered = loadPdfThumbnailBitmap(
            context = context,
            sourceUri = session.sourceUri,
            originalPageIndex = session.currentPageIndex,
            extraRotationDegrees = 0,
            maxDimensionPx = SIGN_PREVIEW_MAX_DIMENSION_PX,
        )
        if (rendered != null) {
            thumbnailCache.put(pageCacheKey, rendered)
            loadedPageEntry = pageCacheKey to rendered
        }
    }

    val displayedPageBitmap = immediateCachedPage
        ?: loadedPageEntry?.takeIf { it.first == pageCacheKey }?.second

    val pageAspectRatio = remember(displayedPageBitmap) {
        val bmp = displayedPageBitmap
        if (bmp != null && bmp.width > 0 && bmp.height > 0) {
            bmp.width.toFloat() / bmp.height.toFloat()
        } else {
            A4_ASPECT_RATIO
        }
    }

    val latestIsBusy by rememberUpdatedState(isBusy)
    val latestOnUpdatePlacement by rememberUpdatedState(onUpdatePlacement)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            PdfToolTopBar(
                title = stringResource(R.string.sign_screen_title),
                isBusy = isBusy,
                onBack = onBack,
                trailingAction = {
                    TextButton(
                        onClick = onRedrawSignature,
                        enabled = !isBusy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sign_action_redraw),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isBusy) {
                                lokaColors.muted.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                },
            )
        },
        bottomBar = {
            PdfToolBottomActionBar(
                icon = Icons.Outlined.Download,
                label = stringResource(R.string.sign_action_save_pdf),
                enabled = canSave,
                onClick = onSavePdf,
            )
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

                Text(
                    text = stringResource(R.string.sign_screen_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = lokaColors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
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
                        val pageNumberFormatted = String.format(
                            Locale.US,
                            "%02d",
                            session.currentPageIndex + 1,
                        )

                        if (displayedPageBitmap != null) {
                            Image(
                                bitmap = displayedPageBitmap,
                                contentDescription = stringResource(
                                    R.string.cd_page_preview,
                                    pageNumberFormatted,
                                ),
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = stringResource(
                                        R.string.cd_page_preview,
                                        pageNumberFormatted,
                                    ),
                                    tint = lokaColors.muted,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }

                        val activeSig = signatureBitmap
                        if (session.includeSignature && activeSig != null && activeSig.width > 0 && activeSig.height > 0) {
                            val sigAspect = activeSig.width.toFloat() / activeSig.height.toFloat()
                            val rawSigWidthPx = (pageWidthPx * session.widthFraction)
                                .coerceIn(1f, pageWidthPx)
                            val rawSigHeightPx = rawSigWidthPx / sigAspect
                            val scaleToFit = if (rawSigHeightPx > pageHeightPx) {
                                pageHeightPx / rawSigHeightPx
                            } else {
                                1f
                            }
                            val sigWidthPx = (rawSigWidthPx * scaleToFit).coerceAtLeast(1f)
                            val sigHeightPx = (rawSigHeightPx * scaleToFit).coerceAtLeast(1f)

                            val halfWFrac = (sigWidthPx / 2f) / pageWidthPx
                            val halfHFrac = (sigHeightPx / 2f) / pageHeightPx
                            val minCx = halfWFrac.coerceAtMost(0.5f)
                            val maxCx = (1f - halfWFrac).coerceAtLeast(0.5f)
                            val minCy = halfHFrac.coerceAtMost(0.5f)
                            val maxCy = (1f - halfHFrac).coerceAtLeast(0.5f)

                            val clampedCx = session.centerXFraction.coerceIn(minCx, maxCx)
                            val clampedCy = session.centerYFraction.coerceIn(minCy, maxCy)
                            val leftPx = (clampedCx * pageWidthPx - sigWidthPx / 2f).roundToInt()
                            val topPx = (clampedCy * pageHeightPx - sigHeightPx / 2f).roundToInt()

                            val latestCx by rememberUpdatedState(clampedCx)
                            val latestCy by rememberUpdatedState(clampedCy)
                            val latestMinCx by rememberUpdatedState(minCx)
                            val latestMaxCx by rememberUpdatedState(maxCx)
                            val latestMinCy by rememberUpdatedState(minCy)
                            val latestMaxCy by rememberUpdatedState(maxCy)

                            val sigWidthDp = with(density) { sigWidthPx.toDp() }
                            val sigHeightDp = with(density) { sigHeightPx.toDp() }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(pageWidthPx, pageHeightPx) {
                                        var dragCx = 0f
                                        var dragCy = 0f
                                        detectDragGestures(
                                            onDragStart = {
                                                dragCx = latestCx
                                                dragCy = latestCy
                                            },
                                            onDrag = { change, dragAmount ->
                                                if (latestIsBusy) return@detectDragGestures
                                                change.consume()
                                                dragCx = (dragCx + dragAmount.x / pageWidthPx)
                                                    .coerceIn(latestMinCx, latestMaxCx)
                                                dragCy = (dragCy + dragAmount.y / pageHeightPx)
                                                    .coerceIn(latestMinCy, latestMaxCy)
                                                latestOnUpdatePlacement(dragCx, dragCy)
                                            },
                                        )
                                    },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(leftPx, topPx) }
                                        .size(width = sigWidthDp, height = sigHeightDp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.07f))
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(4.dp),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        bitmap = activeSig,
                                        contentDescription = stringResource(R.string.cd_signature_overlay),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }

                        FillSignTextOverlay(
                            stamps = session.textStamps,
                            currentPageIndex = session.currentPageIndex,
                            pageWidthPx = pageWidthPx,
                            pageHeightPx = pageHeightPx,
                            isBusy = isBusy,
                            selectedStampId = selectedStampId,
                            onSelectStamp = { selectedStampId = it },
                            onMoveStamp = onMoveTextStamp,
                            onRemoveStamp = { id ->
                                if (selectedStampId == id) selectedStampId = null
                                onRemoveTextStamp(id)
                            },
                            onEditStamp = { stamp -> editingStamp = stamp },
                            modifier = Modifier.fillMaxSize(),
                            strings = fillSignStrings,
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (session.pageCount > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = { onChangePage(session.currentPageIndex - 1) },
                                    enabled = !isBusy && session.currentPageIndex > 0,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronLeft,
                                        contentDescription = stringResource(R.string.sign_prev_page),
                                        tint = if (!isBusy && session.currentPageIndex > 0) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            lokaColors.muted.copy(alpha = 0.35f)
                                        },
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.sign_page_indicator,
                                        session.currentPageIndex + 1,
                                        session.pageCount,
                                    ),
                                    style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                IconButton(
                                    onClick = { onChangePage(session.currentPageIndex + 1) },
                                    enabled = !isBusy && session.currentPageIndex < session.pageCount - 1,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronRight,
                                        contentDescription = stringResource(R.string.sign_next_page),
                                        tint = if (!isBusy && session.currentPageIndex < session.pageCount - 1) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            lokaColors.muted.copy(alpha = 0.35f)
                                        },
                                    )
                                }
                            }
                        }

                        FillSignQuickInsertBar(
                            enabled = !isBusy,
                            isBlueInk = textIsBlueInk,
                            fontSize = textFontSize,
                            onOpenCustomTextDialog = { showAddTextDialog = true },
                            onQuickInsertText = { text ->
                                val existingOnPage = session.textStamps.count {
                                    it.pageIndex == session.currentPageIndex
                                }
                                val stamp = createUiTextStamp(
                                    pageIndex = session.currentPageIndex,
                                    text = text,
                                    fontSizeSp = textFontSize.sizeSp,
                                    isBlueInk = textIsBlueInk,
                                    existingOnPageCount = existingOnPage,
                                )
                                onAddTextStamp(stamp)
                                selectedStampId = stamp.id
                            },
                            onToggleInkColor = { textIsBlueInk = !textIsBlueInk },
                            onCycleFontSize = { textFontSize = textFontSize.next() },
                            strings = fillSignStrings,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val sigActive = session.includeSignature && signatureBitmap != null
                            Surface(
                                onClick = {
                                    if (signatureBitmap == null) {
                                        onRedrawSignature()
                                    } else {
                                        onToggleIncludeSignature(!session.includeSignature)
                                    }
                                },
                                enabled = !isBusy,
                                shape = MaterialTheme.shapes.small,
                                color = if (sigActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    lokaColors.raised
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (sigActive) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    } else {
                                        lokaColors.hairline
                                    },
                                ),
                                modifier = Modifier.heightIn(min = 36.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Draw,
                                        contentDescription = null,
                                        tint = if (sigActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = if (signatureBitmap == null) {
                                            stringResource(R.string.fill_sign_draw_signature)
                                        } else {
                                            stringResource(R.string.fill_sign_toggle_signature)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sigActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            if (sigActive) {
                                Text(
                                    text = stringResource(R.string.sign_size_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = lokaColors.muted,
                                )
                                Slider(
                                    value = session.widthFraction,
                                    onValueChange = onUpdateWidth,
                                    valueRange = 0.14f..0.48f,
                                    enabled = !isBusy,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = lokaColors.hairline,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTextDialog) {
        FillSignTextStampDialog(
            initialText = "",
            initialIsBlueInk = textIsBlueInk,
            initialFontSize = textFontSize,
            isEditing = false,
            onDismiss = { showAddTextDialog = false },
            onConfirm = { text, sizeSp, isBlue ->
                showAddTextDialog = false
                textIsBlueInk = isBlue
                textFontSize = FillSignFontSize.fromSp(sizeSp)
                val existingOnPage = session.textStamps.count {
                    it.pageIndex == session.currentPageIndex
                }
                val stamp = createUiTextStamp(
                    pageIndex = session.currentPageIndex,
                    text = text,
                    fontSizeSp = sizeSp,
                    isBlueInk = isBlue,
                    existingOnPageCount = existingOnPage,
                )
                onAddTextStamp(stamp)
                selectedStampId = stamp.id
            },
            strings = fillSignStrings,
        )
    }

    val currentEditing = editingStamp
    if (currentEditing != null) {
        FillSignTextStampDialog(
            initialText = currentEditing.text,
            initialIsBlueInk = currentEditing.isBlueInk,
            initialFontSize = FillSignFontSize.fromSp(currentEditing.fontSizeSp),
            isEditing = true,
            onDismiss = { editingStamp = null },
            onConfirm = { text, sizeSp, isBlue ->
                editingStamp = null
                textIsBlueInk = isBlue
                textFontSize = FillSignFontSize.fromSp(sizeSp)
                onUpdateTextStamp(
                    currentEditing.copy(
                        text = text,
                        fontSizeSp = sizeSp,
                        isBlueInk = isBlue,
                    ),
                )
            },
            strings = fillSignStrings,
        )
    }
}
