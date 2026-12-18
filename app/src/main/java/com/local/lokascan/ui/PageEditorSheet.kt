package com.local.lokascan.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.lokascan.PageAdjustments
import com.local.lokascan.PageCropRect
import com.local.lokascan.PageFilter
import com.local.lokascan.PageImageProcessor
import com.local.lokascan.R
import com.local.lokascan.ScannedPage
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val EDITOR_PREVIEW_MAX_DIMENSION_PX = 960
private const val ZOOM_PREVIEW_MAX_DIMENSION_PX = 1600

private enum class PageEditorTab {
    FILTER,
    ADJUST,
    CROP,
}

private enum class CropDragHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    MOVE,
}

@Immutable
data class PageEditorLabels(
    val tabFilter: String,
    val tabAdjust: String,
    val tabCrop: String,
    val brightnessLabel: String,
    val contrastLabel: String,
    val resetAdjustments: String,
    val cropHint: String,
    val resetCrop: String,
    val applyAdjustmentsToAll: String,
)

@Composable
fun defaultPageEditorLabels(): PageEditorLabels {
    val context = LocalContext.current
    val isEnglish = context.resources.configuration.locales[0]?.language.equals("en", ignoreCase = true)
    return PageEditorLabels(
        tabFilter = stringResource(R.string.editor_filter_section),
        tabAdjust = if (isEnglish) "Adjust" else "Sesuaikan",
        tabCrop = if (isEnglish) "Crop" else "Potong",
        brightnessLabel = if (isEnglish) "Brightness" else "Kecerahan",
        contrastLabel = if (isEnglish) "Contrast" else "Kontras",
        resetAdjustments = stringResource(R.string.action_reset_features),
        cropHint = if (isEnglish) "Drag corners to crop" else "Geser sudut untuk memotong",
        resetCrop = if (isEnglish) "Reset crop" else "Reset potongan",
        applyAdjustmentsToAll = stringResource(R.string.action_apply_filter_all),
    )
}

