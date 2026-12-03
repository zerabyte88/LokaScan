package com.local.lokascan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.lokascan.PageFilter
import com.local.lokascan.PageImageProcessor
import com.local.lokascan.R
import com.local.lokascan.ScannedPage
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.util.Locale

private const val EDITOR_PREVIEW_MAX_DIMENSION_PX = 960
private const val ZOOM_PREVIEW_MAX_DIMENSION_PX = 1600

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PageEditorBottomSheet(
    page: ScannedPage,
    pageIndex: Int,
    totalPages: Int,
    isBusy: Boolean,
    onSelectFilter: (PageFilter) -> Unit,
    onApplyFilterToAll: () -> Unit,
    onRotate: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onExportJpeg: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pageNumber = remember(pageIndex) {
        String.format(Locale.US, "%02d", pageIndex + 1)
    }

    var originalPreview by remember(page.id, page.uri, page.rotationDegrees) {
        mutableStateOf<ImageBitmap?>(null)
    }
    val localFilterPreviews = remember(page.id, page.uri, page.rotationDegrees) {
        mutableStateMapOf<PageFilter, ImageBitmap>()
    }
    var showZoomPreview by rememberSaveable(page.id) { mutableStateOf(false) }

    // Always decode the base ORIGINAL preview for instant GPU ColorMatrix filters & fallback
    LaunchedEffect(page.id, page.uri, page.rotationDegrees) {
        val decoded = loadTransformedPageBitmap(
            context = context,
            page = page,
            maxDimensionPx = EDITOR_PREVIEW_MAX_DIMENSION_PX,
            filter = PageFilter.ORIGINAL,
        )
        if (decoded != null) {
            originalPreview = decoded
        }
    }

    val usesLocalProcessing = PageImageProcessor.requiresLocalProcessing(page.filter)

    // Decode & cache locally processed filter previews per (page.id, uri, rotationDegrees)
    LaunchedEffect(page.id, page.uri, page.rotationDegrees, page.filter) {
        if (usesLocalProcessing && localFilterPreviews[page.filter] == null) {
            val processed = loadTransformedPageBitmap(
                context = context,
                page = page,
                maxDimensionPx = EDITOR_PREVIEW_MAX_DIMENSION_PX,
                filter = page.filter,
            )
            if (processed != null) {
                localFilterPreviews[page.filter] = processed
            }
        }
    }

    val previewColorFilter = remember(page.filter) {
        PageImageProcessor.filterColorMatrixValues(page.filter)?.let {
            ColorFilter.colorMatrix(ColorMatrix(it))
        }
    }

    val processedPreview = if (usesLocalProcessing) localFilterPreviews[page.filter] else null
    val displayedBitmap = processedPreview ?: originalPreview
    val activeColorFilter = if (processedPreview != null) null else previewColorFilter

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(lokaColors.muted.copy(alpha = 0.35f)),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_page_title, pageNumber),
                            style = MaterialTheme.typography.titleLarge.withTabularFigures(),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        if (page.rotationDegrees != 0) {
                            Text(
                                text = stringResource(R.string.editor_rotation_format, page.rotationDegrees),
                                style = LokaMonoTabularStyle,
                                color = lokaColors.muted,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                HorizontalDivider(
                    thickness = 1.dp,
                    color = lokaColors.hairline,
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Live A4 preview card (tap to open zoomable fullscreen preview)
                val zoomLabel = stringResource(R.string.action_zoom_preview)
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 180.dp, max = 300.dp)
                            .aspectRatio(A4_ASPECT_RATIO)
                            .clip(RoundedCornerShape(12.dp))
                            .background(lokaColors.raised)
                            .border(
                                width = 1.dp,
                                color = lokaColors.hairline,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable(
                                enabled = displayedBitmap != null,
                                onClickLabel = zoomLabel,
                                role = Role.Button,
                            ) {
                                showZoomPreview = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (displayedBitmap != null) {
                            Image(
                                bitmap = displayedBitmap,
                                contentDescription = stringResource(R.string.cd_page_preview, pageNumber),
                                contentScale = ContentScale.Fit,
                                colorFilter = activeColorFilter,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, lokaColors.hairline),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .size(32.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.ZoomIn,
                                        contentDescription = zoomLabel,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = stringResource(R.string.cd_page_preview, pageNumber),
                                tint = lokaColors.muted,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Filter option strip (horizontally scrollable for 6 filters and 2.0x text scale)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.editor_filter_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = lokaColors.muted,
                            modifier = Modifier.weight(1f),
                        )
                        if (totalPages > 1) {
                            TextButton(
                                onClick = onApplyFilterToAll,
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 36.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_apply_filter_all),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isBusy) {
                                        lokaColors.muted.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PageFilter.entries.forEach { filter ->
                            FilterOptionChip(
                                label = filterLabel(filter),
                                isSelected = page.filter == filter,
                                enabled = !isBusy,
                                onClick = { onSelectFilter(filter) },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = lokaColors.hairline,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Compact icon-only action bar pinned above Done
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorActionTile(
                    icon = Icons.Outlined.RotateRight,
                    label = stringResource(R.string.action_rotate),
                    enabled = !isBusy,
                    isDestructive = false,
                    onClick = onRotate,
                    modifier = Modifier.weight(1f),
                )
                EditorActionTile(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    label = stringResource(R.string.action_move_left),
                    enabled = !isBusy && pageIndex > 0,
                    isDestructive = false,
                    onClick = onMoveLeft,
                    modifier = Modifier.weight(1f),
                )
                EditorActionTile(
                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    label = stringResource(R.string.action_move_right),
                    enabled = !isBusy && pageIndex < totalPages - 1,
                    isDestructive = false,
                    onClick = onMoveRight,
                    modifier = Modifier.weight(1f),
                )
                EditorActionTile(
                    icon = Icons.Outlined.Image,
                    label = stringResource(R.string.action_export_jpeg),
                    enabled = !isBusy,
                    isDestructive = false,
                    onClick = onExportJpeg,
                    modifier = Modifier.weight(1f),
                )
                EditorActionTile(
                    icon = Icons.Outlined.DeleteOutline,
                    label = stringResource(R.string.action_delete),
                    enabled = !isBusy,
                    isDestructive = true,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onDismiss,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_done),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }

    if (showZoomPreview && displayedBitmap != null) {
        ZoomablePreviewDialog(
            page = page,
            pageNumber = pageNumber,
            initialBitmap = displayedBitmap,
            initialColorFilter = activeColorFilter,
            onDismiss = { showZoomPreview = false },
        )
    }
}

@Composable
private fun ZoomablePreviewDialog(
    page: ScannedPage,
    pageNumber: String,
    initialBitmap: ImageBitmap,
    initialColorFilter: ColorFilter?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var highResBitmap by remember(page.id, page.uri, page.rotationDegrees, page.filter) {
        mutableStateOf<ImageBitmap?>(null)
    }

    val usesLocalProcessing = PageImageProcessor.requiresLocalProcessing(page.filter)

    LaunchedEffect(page.id, page.uri, page.rotationDegrees, page.filter) {
        val decoded = loadTransformedPageBitmap(
            context = context,
            page = page,
            maxDimensionPx = ZOOM_PREVIEW_MAX_DIMENSION_PX,
            filter = if (usesLocalProcessing) page.filter else PageFilter.ORIGINAL,
        )
        if (decoded != null) {
            highResBitmap = decoded
        }
    }

    val highResColorFilter = remember(page.filter, usesLocalProcessing) {
        if (usesLocalProcessing) {
            null
        } else {
            PageImageProcessor.filterColorMatrixValues(page.filter)?.let {
                ColorFilter.colorMatrix(ColorMatrix(it))
            }
        }
    }

    val renderedBitmap = highResBitmap ?: initialBitmap
    val renderedColorFilter = if (highResBitmap != null) highResColorFilter else initialColorFilter

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(candidate: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize.width <= 0 || containerSize.height <= 0) {
            return Offset.Zero
        }
        val maxX = (containerSize.width * (targetScale - 1f)) / 2f
        val maxY = (containerSize.height * (targetScale - 1f)) / 2f
        return Offset(
            x = candidate.x.coerceIn(-maxX, maxX),
            y = candidate.y.coerceIn(-maxY, maxY),
        )
    }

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
                .background(Color.Black.copy(alpha = 0.94f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                    offset = Offset.Zero
                                }
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale <= 1f) {
                                Offset.Zero
                            } else {
                                clampOffset(offset + pan, newScale)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = renderedBitmap,
                    contentDescription = stringResource(R.string.cd_page_preview, pageNumber),
                    contentScale = ContentScale.Fit,
                    colorFilter = renderedColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 64.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.56f),
                ) {
                    Text(
                        text = stringResource(R.string.editor_page_title, pageNumber),
                        style = MaterialTheme.typography.titleSmall.withTabularFigures(),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun filterLabel(filter: PageFilter): String = when (filter) {
    PageFilter.ORIGINAL -> stringResource(R.string.filter_original)
    PageFilter.COLOR_ENHANCE -> stringResource(R.string.filter_color_enhance)
    PageFilter.GRAYSCALE -> stringResource(R.string.filter_grayscale)
    PageFilter.DOCUMENT_CONTRAST -> stringResource(R.string.filter_document)
    PageFilter.BLACK_AND_WHITE -> stringResource(R.string.filter_black_and_white)
    PageFilter.WARM_PAPER -> stringResource(R.string.filter_warm_paper)
}

@Composable
private fun FilterOptionChip(
    label: String,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) MaterialTheme.colorScheme.surface else lokaColors.raised,
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                lokaColors.hairline
            },
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { selected = isSelected },
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun EditorActionTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    isDestructive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors
    val contentTint = when {
        !enabled -> lokaColors.muted.copy(alpha = 0.45f)
        isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = contentTint,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
