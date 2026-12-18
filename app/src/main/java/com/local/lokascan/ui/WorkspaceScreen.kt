package com.local.lokascan.ui

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.BrandingWatermark
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.local.lokascan.DEFAULT_AVAILABLE_FEATURES
import com.local.lokascan.DEFAULT_HOME_FEATURES
import com.local.lokascan.HomeFeature
import com.local.lokascan.MAX_HOME_FEATURES
import com.local.lokascan.MIME_DOCX
import com.local.lokascan.PageAdjustments
import com.local.lokascan.PageFilter
import com.local.lokascan.PageImageProcessor
import com.local.lokascan.R
import com.local.lokascan.RecentExport
import com.local.lokascan.ScanUiState
import com.local.lokascan.ScannedPage
import com.local.lokascan.displayLabel
import com.local.lokascan.filterRecentExports
import com.local.lokascan.insertHomeFeatureAt
import com.local.lokascan.removeHomeFeature
import com.local.lokascan.reorderHomeFeature
import com.local.lokascan.replaceHomeFeatureAt
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaScanEasing
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal const val A4_ASPECT_RATIO = 0.707f
private const val THUMBNAIL_MAX_DIMENSION_PX = 640
private const val HOME_RECENTS_PREVIEW_LIMIT = 5

@Composable
fun LokaTopBar(
    hasScan: Boolean,
    isBusy: Boolean,
    onAddPages: () -> Unit,
    onRescan: () -> Unit,
    onClearSession: () -> Unit,
    onOpenSettings: () -> Unit,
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
                .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (hasScan) {
                    IconButton(
                        onClick = onAddPages,
                        enabled = !isBusy,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.action_add_pages),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        onClick = onRescan,
                        enabled = !isBusy,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.action_rescan),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        onClick = onClearSession,
                        enabled = !isBusy,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.action_clear_session),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = lokaColors.hairline,
        )
    }
}

@Composable
fun BusyProgressStrip(
    label: String,
    progressCurrent: Int? = null,
    progressTotal: Int? = null,
    onCancel: (() -> Unit)? = null,
) {
    val lokaColors = LokaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(lokaColors.raised),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.withTabularFigures(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onCancel != null) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        if (progressCurrent != null && progressTotal != null && progressTotal > 0) {
            val fraction = (progressCurrent.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = lokaColors.hairline,
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = lokaColors.hairline,
            )
        }
    }
}

@Composable
fun ErrorNoticeBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.24f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_dismiss_message),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

internal fun HomeFeature.icon(): ImageVector = when (this) {
    HomeFeature.WATERMARK -> Icons.AutoMirrored.Outlined.BrandingWatermark
    HomeFeature.ID_CARD -> Icons.Outlined.Badge
    HomeFeature.PDF_TO_IMAGES -> Icons.Outlined.PhotoLibrary
    HomeFeature.EXTRACT_TEXT -> Icons.AutoMirrored.Outlined.TextSnippet
    HomeFeature.MERGE_PDF -> Icons.AutoMirrored.Outlined.MergeType
    HomeFeature.REORDER_PDF -> Icons.Outlined.GridView
    HomeFeature.COMPRESS_PDF -> Icons.Outlined.Compress
    HomeFeature.PDF_TO_WORD -> Icons.AutoMirrored.Outlined.Article
    HomeFeature.PROTECT_PDF -> Icons.Outlined.Lock
    HomeFeature.SIGN_PDF -> Icons.Outlined.Draw
    HomeFeature.UNLOCK_PDF -> Icons.Outlined.LockOpen
    HomeFeature.SPLIT_PDF -> Icons.Outlined.ContentCut
    HomeFeature.REDACT_PDF -> Icons.Outlined.VisibilityOff
    HomeFeature.SANITIZE_PDF -> Icons.Outlined.CleaningServices
    HomeFeature.PAGE_NUMBERS_PDF -> Icons.Outlined.Tag
}

internal fun HomeFeature.labelRes(): Int = when (this) {
    HomeFeature.WATERMARK -> R.string.quick_tool_watermark
    HomeFeature.ID_CARD -> R.string.quick_tool_id_card
    HomeFeature.PDF_TO_IMAGES -> R.string.quick_tool_pdf_to_images
    HomeFeature.EXTRACT_TEXT -> R.string.quick_tool_extract_text
    HomeFeature.MERGE_PDF -> R.string.quick_tool_merge_pdf
    HomeFeature.REORDER_PDF -> R.string.quick_tool_reorder_pdf
    HomeFeature.COMPRESS_PDF -> R.string.quick_tool_compress_pdf
    HomeFeature.PDF_TO_WORD -> R.string.quick_tool_pdf_to_word
    HomeFeature.PROTECT_PDF -> R.string.quick_tool_protect_pdf
    HomeFeature.SIGN_PDF -> R.string.quick_tool_sign_pdf
    HomeFeature.UNLOCK_PDF -> R.string.quick_tool_unlock_pdf
    HomeFeature.SPLIT_PDF -> R.string.quick_tool_split_pdf
    HomeFeature.REDACT_PDF -> R.string.quick_tool_redact_pdf
    HomeFeature.SANITIZE_PDF -> R.string.quick_tool_sanitize_pdf
    HomeFeature.PAGE_NUMBERS_PDF -> R.string.quick_tool_page_numbers_pdf
}