private suspend fun loadEditorPageBitmap(
    context: Context,
    page: ScannedPage,
    maxDimensionPx: Int,
    filter: PageFilter,
    adjustments: PageAdjustments,
): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        PageImageProcessor.decodeTransformedBitmap(
            context = context,
            uri = page.uri,
            rotationDegrees = page.rotationDegrees,
            filter = filter,
            maxDimensionPx = maxDimensionPx,
            preferRgb565 = false,
            adjustments = adjustments,
        )?.asImageBitmap()
    }.getOrNull()
}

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
    adjustments: PageAdjustments = PageAdjustments.DEFAULT,
    onUpdateAdjustments: (PageAdjustments) -> Unit = {},
    onApplyAdjustmentsToAll: (() -> Unit)? = null,
    labels: PageEditorLabels = defaultPageEditorLabels(),
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pageNumber = remember(pageIndex) {
        String.format(Locale.US, "%02d", pageIndex + 1)
    }

    var activeTab by rememberSaveable(page.id) { mutableStateOf(PageEditorTab.FILTER) }
    var draftAdjustments by remember(page.id, adjustments) {
        mutableStateOf(adjustments.normalized())
    }
    var committedCropRect by remember(page.id, adjustments.cropRect) {
        mutableStateOf(adjustments.cropRect.normalized())
    }

    var fullOriginalPreview by remember(page.id, page.uri, page.rotationDegrees) {
        mutableStateOf<ImageBitmap?>(null)
    }
    val fullLocalFilterPreviews = remember(page.id, page.uri, page.rotationDegrees) {
        mutableStateMapOf<PageFilter, ImageBitmap>()
    }
    var croppedOriginalPreview by remember(page.id, page.uri, page.rotationDegrees, committedCropRect) {
        mutableStateOf<ImageBitmap?>(null)
    }
    val croppedLocalFilterPreviews = remember(page.id, page.uri, page.rotationDegrees, committedCropRect) {
        mutableStateMapOf<PageFilter, ImageBitmap>()
    }
    var showZoomPreview by rememberSaveable(page.id) { mutableStateOf(false) }

    // Always decode the full rotated ORIGINAL preview for instant GPU filters and crop overlay
    LaunchedEffect(page.id, page.uri, page.rotationDegrees) {
        val decoded = loadEditorPageBitmap(
            context = context,
            page = page,
            maxDimensionPx = EDITOR_PREVIEW_MAX_DIMENSION_PX,
            filter = PageFilter.ORIGINAL,
            adjustments = PageAdjustments.DEFAULT,
        )
        if (decoded != null) {
            fullOriginalPreview = decoded
        }
    }

    val usesLocalProcessing = PageImageProcessor.requiresLocalProcessing(page.filter)
    val hasCommittedCrop = !committedCropRect.isFullFrame

    // Decode cropped ORIGINAL preview when crop is active
    LaunchedEffect(page.id, page.uri, page.rotationDegrees, committedCropRect) {
        if (hasCommittedCrop) {
            val decoded = loadEditorPageBitmap(
                context = context,
                page = page,
                maxDimensionPx = EDITOR_PREVIEW_MAX_DIMENSION_PX,
                filter = PageFilter.ORIGINAL,
                adjustments = PageAdjustments(cropRect = committedCropRect),
            )
            if (decoded != null) {
                croppedOriginalPreview = decoded
            }
        }
    }

    // Decode & cache locally processed filter previews for full frame and active crop
    LaunchedEffect(page.id, page.uri, page.rotationDegrees, page.filter, committedCropRect, activeTab) {
        if (!usesLocalProcessing) return@LaunchedEffect
        val needFullFrame = activeTab == PageEditorTab.CROP || !hasCommittedCrop
        if (needFullFrame) {
            if (fullLocalFilterPreviews[page.filter] == null) {
                val processed = loadEditorPageBitmap(
                    context = context,
                    page = page,
                    maxDimensionPx = EDITOR_PREVIEW_MAX_DIMENSION_PX,
                    filter = page.filter,
                    adjustments = PageAdjustments.DEFAULT,
                )
                if (processed != null) {
                    fullLocalFilterPreviews[page.filter] = processed
                }
            }
        } else {
            if (croppedLocalFilterPreviews[page.filter] == null) {
                val processed = loadEditorPageBitmap(
                    context = context,
                    page = page,
                    maxDimensionPx = EDITOR_PREVIEW_MAX_DIMENSION_PX,
                    filter = page.filter,
                    adjustments = PageAdjustments(cropRect = committedCropRect),
                )
                if (processed != null) {
                    croppedLocalFilterPreviews[page.filter] = processed
                }
            }
        }
    }

    val combinedColorFilter = remember(page.filter, draftAdjustments.brightness, draftAdjustments.contrast) {
        PageImageProcessor.combinedColorMatrixValues(page.filter, draftAdjustments)?.let {
            ColorFilter.colorMatrix(ColorMatrix(it))
        }
    }
    val adjustmentOnlyColorFilter = remember(draftAdjustments.brightness, draftAdjustments.contrast) {
        PageImageProcessor.adjustmentColorMatrixValues(draftAdjustments)?.let {
            ColorFilter.colorMatrix(ColorMatrix(it))
        }
    }

    val isCropTab = activeTab == PageEditorTab.CROP
    val showingCropped = !isCropTab && hasCommittedCrop
    val processedPreview = if (!usesLocalProcessing) {
        null
    } else if (showingCropped) {
        croppedLocalFilterPreviews[page.filter]
    } else {
        fullLocalFilterPreviews[page.filter]
    }
    val basePreview = if (showingCropped) {
        croppedOriginalPreview ?: fullOriginalPreview
    } else {
        fullOriginalPreview
    }
    val displayedBitmap = processedPreview ?: basePreview
    val activeColorFilter = if (processedPreview != null) adjustmentOnlyColorFilter else combinedColorFilter

    fun commitAdjustments(next: PageAdjustments) {
        val normalized = next.normalized()
        draftAdjustments = normalized
        committedCropRect = normalized.cropRect
        onUpdateAdjustments(normalized)
    }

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

                // Live A4 preview card (tap to zoom in Filter/Adjust; interactive corner crop in Crop mode)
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
                            .then(
                                if (!isCropTab) {
                                    Modifier.clickable(
                                        enabled = displayedBitmap != null,
                                        onClickLabel = zoomLabel,
                                        role = Role.Button,
                                    ) {
                                        showZoomPreview = true
                                    }
                                } else {
                                    Modifier
                                },
                            ),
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
                            if (isCropTab) {
                                ManualCropOverlay(
                                    bitmapWidth = displayedBitmap.width,
                                    bitmapHeight = displayedBitmap.height,
                                    cropRect = draftAdjustments.cropRect,
                                    enabled = !isBusy,
                                    onCropChange = { updatedCrop ->
                                        draftAdjustments = draftAdjustments.copy(cropRect = updatedCrop)
                                    },
                                    onCropFinished = {
                                        commitAdjustments(draftAdjustments)
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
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

                Spacer(modifier = Modifier.height(12.dp))

                // Segmented mode switcher: Filter | Adjust | Crop
                EditorModeSegmentedBar(
                    activeTab = activeTab,
                    hasToneEdits = !draftAdjustments.hasDefaultTone,
                    hasCropEdits = !draftAdjustments.cropRect.isFullFrame,
                    labels = labels,
                    enabled = !isBusy,
                    onSelectTab = { nextTab ->
                        if (activeTab == PageEditorTab.CROP && nextTab != PageEditorTab.CROP) {
                            commitAdjustments(draftAdjustments)
                        }
                        activeTab = nextTab
                    },
                )

                Spacer(modifier = Modifier.height(12.dp))

                when (activeTab) {
                    PageEditorTab.FILTER -> {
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
                                    text = labels.tabFilter,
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
                    }

                    PageEditorTab.ADJUST -> {
                        ManualToneControls(
                            adjustments = draftAdjustments,
                            totalPages = totalPages,
                            isBusy = isBusy,
                            labels = labels,
                            onBrightnessChange = { value ->
                                draftAdjustments = draftAdjustments.copy(brightness = value)
                            },
                            onContrastChange = { value ->
                                draftAdjustments = draftAdjustments.copy(contrast = value)
                            },
                            onCommit = {
                                commitAdjustments(draftAdjustments)
                            },
                            onResetTone = {
                                commitAdjustments(
                                    draftAdjustments.copy(
                                        brightness = 0f,
                                        contrast = 1f,
                                    ),
                                )
                            },
                            onApplyAdjustmentsToAll = onApplyAdjustmentsToAll?.let { applyAll ->
                                {
                                    commitAdjustments(draftAdjustments)
                                    applyAll()
                                }
                            },
                        )
                    }

                    PageEditorTab.CROP -> {
                        ManualCropControls(
                            cropRect = draftAdjustments.cropRect,
                            isBusy = isBusy,
                            labels = labels,
                            onResetCrop = {
                                commitAdjustments(
                                    draftAdjustments.copy(cropRect = PageCropRect.FULL),
                                )
                            },
                        )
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
                    icon = Icons.AutoMirrored.Outlined.RotateRight,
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
            adjustments = draftAdjustments,
            initialBitmap = displayedBitmap,
            initialColorFilter = activeColorFilter,
            onDismiss = { showZoomPreview = false },
        )
    }
}

@Composable
private fun EditorModeSegmentedBar(
    activeTab: PageEditorTab,
    hasToneEdits: Boolean,
    hasCropEdits: Boolean,
    labels: PageEditorLabels,
    enabled: Boolean,
    onSelectTab: (PageEditorTab) -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = lokaColors.raised,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EditorModeSegment(
                label = labels.tabFilter,
                isSelected = activeTab == PageEditorTab.FILTER,
                showIndicator = false,
                enabled = enabled,
                onClick = { onSelectTab(PageEditorTab.FILTER) },
                modifier = Modifier.weight(1f),
            )
            EditorModeSegment(
                label = labels.tabAdjust,
                isSelected = activeTab == PageEditorTab.ADJUST,
                showIndicator = hasToneEdits,
                enabled = enabled,
                onClick = { onSelectTab(PageEditorTab.ADJUST) },
                modifier = Modifier.weight(1f),
            )
            EditorModeSegment(
                label = labels.tabCrop,
                isSelected = activeTab == PageEditorTab.CROP,
                showIndicator = hasCropEdits,
                enabled = enabled,
                onClick = { onSelectTab(PageEditorTab.CROP) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EditorModeSegment(
    label: String,
    isSelected: Boolean,
    showIndicator: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(9.dp),
        color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        border = if (isSelected) {
            BorderStroke(1.dp, lokaColors.hairline)
        } else {
            null
        },
        modifier = modifier
            .heightIn(min = 40.dp)
            .semantics { selected = isSelected },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (showIndicator) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun ManualToneControls(
    adjustments: PageAdjustments,
    totalPages: Int,
    isBusy: Boolean,
    labels: PageEditorLabels,
    onBrightnessChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onCommit: () -> Unit,
    onResetTone: () -> Unit,
    onApplyAdjustmentsToAll: (() -> Unit)?,
) {
    val lokaColors = LokaTheme.colors
    val brightnessPercent = (adjustments.brightness * 100f).roundToInt()
    val brightnessText = if (brightnessPercent > 0) "+$brightnessPercent%" else "$brightnessPercent%"
    val contrastText = "${(adjustments.contrast * 100f).roundToInt()}%"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (totalPages > 1 && onApplyAdjustmentsToAll != null) {
                TextButton(
                    onClick = onApplyAdjustmentsToAll,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 36.dp),
                ) {
                    Text(
                        text = labels.applyAdjustmentsToAll,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isBusy) {
                            lokaColors.muted.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(1.dp))
            }

            TextButton(
                onClick = onResetTone,
                enabled = !isBusy && !adjustments.hasDefaultTone,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 36.dp),
            ) {
                Text(
                    text = labels.resetAdjustments,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isBusy || adjustments.hasDefaultTone) {
                        lokaColors.muted.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = labels.brightnessLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = brightnessText,
                style = LokaMonoTabularStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Slider(
            value = adjustments.brightness.coerceIn(
                PageAdjustments.MIN_BRIGHTNESS,
                PageAdjustments.MAX_BRIGHTNESS,
            ),
            onValueChange = onBrightnessChange,
            onValueChangeFinished = onCommit,
            valueRange = PageAdjustments.MIN_BRIGHTNESS..PageAdjustments.MAX_BRIGHTNESS,
            enabled = !isBusy,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = lokaColors.hairline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = labels.contrastLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = contrastText,
                style = LokaMonoTabularStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Slider(
            value = adjustments.contrast.coerceIn(
                PageAdjustments.MIN_CONTRAST,
                PageAdjustments.MAX_CONTRAST,
            ),
            onValueChange = onContrastChange,
            onValueChangeFinished = onCommit,
            valueRange = PageAdjustments.MIN_CONTRAST..PageAdjustments.MAX_CONTRAST,
            enabled = !isBusy,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = lokaColors.hairline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ManualCropControls(
    cropRect: PageCropRect,
    isBusy: Boolean,
    labels: PageEditorLabels,
    onResetCrop: () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val widthPct = (cropRect.width * 100f).roundToInt()
    val heightPct = (cropRect.height * 100f).roundToInt()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = labels.cropHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!cropRect.isFullFrame) {
                Text(
                    text = "$widthPct% x $heightPct%",
                    style = LokaMonoTabularStyle,
                    color = lokaColors.muted,
                )
            }
        }

        TextButton(
            onClick = onResetCrop,
            enabled = !isBusy && !cropRect.isFullFrame,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.heightIn(min = 36.dp),
        ) {
            Text(
                text = labels.resetCrop,
                style = MaterialTheme.typography.labelMedium,
                color = if (isBusy || cropRect.isFullFrame) {
                    lokaColors.muted.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
    }
}

@Composable
private fun ManualCropOverlay(
    bitmapWidth: Int,
    bitmapHeight: Int,
    cropRect: PageCropRect,
    enabled: Boolean,
    onCropChange: (PageCropRect) -> Unit,
    onCropFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 36.dp.toPx() }
    val handleRadiusPx = with(density) { 7.dp.toPx() }
    val activeHandleRadiusPx = with(density) { 9.dp.toPx() }
    val bracketLenPx = with(density) { 16.dp.toPx() }
    val borderStrokePx = with(density) { 1.5.dp.toPx() }
    val bracketStrokePx = with(density) { 3.dp.toPx() }
    val gridStrokePx = with(density) { 1.dp.toPx() }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var activeHandle by remember { mutableStateOf<CropDragHandle?>(null) }

    val latestCrop by rememberUpdatedState(cropRect.normalized())
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnCropChange by rememberUpdatedState(onCropChange)
    val latestOnCropFinished by rememberUpdatedState(onCropFinished)
    val latestContainerSize by rememberUpdatedState(containerSize)

    fun computeImageFrame(size: IntSize): FloatArray? {
        if (size.width <= 0 || size.height <= 0 || bitmapWidth <= 0 || bitmapHeight <= 0) {
            return null
        }
        val scale = minOf(
            size.width.toFloat() / bitmapWidth.toFloat(),
            size.height.toFloat() / bitmapHeight.toFloat(),
        )
        val drawnW = bitmapWidth * scale
        val drawnH = bitmapHeight * scale
        val drawnLeft = (size.width - drawnW) / 2f
        val drawnTop = (size.height - drawnH) / 2f
        return floatArrayOf(drawnLeft, drawnTop, drawnW, drawnH)
    }

    Box(
        modifier = modifier
            .onSizeChanged { containerSize = it }
            .pointerInput(bitmapWidth, bitmapHeight) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (!latestEnabled) return@detectDragGestures
                        val frame = computeImageFrame(latestContainerSize) ?: return@detectDragGestures
                        val imgL = frame[0]
                        val imgT = frame[1]
                        val imgW = frame[2]
                        val imgH = frame[3]
                        val rect = latestCrop

                        val cropL = imgL + rect.left * imgW
                        val cropT = imgT + rect.top * imgH
                        val cropR = imgL + rect.right * imgW
                        val cropB = imgT + rect.bottom * imgH

                        val corners = listOf(
                            CropDragHandle.TOP_LEFT to Offset(cropL, cropT),
                            CropDragHandle.TOP_RIGHT to Offset(cropR, cropT),
                            CropDragHandle.BOTTOM_LEFT to Offset(cropL, cropB),
                            CropDragHandle.BOTTOM_RIGHT to Offset(cropR, cropB),
                        )
                        val nearestCorner = corners
                            .map { (handle, pt) ->
                                handle to hypot(
                                    (startOffset.x - pt.x).toDouble(),
                                    (startOffset.y - pt.y).toDouble(),
                                ).toFloat()
                            }
                            .minByOrNull { it.second }

                        activeHandle = when {
                            nearestCorner != null && nearestCorner.second <= hitRadiusPx -> nearestCorner.first
                            startOffset.x in cropL..cropR && startOffset.y in cropT..cropB -> CropDragHandle.MOVE
                            else -> null
                        }
                    },
                    onDrag = { change, dragAmount ->
                        val handle = activeHandle ?: return@detectDragGestures
                        if (!latestEnabled) return@detectDragGestures
                        val frame = computeImageFrame(latestContainerSize) ?: return@detectDragGestures
                        val imgW = frame[2].coerceAtLeast(1f)
                        val imgH = frame[3].coerceAtLeast(1f)
                        change.consume()

                        val dx = dragAmount.x / imgW
                        val dy = dragAmount.y / imgH
                        val minSize = PageCropRect.MIN_CROP_SIZE
                        val r = latestCrop

                        val updated = when (handle) {
                            CropDragHandle.TOP_LEFT -> r.copy(
                                left = (r.left + dx).coerceIn(0f, r.right - minSize),
                                top = (r.top + dy).coerceIn(0f, r.bottom - minSize),
                            )
                            CropDragHandle.TOP_RIGHT -> r.copy(
                                right = (r.right + dx).coerceIn(r.left + minSize, 1f),
                                top = (r.top + dy).coerceIn(0f, r.bottom - minSize),
                            )
                            CropDragHandle.BOTTOM_LEFT -> r.copy(
                                left = (r.left + dx).coerceIn(0f, r.right - minSize),
                                bottom = (r.bottom + dy).coerceIn(r.top + minSize, 1f),
                            )
                            CropDragHandle.BOTTOM_RIGHT -> r.copy(
                                right = (r.right + dx).coerceIn(r.left + minSize, 1f),
                                bottom = (r.bottom + dy).coerceIn(r.top + minSize, 1f),
                            )
                            CropDragHandle.MOVE -> {
                                val clampedDx = dx.coerceIn(-r.left, 1f - r.right)
                                val clampedDy = dy.coerceIn(-r.top, 1f - r.bottom)
                                PageCropRect(
                                    left = r.left + clampedDx,
                                    top = r.top + clampedDy,
                                    right = r.right + clampedDx,
                                    bottom = r.bottom + clampedDy,
                                )
                            }
                        }
                        latestOnCropChange(updated)
                    },
                    onDragEnd = {
                        if (activeHandle != null) {
                            activeHandle = null
                            latestOnCropFinished()
                        }
                    },
                    onDragCancel = {
                        if (activeHandle != null) {
                            activeHandle = null
                            latestOnCropFinished()
                        }
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frame = computeImageFrame(
                IntSize(size.width.roundToInt(), size.height.roundToInt()),
            ) ?: return@Canvas
            val imgL = frame[0]
            val imgT = frame[1]
            val imgW = frame[2]
            val imgH = frame[3]
            val rect = cropRect.normalized()

            val cropL = imgL + rect.left * imgW
            val cropT = imgT + rect.top * imgH
            val cropR = imgL + rect.right * imgW
            val cropB = imgT + rect.bottom * imgH
            val cropW = (cropR - cropL).coerceAtLeast(1f)
            val cropH = (cropB - cropT).coerceAtLeast(1f)

            val scrimColor = Color.Black.copy(alpha = 0.52f)
            // Top dim band
            if (cropT > imgT) {
                drawRect(
                    color = scrimColor,
                    topLeft = Offset(imgL, imgT),
                    size = Size(imgW, cropT - imgT),
                )
            }
            // Bottom dim band
            if (cropB < imgT + imgH) {
                drawRect(
                    color = scrimColor,
                    topLeft = Offset(imgL, cropB),
                    size = Size(imgW, (imgT + imgH) - cropB),
                )
            }
            // Left dim band
            if (cropL > imgL) {
                drawRect(
                    color = scrimColor,
                    topLeft = Offset(imgL, cropT),
                    size = Size(cropL - imgL, cropH),
                )
            }
            // Right dim band
            if (cropR < imgL + imgW) {
                drawRect(
                    color = scrimColor,
                    topLeft = Offset(cropR, cropT),
                    size = Size((imgL + imgW) - cropR, cropH),
                )
            }

            // Rule-of-thirds guides
            val gridColor = Color.White.copy(alpha = 0.35f)
            for (step in 1..2) {
                val gx = cropL + cropW * (step / 3f)
                val gy = cropT + cropH * (step / 3f)
                drawLine(gridColor, Offset(gx, cropT), Offset(gx, cropB), strokeWidth = gridStrokePx)
                drawLine(gridColor, Offset(cropL, gy), Offset(cropR, gy), strokeWidth = gridStrokePx)
            }

            // Outer crop border
            drawRect(
                color = Color.White,
                topLeft = Offset(cropL, cropT),
                size = Size(cropW, cropH),
                style = Stroke(width = borderStrokePx),
            )

            // Corner L-brackets
            val bLen = minOf(bracketLenPx, cropW * 0.35f, cropH * 0.35f)
            // Top-left
            drawLine(primaryColor, Offset(cropL, cropT), Offset(cropL + bLen, cropT), bracketStrokePx, StrokeCap.Round)
            drawLine(primaryColor, Offset(cropL, cropT), Offset(cropL, cropT + bLen), bracketStrokePx, StrokeCap.Round)
            // Top-right
            drawLine(primaryColor, Offset(cropR, cropT), Offset(cropR - bLen, cropT), bracketStrokePx, StrokeCap.Round)
            drawLine(primaryColor, Offset(cropR, cropT), Offset(cropR, cropT + bLen), bracketStrokePx, StrokeCap.Round)
            // Bottom-left
            drawLine(primaryColor, Offset(cropL, cropB), Offset(cropL + bLen, cropB), bracketStrokePx, StrokeCap.Round)
            drawLine(primaryColor, Offset(cropL, cropB), Offset(cropL, cropB - bLen), bracketStrokePx, StrokeCap.Round)
            // Bottom-right
            drawLine(primaryColor, Offset(cropR, cropB), Offset(cropR - bLen, cropB), bracketStrokePx, StrokeCap.Round)
            drawLine(primaryColor, Offset(cropR, cropB), Offset(cropR, cropB - bLen), bracketStrokePx, StrokeCap.Round)

            // Corner grip dots
            val cornerCenters = listOf(
                CropDragHandle.TOP_LEFT to Offset(cropL, cropT),
                CropDragHandle.TOP_RIGHT to Offset(cropR, cropT),
                CropDragHandle.BOTTOM_LEFT to Offset(cropL, cropB),
                CropDragHandle.BOTTOM_RIGHT to Offset(cropR, cropB),
            )
            for ((handle, center) in cornerCenters) {
                val r = if (activeHandle == handle) activeHandleRadiusPx else handleRadiusPx
                drawCircle(color = Color.White, radius = r, center = center)
                drawCircle(
                    color = primaryColor,
                    radius = r,
                    center = center,
                    style = Stroke(width = borderStrokePx * 1.4f),
                )
            }
        }
    }
}

@Composable
private fun ZoomablePreviewDialog(
    page: ScannedPage,
    pageNumber: String,
    adjustments: PageAdjustments,
    initialBitmap: ImageBitmap,
    initialColorFilter: ColorFilter?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cropRect = adjustments.cropRect.normalized()
    var highResBitmap by remember(page.id, page.uri, page.rotationDegrees, page.filter, cropRect) {
        mutableStateOf<ImageBitmap?>(null)
    }

    val usesLocalProcessing = PageImageProcessor.requiresLocalProcessing(page.filter)

    LaunchedEffect(page.id, page.uri, page.rotationDegrees, page.filter, cropRect) {
        val decoded = loadEditorPageBitmap(
            context = context,
            page = page,
            maxDimensionPx = ZOOM_PREVIEW_MAX_DIMENSION_PX,
            filter = if (usesLocalProcessing) page.filter else PageFilter.ORIGINAL,
            adjustments = PageAdjustments(cropRect = cropRect),
        )
        if (decoded != null) {
            highResBitmap = decoded
        }
    }

    val highResColorFilter = remember(page.filter, usesLocalProcessing, adjustments.brightness, adjustments.contrast) {
        val values = if (usesLocalProcessing) {
            PageImageProcessor.adjustmentColorMatrixValues(adjustments)
        } else {
            PageImageProcessor.combinedColorMatrixValues(page.filter, adjustments)
        }
        values?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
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
