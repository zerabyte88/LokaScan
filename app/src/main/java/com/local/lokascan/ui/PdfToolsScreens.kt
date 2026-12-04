package com.local.lokascan.ui

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.local.lokascan.ExistingPdfPage
import com.local.lokascan.MergePdfItem
import com.local.lokascan.PdfToolsEngine
import com.local.lokascan.R
import com.local.lokascan.ReorderPdfSession
import com.local.lokascan.formatFileSizeBytes
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PDF_THUMBNAIL_MAX_DIMENSION_PX = 480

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
                icon = Icons.Outlined.MergeType,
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
                        imageVector = Icons.Outlined.RotateRight,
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
): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        PdfToolsEngine.renderPdfPageThumbnail(
            context = context,
            pdfUri = sourceUri,
            pageIndex = originalPageIndex,
            extraRotationDegrees = extraRotationDegrees,
            maxDimensionPx = PDF_THUMBNAIL_MAX_DIMENSION_PX,
        )?.asImageBitmap()
    }.getOrNull()
}