@Composable
fun EmptyScanWorkspace(
    homeFeatures: List<HomeFeature>,
    recentExports: List<RecentExport>,
    isBusy: Boolean,
    onFeatureClick: (HomeFeature) -> Unit,
    onOpenAllFeatures: () -> Unit,
    onOpenAllRecents: () -> Unit,
    onOpenRecentExport: (RecentExport) -> Unit,
    onShareRecentExport: (RecentExport) -> Unit,
    onRemoveRecentExport: (RecentExport) -> Unit,
    onClearRecentExports: () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val homeRecents = remember(recentExports) {
        recentExports.take(HOME_RECENTS_PREVIEW_LIMIT)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Features header with ">" chevron to open All Features & customization
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(
                        enabled = !isBusy,
                        role = Role.Button,
                        onClick = onOpenAllFeatures,
                    )
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_features_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = lokaColors.muted,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.action_view_all_features),
                    tint = lokaColors.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Unified 4-column Features panel card (Option 3)
        if (homeFeatures.isNotEmpty()) {
            FeaturesGridPanel(
                features = homeFeatures,
                enabled = !isBusy,
                onFeatureClick = onFeatureClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
        }

        // Recents header with ">" chevron to open full history
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 14.dp,
                    end = 4.dp,
                    top = if (homeFeatures.isNotEmpty()) 12.dp else 4.dp,
                    bottom = 2.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(
                        enabled = !isBusy,
                        role = Role.Button,
                        onClick = onOpenAllRecents,
                    )
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.recent_exports_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = lokaColors.muted,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.action_view_all_recents),
                    tint = lokaColors.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (recentExports.isNotEmpty()) {
                TextButton(
                    onClick = onClearRecentExports,
                    enabled = !isBusy,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_clear_recent),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isBusy) {
                            lokaColors.muted.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                }
            }
        }

        if (homeRecents.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 2.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                items(
                    items = homeRecents,
                    key = { it.uri },
                ) { item ->
                    RecentExportRow(
                        item = item,
                        enabled = !isBusy,
                        onOpen = { onOpenRecentExport(item) },
                        onShare = { onShareRecentExport(item) },
                        onRemove = { onRemoveRecentExport(item) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        } else {
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PaperStackIllustration()

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.empty_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 280.dp),
                )
            }
        }
    }
}

@Composable
private fun FeaturesGridPanel(
    features: List<HomeFeature>,
    enabled: Boolean,
    onFeatureClick: (HomeFeature) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            features.chunked(4).forEach { rowTools ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    rowTools.forEach { feature ->
                        QuickToolGridItem(
                            icon = feature.icon(),
                            label = stringResource(feature.labelRes()),
                            enabled = enabled,
                            onClick = { onFeatureClick(feature) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - rowTools.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private enum class FeatureDragZone {
    PINNED,
    AVAILABLE,
}

private data class ActiveFeatureDrag(
    val feature: HomeFeature,
    val fromZone: FeatureDragZone,
    val pointerRootPos: Offset,
    val tileSizePx: IntSize,
    val hoverZone: FeatureDragZone,
    val hoverTargetFeature: HomeFeature? = null,
)

@Composable
fun AllFeaturesScreen(
    pinnedFeatures: List<HomeFeature>,
    availableFeatures: List<HomeFeature>,
    isBusy: Boolean,
    onFeatureClick: (HomeFeature) -> Unit,
    onUpdateFeatureLayout: (List<HomeFeature>, List<HomeFeature>) -> Unit,
    onResetFeatures: () -> Unit,
    onBack: () -> Unit,
    bannerContent: @Composable () -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val showReset = pinnedFeatures != DEFAULT_HOME_FEATURES ||
        availableFeatures != DEFAULT_AVAILABLE_FEATURES

    var activeDrag by remember { mutableStateOf<ActiveFeatureDrag?>(null) }
    var workspaceRootPos by remember { mutableStateOf(Offset.Zero) }
    var pinnedZoneBounds by remember { mutableStateOf<Rect?>(null) }
    var availableZoneBounds by remember { mutableStateOf<Rect?>(null) }
    val pinnedTileBounds = remember { mutableStateMapOf<HomeFeature, Rect>() }
    val availableTileBounds = remember { mutableStateMapOf<HomeFeature, Rect>() }
    var limitHintTriggerId by remember { mutableIntStateOf(0) }
    var showLimitHintPopup by remember { mutableStateOf(false) }

    val latestPinned by rememberUpdatedState(pinnedFeatures)
    val latestAvailable by rememberUpdatedState(availableFeatures)
    val latestOnUpdateLayout by rememberUpdatedState(onUpdateFeatureLayout)
    val latestIsBusy by rememberUpdatedState(isBusy)

    LaunchedEffect(limitHintTriggerId) {
        if (limitHintTriggerId > 0) {
            showLimitHintPopup = true
            delay(1600L)
            showLimitHintPopup = false
        }
    }

    val currentDrag = activeDrag
    val draggingPinned = currentDrag?.fromZone == FeatureDragZone.PINNED
    val draggingAvailable = currentDrag?.fromZone == FeatureDragZone.AVAILABLE
    val hoveringPinnedToSwap = draggingAvailable &&
        currentDrag.hoverZone == FeatureDragZone.PINNED &&
        currentDrag.hoverTargetFeature != null &&
        pinnedFeatures.size >= MAX_HOME_FEATURES
    val hoveringPinnedToAdd = draggingAvailable &&
        currentDrag.hoverZone == FeatureDragZone.PINNED &&
        pinnedFeatures.size < MAX_HOME_FEATURES
    val hoveringAvailableToRemove = draggingPinned &&
        currentDrag.hoverZone == FeatureDragZone.AVAILABLE
    val tileGapTolerancePx = with(density) { 4.dp.toPx() }

    fun startTileDrag(
        feature: HomeFeature,
        zone: FeatureDragZone,
        localOffset: Offset,
    ) {
        if (latestIsBusy) return
        val bounds = if (zone == FeatureDragZone.PINNED) {
            pinnedTileBounds[feature]
        } else {
            availableTileBounds[feature]
        } ?: return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        activeDrag = ActiveFeatureDrag(
            feature = feature,
            fromZone = zone,
            pointerRootPos = bounds.topLeft + localOffset,
            tileSizePx = IntSize(
                width = bounds.width.roundToInt().coerceAtLeast(1),
                height = bounds.height.roundToInt().coerceAtLeast(1),
            ),
            hoverZone = zone,
            hoverTargetFeature = null,
        )
    }

    fun findHitTile(
        boundsMap: Map<HomeFeature, Rect>,
        validFeatures: List<HomeFeature>,
        pos: Offset,
    ): HomeFeature? {
        boundsMap.entries.firstOrNull { (feature, rect) ->
            feature in validFeatures && rect.contains(pos)
        }?.let { return it.key }
        return boundsMap.entries
            .filter { (feature, rect) ->
                feature in validFeatures && rect.inflate(tileGapTolerancePx).contains(pos)
            }
            .minByOrNull { (_, rect) ->
                val dx = pos.x - rect.center.x
                val dy = pos.y - rect.center.y
                dx * dx + dy * dy
            }
            ?.key
    }

    fun updateTileDrag(dragAmount: Offset) {
        val drag = activeDrag ?: return
        val nextPos = drag.pointerRootPos + dragAmount
        val hitPinned = findHitTile(pinnedTileBounds, latestPinned, nextPos)
        val hitAvailable = if (hitPinned == null) {
            findHitTile(availableTileBounds, latestAvailable, nextPos)
        } else {
            null
        }
        val (nextZone, nextTarget) = when {
            hitPinned != null -> FeatureDragZone.PINNED to hitPinned
            hitAvailable != null -> FeatureDragZone.AVAILABLE to hitAvailable
            pinnedZoneBounds?.contains(nextPos) == true -> FeatureDragZone.PINNED to null
            pinnedZoneBounds != null && nextPos.y < pinnedZoneBounds!!.top -> FeatureDragZone.PINNED to null
            availableZoneBounds?.contains(nextPos) == true -> FeatureDragZone.AVAILABLE to null
            pinnedZoneBounds != null && nextPos.y > pinnedZoneBounds!!.bottom ->
                FeatureDragZone.AVAILABLE to null
            else -> drag.hoverZone to null
        }
        activeDrag = drag.copy(
            pointerRootPos = nextPos,
            hoverZone = nextZone,
            hoverTargetFeature = nextTarget,
        )
    }

    fun finishTileDrag() {
        val drag = activeDrag ?: return
        activeDrag = null
        val currentPinned = latestPinned
        val currentAvailable = latestAvailable
        when {
            drag.fromZone == FeatureDragZone.PINNED &&
                drag.hoverZone == FeatureDragZone.AVAILABLE -> {
                val updatedPinned = removeHomeFeature(currentPinned, drag.feature)
                if (updatedPinned != currentPinned) {
                    val targetIdx = drag.hoverTargetFeature?.let { target ->
                        currentAvailable.indexOf(target).takeIf { it >= 0 }
                    }
                    val updatedAvailable = insertHomeFeatureAt(
                        existing = currentAvailable,
                        feature = drag.feature,
                        targetIndex = targetIdx,
                        maxItems = HomeFeature.entries.size,
                    )
                    latestOnUpdateLayout(updatedPinned, updatedAvailable)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }

            drag.fromZone == FeatureDragZone.AVAILABLE &&
                drag.hoverZone == FeatureDragZone.PINNED -> {
                val targetIdx = drag.hoverTargetFeature?.let { target ->
                    currentPinned.indexOf(target).takeIf { it >= 0 }
                }
                when {
                    currentPinned.size < MAX_HOME_FEATURES -> {
                        val updatedPinned = insertHomeFeatureAt(
                            existing = currentPinned,
                            feature = drag.feature,
                            targetIndex = targetIdx,
                            maxItems = MAX_HOME_FEATURES,
                        )
                        if (updatedPinned != currentPinned) {
                            val updatedAvailable = removeHomeFeature(currentAvailable, drag.feature)
                            latestOnUpdateLayout(updatedPinned, updatedAvailable)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }

                    targetIdx != null -> {
                        val replacedFeature = currentPinned[targetIdx]
                        val updatedPinned = replaceHomeFeatureAt(
                            existing = currentPinned,
                            feature = drag.feature,
                            targetIndex = targetIdx,
                            maxItems = MAX_HOME_FEATURES,
                        )
                        if (updatedPinned != currentPinned) {
                            val sourceAvailIdx = currentAvailable.indexOf(drag.feature)
                            val updatedAvailable = if (sourceAvailIdx >= 0) {
                                currentAvailable.toMutableList().apply {
                                    this[sourceAvailIdx] = replacedFeature
                                }.toList()
                            } else {
                                removeHomeFeature(currentAvailable, drag.feature) + replacedFeature
                            }
                            latestOnUpdateLayout(updatedPinned, updatedAvailable)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }

                    else -> {
                        limitHintTriggerId += 1
                    }
                }
            }

            drag.fromZone == FeatureDragZone.PINNED &&
                drag.hoverZone == FeatureDragZone.PINNED -> {
                val target = drag.hoverTargetFeature
                if (target != null && target != drag.feature) {
                    val fromIdx = currentPinned.indexOf(drag.feature)
                    val toIdx = currentPinned.indexOf(target)
                    if (fromIdx >= 0 && toIdx >= 0) {
                        val updatedPinned = reorderHomeFeature(currentPinned, fromIdx, toIdx)
                        if (updatedPinned != currentPinned) {
                            latestOnUpdateLayout(updatedPinned, currentAvailable)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }

            drag.fromZone == FeatureDragZone.AVAILABLE &&
                drag.hoverZone == FeatureDragZone.AVAILABLE -> {
                val target = drag.hoverTargetFeature
                if (target != null && target != drag.feature) {
                    val fromIdx = currentAvailable.indexOf(drag.feature)
                    val toIdx = currentAvailable.indexOf(target)
                    if (fromIdx >= 0 && toIdx >= 0) {
                        val updatedAvailable = reorderHomeFeature(currentAvailable, fromIdx, toIdx)
                        if (updatedAvailable != currentAvailable) {
                            latestOnUpdateLayout(currentPinned, updatedAvailable)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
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
                        .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onBack,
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
                        text = stringResource(R.string.home_features_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (showReset) {
                        TextButton(
                            onClick = onResetFeatures,
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_reset_features),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isBusy) {
                                    lokaColors.muted.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = lokaColors.hairline,
                )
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

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            workspaceRootPos = coords.positionInRoot()
                        },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(
                                state = rememberScrollState(),
                                enabled = activeDrag == null,
                            )
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Unified single rounded card: pinned Home tools (top) + inline divider + available tools (bottom)
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, lokaColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Top area: Pinned Home tools (4-column grid)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            when {
                                                hoveringPinnedToAdd || hoveringPinnedToSwap ->
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                                else -> MaterialTheme.colorScheme.surface
                                            },
                                        )
                                        .onGloballyPositioned { coords ->
                                            pinnedZoneBounds = coords.boundsInRoot()
                                        },
                                ) {
                                    if (pinnedFeatures.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 96.dp)
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.features_pinned_drag_empty),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = lokaColors.muted,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            pinnedFeatures.chunked(4).forEach { rowTools ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    rowTools.forEach { feature ->
                                                        key(feature) {
                                                            DraggableFeatureTile(
                                                                feature = feature,
                                                                isMutedStyle = false,
                                                                enabled = !isBusy,
                                                                isAnyDragActive = currentDrag != null,
                                                                isDraggedSource = currentDrag?.feature == feature,
                                                                isDropTarget = currentDrag != null &&
                                                                    currentDrag.hoverTargetFeature == feature &&
                                                                    currentDrag.feature != feature,
                                                                onClick = {
                                                                    if (!latestIsBusy && activeDrag == null) {
                                                                        onFeatureClick(feature)
                                                                    }
                                                                },
                                                                onBoundsChanged = { rect ->
                                                                    pinnedTileBounds[feature] = rect
                                                                },
                                                                onBoundsDisposed = {
                                                                    pinnedTileBounds.remove(feature)
                                                                },
                                                                onDragStart = { offset ->
                                                                    startTileDrag(feature, FeatureDragZone.PINNED, offset)
                                                                },
                                                                onDrag = ::updateTileDrag,
                                                                onDragEnd = ::finishTileDrag,
                                                                onDragCancel = { activeDrag = null },
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                        }
                                                    }
                                                    repeat(4 - rowTools.size) {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Static inline divider inside the single card
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = lokaColors.hairline,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(lokaColors.raised)
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.features_pinned_section,
                                            pinnedFeatures.size,
                                            MAX_HOME_FEATURES,
                                        ),
                                        style = MaterialTheme.typography.labelMedium.withTabularFigures(),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = stringResource(R.string.features_available_section),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lokaColors.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                // Bottom area: Unpinned / available tools inside the same card
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (hoveringAvailableToRemove) {
                                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                                            } else {
                                                lokaColors.raised
                                            },
                                        )
                                        .onGloballyPositioned { coords ->
                                            availableZoneBounds = coords.boundsInRoot()
                                        },
                                ) {
                                    if (availableFeatures.isEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 88.dp)
                                                .padding(16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.features_available_drag_empty),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (hoveringAvailableToRemove) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    lokaColors.muted
                                                },
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            availableFeatures.chunked(4).forEach { rowTools ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                ) {
                                                    rowTools.forEach { feature ->
                                                        key(feature) {
                                                            DraggableFeatureTile(
                                                                feature = feature,
                                                                isMutedStyle = true,
                                                                enabled = !isBusy,
                                                                isAnyDragActive = currentDrag != null,
                                                                isDraggedSource = currentDrag?.feature == feature,
                                                                isDropTarget = currentDrag != null &&
                                                                    currentDrag.hoverZone == FeatureDragZone.AVAILABLE &&
                                                                    currentDrag.hoverTargetFeature == feature &&
                                                                    currentDrag.feature != feature,
                                                                onClick = {
                                                                    if (!latestIsBusy && activeDrag == null) {
                                                                        onFeatureClick(feature)
                                                                    }
                                                                },
                                                                onBoundsChanged = { rect ->
                                                                    availableTileBounds[feature] = rect
                                                                },
                                                                onBoundsDisposed = {
                                                                    availableTileBounds.remove(feature)
                                                                },
                                                                onDragStart = { offset ->
                                                                    startTileDrag(feature, FeatureDragZone.AVAILABLE, offset)
                                                                },
                                                                onDrag = ::updateTileDrag,
                                                                onDragEnd = ::finishTileDrag,
                                                                onDragCancel = { activeDrag = null },
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                        }
                                                    }
                                                    repeat(4 - rowTools.size) {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.features_all_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = lokaColors.muted,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    // Floating drag ghost following finger smoothly across zones
                    if (currentDrag != null) {
                        val ghostWidthDp = with(density) { currentDrag.tileSizePx.width.toDp() }
                        val ghostOffsetX = (
                            currentDrag.pointerRootPos.x -
                                workspaceRootPos.x -
                                currentDrag.tileSizePx.width / 2f
                            ).roundToInt()
                        val ghostOffsetY = (
                            currentDrag.pointerRootPos.y -
                                workspaceRootPos.y -
                                currentDrag.tileSizePx.height / 2f
                            ).roundToInt()
                        val isRemovingGhost = currentDrag.fromZone == FeatureDragZone.PINNED &&
                            currentDrag.hoverZone == FeatureDragZone.AVAILABLE

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isRemovingGhost) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = 1.5.dp,
                                color = if (isRemovingGhost) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            ),
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .offset { IntOffset(ghostOffsetX, ghostOffsetY) }
                                .width(ghostWidthDp)
                                .zIndex(10f)
                                .graphicsLayer {
                                    scaleX = 1.06f
                                    scaleY = 1.06f
                                },
                        ) {
                            FeatureTileVisualContent(
                                feature = currentDrag.feature,
                                isMutedStyle = false,
                                isRemoving = isRemovingGhost,
                            )
                        }
                    }

                    // Bottom floating fade pill when Home limit (8/8) blocks adding on drop
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showLimitHintPopup,
                        enter = fadeIn(
                            animationSpec = tween(durationMillis = 180, easing = LokaScanEasing),
                        ),
                        exit = fadeOut(
                            animationSpec = tween(durationMillis = 160, easing = LokaScanEasing),
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 20.dp)
                            .zIndex(12f),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                text = stringResource(R.string.features_limit_reached, MAX_HOME_FEATURES),
                                style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraggableFeatureTile(
    feature: HomeFeature,
    isMutedStyle: Boolean,
    enabled: Boolean,
    isAnyDragActive: Boolean,
    isDraggedSource: Boolean,
    isDropTarget: Boolean,
    onClick: () -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onBoundsDisposed: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDrag by rememberUpdatedState(onDrag)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    DisposableEffect(feature) {
        onDispose { onBoundsDisposed() }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (isDropTarget) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(10.dp),
                    )
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                alpha = when {
                    isDraggedSource -> 0.25f
                    !enabled -> 0.55f
                    else -> 1f
                }
                scaleX = if (isDraggedSource) 0.95f else 1f
                scaleY = if (isDraggedSource) 0.95f else 1f
            }
            .onGloballyPositioned { coords ->
                onBoundsChanged(coords.boundsInRoot())
            }
            .clickable(
                enabled = enabled && !isAnyDragActive,
                role = Role.Button,
                onClick = onClick,
            )
            .pointerInput(feature) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset -> latestOnDragStart(offset) },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDrag(dragAmount)
                    },
                    onDragEnd = { latestOnDragEnd() },
                    onDragCancel = { latestOnDragCancel() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        FeatureTileVisualContent(
            feature = feature,
            isMutedStyle = isMutedStyle,
            isRemoving = false,
        )
    }
}

@Composable
private fun FeatureTileVisualContent(
    feature: HomeFeature,
    isMutedStyle: Boolean,
    isRemoving: Boolean,
) {
    val lokaColors = LokaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = when {
                        isRemoving -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        isMutedStyle -> MaterialTheme.colorScheme.surface
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = feature.icon(),
                contentDescription = null,
                tint = when {
                    isRemoving -> MaterialTheme.colorScheme.error
                    isMutedStyle -> lokaColors.muted
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                },
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = stringResource(feature.labelRes()),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = when {
                isRemoving -> MaterialTheme.colorScheme.onErrorContainer
                isMutedStyle -> lokaColors.muted
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun QuickToolGridItem(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(
                    color = lokaColors.raised,
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    lokaColors.muted.copy(alpha = 0.45f)
                },
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                lokaColors.muted
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun RecentsHistoryScreen(
    recentExports: List<RecentExport>,
    isBusy: Boolean,
    onOpenRecentExport: (RecentExport) -> Unit,
    onShareRecentExport: (RecentExport) -> Unit,
    onRemoveRecentExport: (RecentExport) -> Unit,
    onClearRecentExports: () -> Unit,
    onBack: () -> Unit,
    bannerContent: @Composable () -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    var searchQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(recentExports.isEmpty()) {
        if (recentExports.isEmpty() && searchQuery.isNotEmpty()) {
            searchQuery = ""
        }
    }
    val filteredExports = remember(recentExports, searchQuery) {
        filterRecentExports(recentExports, searchQuery)
    }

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
                        .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onBack,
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
                        text = stringResource(R.string.recent_exports_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (recentExports.isNotEmpty()) {
                        TextButton(
                            onClick = onClearRecentExports,
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_clear_recent),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isBusy) {
                                    lokaColors.muted.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = lokaColors.hairline,
                )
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

                if (recentExports.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.recents_search_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = lokaColors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = lokaColors.muted,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.action_clear_search),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = lokaColors.hairline,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                    )

                    if (filteredExports.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 24.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            items(
                                items = filteredExports,
                                key = { it.uri },
                            ) { item ->
                                RecentExportRow(
                                    item = item,
                                    enabled = !isBusy,
                                    onOpen = { onOpenRecentExport(item) },
                                    onShare = { onShareRecentExport(item) },
                                    onRemove = { onRemoveRecentExport(item) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.recents_search_empty, searchQuery.trim()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = lokaColors.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PaperStackIllustration()

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = stringResource(R.string.empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = stringResource(R.string.empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 280.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentExportRow(
    item: RecentExport,
    enabled: Boolean,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDocx = item.mimeType == MIME_DOCX
    val lokaColors = LokaTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val safePageCount = item.pageCount.coerceAtLeast(1)
    val pageCountLabel = pluralStringResource(
        R.plurals.recent_page_count_short_plural,
        safePageCount,
        safePageCount,
    )
    val dateLabel = remember(item.savedAtMillis, locale) {
        formatRecentTimestamp(item.savedAtMillis, locale)
    }
    val metadata = "${item.locationLabel} • $pageCountLabel • $dateLabel"

    Surface(
        onClick = onOpen,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        color = if (isDocx) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            lokaColors.raised
                        },
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDocx) Icons.AutoMirrored.Outlined.Article else Icons.Outlined.PictureAsPdf,
                    contentDescription = stringResource(
                        if (isDocx) R.string.cd_recent_docx_icon else R.string.cd_recent_pdf_icon,
                    ),
                    tint = if (isDocx) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metadata,
                    style = MaterialTheme.typography.labelSmall.withTabularFigures(),
                    color = lokaColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onShare,
                    enabled = enabled,
                    modifier = Modifier.size(width = 44.dp, height = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.action_share_pdf),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                    modifier = Modifier.size(width = 44.dp, height = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_remove_recent),
                        tint = lokaColors.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun formatRecentTimestamp(savedAtMillis: Long, locale: Locale): String = runCatching {
    Instant.ofEpochMilli(savedAtMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM, HH:mm", locale))
}.getOrDefault("")

@Composable
private fun PaperStackIllustration() {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val raisedColor = LokaTheme.colors.raised
    val hairlineColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)
    val lineColor = LokaTheme.colors.muted.copy(alpha = 0.35f)
    val accentColor = MaterialTheme.colorScheme.primary
    val illustrationCd = stringResource(R.string.cd_empty_illustration)

    Canvas(
        modifier = Modifier
            .size(width = 120.dp, height = 144.dp)
            .semantics { contentDescription = illustrationCd },
    ) {
        val strokePx = 1.dp.toPx()
        val cornerPx = 8.dp.toPx()
        val backOffset = 12.dp.toPx()
        val sheetWidth = size.width - backOffset
        val sheetHeight = size.height - backOffset

        // Back sheet
        drawRoundRect(
            color = raisedColor,
            topLeft = Offset(backOffset, 0f),
            size = Size(sheetWidth, sheetHeight),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
        )
        drawRoundRect(
            color = hairlineColor,
            topLeft = Offset(backOffset, 0f),
            size = Size(sheetWidth, sheetHeight),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = strokePx),
        )

        // Front sheet
        drawRoundRect(
            color = surfaceColor,
            topLeft = Offset(0f, backOffset),
            size = Size(sheetWidth, sheetHeight),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
        )
        drawRoundRect(
            color = hairlineColor,
            topLeft = Offset(0f, backOffset),
            size = Size(sheetWidth, sheetHeight),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = strokePx),
        )

        // Quiet ink rules on the front sheet
        val pad = 16.dp.toPx()
        val lineTop = backOffset + 24.dp.toPx()
        val lineGap = 12.dp.toPx()
        val lineWidths = listOf(0.56f, 0.74f, 0.64f, 0.42f)
        lineWidths.forEachIndexed { idx, fraction ->
            val y = lineTop + idx * lineGap
            drawLine(
                color = if (idx == 0) accentColor.copy(alpha = 0.55f) else lineColor,
                start = Offset(pad, y),
                end = Offset(pad + (sheetWidth - pad * 2) * fraction, y),
                strokeWidth = strokePx * 1.5f,
            )
        }

        // Subtle scanner corner bracket at bottom-right of front sheet
        val bracket = 12.dp.toPx()
        val right = sheetWidth - 12.dp.toPx()
        val bottom = backOffset + sheetHeight - 12.dp.toPx()
        drawLine(
            color = accentColor,
            start = Offset(right - bracket, bottom),
            end = Offset(right, bottom),
            strokeWidth = strokePx * 2f,
        )
        drawLine(
            color = accentColor,
            start = Offset(right, bottom - bracket),
            end = Offset(right, bottom),
            strokeWidth = strokePx * 2f,
        )
    }
}

@Composable
fun ScannedDocumentWorkspace(
    uiState: ScanUiState,
    thumbnailCache: LruCache<String, ImageBitmap>,
    isBusy: Boolean,
    onEditPage: (Long) -> Unit,
    onDeletePage: (Long) -> Unit,
    onReorderPage: (Int, Int) -> Unit,
    onOpenSavedPdf: (Uri) -> Unit,
    onShareSavedPdf: (Uri) -> Unit,
    onPreviewSavedPdf: ((Uri, String) -> Unit)? = null,
) {
    val pageCountFormatted = remember(uiState.pages.size) {
        String.format(Locale.US, "%02d", uiState.pages.size)
    }
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cardShape = MaterialTheme.shapes.large
    val horizontalPaddingPx = with(density) { 16.dp.toPx() }
    val edgeScrollThresholdPx = with(density) { 72.dp.toPx() }
    val maxAutoScrollStepPx = with(density) { 14.dp.toPx() }

    val latestPages by rememberUpdatedState(uiState.pages)
    val latestIsBusy by rememberUpdatedState(isBusy)
    val latestOnReorderPage by rememberUpdatedState(onReorderPage)

    var draggingPageId by remember { mutableStateOf<Long?>(null) }
    var pointerOffsetInItem by remember { mutableStateOf(Offset.Zero) }
    var currentPointerInGrid by remember { mutableStateOf(Offset.Zero) }
    var lastDraggedItemSize by remember { mutableStateOf(IntSize.Zero) }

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

    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(2),
        userScrollEnabled = draggingPageId == null,
        modifier = Modifier
            .fillMaxSize()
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
        if (uiState.savedDownloadUri != null && uiState.savedFileName != null) {
            item(
                key = "saved_pdf_banner",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                SavedPdfConfirmationCard(
                    fileName = uiState.savedFileName,
                    savedLocationLabel = uiState.savedLocationLabel
                        ?: uiState.saveLocation.displayLabel(),
                    onPreviewPdf = onPreviewSavedPdf?.let { preview ->
                        { preview(uiState.savedDownloadUri, uiState.savedFileName) }
                    },
                    onOpenPdf = { onOpenSavedPdf(uiState.savedDownloadUri) },
                    onSharePdf = { onShareSavedPdf(uiState.savedDownloadUri) },
                )
            }
        }

        item(
            key = "workspace_header",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = pluralStringResource(
                        R.plurals.page_count_plural,
                        uiState.pages.size,
                        pageCountFormatted,
                    ),
                    style = MaterialTheme.typography.titleLarge.withTabularFigures(),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = stringResource(R.string.workspace_subtitle_ready),
                    style = MaterialTheme.typography.bodySmall,
                    color = LokaTheme.colors.muted,
                )
            }
        }

        itemsIndexed(
            items = uiState.pages,
            key = { _, page -> page.id },
        ) { index, page ->
            val isDragging = draggingPageId == page.id
            PageSheetCard(
                pageIndex = index,
                page = page,
                thumbnailCache = thumbnailCache,
                isBusy = isBusy,
                isDragging = isDragging,
                onEditPage = { onEditPage(page.id) },
                onDeletePage = { onDeletePage(page.id) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedPdfConfirmationCard(
    fileName: String,
    savedLocationLabel: String,
    onPreviewPdf: (() -> Unit)? = null,
    onOpenPdf: () -> Unit,
    onSharePdf: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = lokaColors.positive,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(20.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.saved_banner_title, savedLocationLabel),
                        style = MaterialTheme.typography.labelMedium,
                        color = lokaColors.muted,
                    )
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onPreviewPdf != null) {
                    OutlinedButton(
                        onClick = onPreviewPdf,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_preview_pdf),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenPdf,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = lokaColors.raised,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_open_pdf),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedButton(
                    onClick = onSharePdf,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_share_pdf),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun PageSheetCard(
    pageIndex: Int,
    page: ScannedPage,
    thumbnailCache: LruCache<String, ImageBitmap>,
    isBusy: Boolean,
    isDragging: Boolean,
    onEditPage: () -> Unit,
    onDeletePage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val pageNumber = remember(pageIndex) {
        String.format(Locale.US, "%02d", pageIndex + 1)
    }

    val usesLocalProcessing = PageImageProcessor.requiresLocalProcessing(page.filter)
    val cropKey = page.adjustments.cropRect.let {
        "${it.left},${it.top},${it.right},${it.bottom}"
    }
    val baseCacheKey = "${page.uri}|${page.rotationDegrees}|$cropKey"
    val cacheKey = if (usesLocalProcessing) {
        "$baseCacheKey|${page.filter}|${page.adjustments.brightness}|${page.adjustments.contrast}"
    } else {
        baseCacheKey
    }
    val decodeFilter = if (usesLocalProcessing) page.filter else PageFilter.ORIGINAL
    val decodeAdjustments = if (usesLocalProcessing) {
        page.adjustments
    } else {
        PageAdjustments(cropRect = page.adjustments.cropRect)
    }

    val matrixColorFilter = remember(page.filter, page.adjustments.brightness, page.adjustments.contrast) {
        PageImageProcessor.combinedColorMatrixValues(page.filter, page.adjustments)?.let {
            ColorFilter.colorMatrix(ColorMatrix(it))
        }
    }
    val thumbnailColorFilter = if (usesLocalProcessing) null else matrixColorFilter

    val immediateCached = thumbnailCache.get(cacheKey)
    var loadedEntry by remember(page.id) { mutableStateOf<Pair<String, ImageBitmap>?>(null) }

    LaunchedEffect(cacheKey, thumbnailCache) {
        if (thumbnailCache.get(cacheKey) != null) return@LaunchedEffect
        val decoded = loadTransformedPageBitmap(
            context = context,
            page = page,
            maxDimensionPx = THUMBNAIL_MAX_DIMENSION_PX,
            filter = decodeFilter,
            adjustments = decodeAdjustments,
            preferRgb565 = true,
        )
        if (decoded != null) {
            thumbnailCache.put(cacheKey, decoded)
            loadedEntry = cacheKey to decoded
        }
    }

    val exactBitmap = immediateCached ?: loadedEntry?.takeIf { it.first == cacheKey }?.second
    val displayedBitmap = exactBitmap
        ?: thumbnailCache.get(baseCacheKey)
        ?: loadedEntry?.second
    val displayedColorFilter = if (exactBitmap != null) {
        thumbnailColorFilter
    } else if (displayedBitmap != null && thumbnailCache.get(baseCacheKey) === displayedBitmap) {
        matrixColorFilter
    } else {
        null
    }

    val filterBadge = if (page.filter == PageFilter.ORIGINAL) null else filterLabel(page.filter)

    // Outer radius 16dp - 8dp padding = 8dp inner thumbnail radius
    Surface(
        onClick = onEditPage,
        enabled = !isBusy && !isDragging,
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
                        colorFilter = displayedColorFilter,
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

            // Metadata row: page index + optional active filter label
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
                if (filterBadge != null) {
                    Text(
                        text = filterBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = lokaColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Action row with generous touch targets and clear separation before Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onEditPage,
                    enabled = !isBusy && !isDragging,
                    modifier = Modifier.size(width = 44.dp, height = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.action_edit_page, pageNumber),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDeletePage,
                    enabled = !isBusy && !isDragging,
                    modifier = Modifier.size(width = 44.dp, height = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete_page, pageNumber),
                        tint = if (isBusy) lokaColors.muted.copy(alpha = 0.45f) else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun WorkspaceActionBar(
    canSavePdf: Boolean,
    onSavePdf: () -> Unit,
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
                        onClick = onSavePdf,
                        enabled = canSavePdf,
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
                            text = stringResource(R.string.action_save_pdf),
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

@Composable
fun LokaSnackbar(snackbarData: SnackbarData) {
    val actionLabel = snackbarData.visuals.actionLabel
    Snackbar(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        action = if (actionLabel != null) {
            {
                TextButton(
                    onClick = { snackbarData.performAction() },
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.inversePrimary,
                    )
                }
            }
        } else {
            null
        },
    ) {
        Text(
            text = snackbarData.visuals.message,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

internal suspend fun loadTransformedPageBitmap(
    context: Context,
    page: ScannedPage,
    maxDimensionPx: Int,
    filter: PageFilter = page.filter,
    adjustments: PageAdjustments = page.adjustments,
    preferRgb565: Boolean = false,
): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        PageImageProcessor.decodeTransformedBitmap(
            context = context,
            uri = page.uri,
            rotationDegrees = page.rotationDegrees,
            filter = filter,
            maxDimensionPx = maxDimensionPx,
            preferRgb565 = preferRgb565,
            adjustments = adjustments,
        )?.asImageBitmap()
    }.getOrNull()
}
