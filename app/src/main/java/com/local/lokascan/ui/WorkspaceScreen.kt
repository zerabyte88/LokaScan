package com.local.lokascan.ui

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.local.lokascan.MIME_DOCX
import com.local.lokascan.PageFilter
import com.local.lokascan.PageImageProcessor
import com.local.lokascan.R
import com.local.lokascan.RecentExport
import com.local.lokascan.ScanUiState
import com.local.lokascan.ScannedPage
import com.local.lokascan.displayLabel
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val A4_ASPECT_RATIO = 0.707f
private const val THUMBNAIL_MAX_DIMENSION_PX = 640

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

private data class QuickToolEntry(
    val key: String,
    val icon: ImageVector,
    val labelRes: Int,
    val onClick: () -> Unit,
)

@Composable
fun EmptyScanWorkspace(
    recentExports: List<RecentExport>,
    isBusy: Boolean,
    onAddWatermarkClick: () -> Unit,
    onIdCardScanClick: () -> Unit,
    onPdfToImagesClick: () -> Unit,
    onExtractTextClick: () -> Unit,
    onMergePdfClick: () -> Unit,
    onReorderPdfClick: () -> Unit,
    onCompressPdfClick: () -> Unit,
    onPdfToWordClick: () -> Unit,
    onOpenRecentExport: (RecentExport) -> Unit,
    onShareRecentExport: (RecentExport) -> Unit,
    onRemoveRecentExport: (RecentExport) -> Unit,
    onClearRecentExports: () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val quickTools = listOf(
        QuickToolEntry(
            key = "watermark",
            icon = Icons.Outlined.BrandingWatermark,
            labelRes = R.string.quick_tool_watermark,
            onClick = onAddWatermarkClick,
        ),
        QuickToolEntry(
            key = "id_card",
            icon = Icons.Outlined.Badge,
            labelRes = R.string.quick_tool_id_card,
            onClick = onIdCardScanClick,
        ),
        QuickToolEntry(
            key = "pdf_to_images",
            icon = Icons.Outlined.PhotoLibrary,
            labelRes = R.string.quick_tool_pdf_to_images,
            onClick = onPdfToImagesClick,
        ),
        QuickToolEntry(
            key = "extract_text",
            icon = Icons.Outlined.TextSnippet,
            labelRes = R.string.quick_tool_extract_text,
            onClick = onExtractTextClick,
        ),
        QuickToolEntry(
            key = "merge_pdf",
            icon = Icons.Outlined.MergeType,
            labelRes = R.string.quick_tool_merge_pdf,
            onClick = onMergePdfClick,
        ),
        QuickToolEntry(
            key = "reorder_pdf",
            icon = Icons.Outlined.GridView,
            labelRes = R.string.quick_tool_reorder_pdf,
            onClick = onReorderPdfClick,
        ),
        QuickToolEntry(
            key = "compress_pdf",
            icon = Icons.Outlined.Compress,
            labelRes = R.string.quick_tool_compress_pdf,
            onClick = onCompressPdfClick,
        ),
        QuickToolEntry(
            key = "pdf_to_word",
            icon = Icons.Outlined.Article,
            labelRes = R.string.quick_tool_pdf_to_word,
            onClick = onPdfToWordClick,
        ),
    )

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Horizontal Quick Tools rail
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(
                items = quickTools,
                key = { it.key },
            ) { tool ->
                QuickToolCard(
                    icon = tool.icon,
                    label = stringResource(tool.labelRes),
                    enabled = !isBusy,
                    onClick = tool.onClick,
                )
            }
        }

        if (recentExports.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.recent_exports_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = lokaColors.muted,
                )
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

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = recentExports,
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
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PaperStackIllustration()

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 320.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickToolCard(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = modifier
            .width(104.dp)
            .heightIn(min = 92.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 92.dp)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        color = lokaColors.raised,
                        shape = RoundedCornerShape(8.dp),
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
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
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
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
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
                    imageVector = if (isDocx) Icons.Outlined.Article else Icons.Outlined.PictureAsPdf,
                    contentDescription = stringResource(
                        if (isDocx) R.string.cd_recent_docx_icon else R.string.cd_recent_pdf_icon,
                    ),
                    tint = if (isDocx) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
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
                    onClick = onShare,
                    enabled = enabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.action_share_pdf),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onRemove,
                    enabled = enabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_remove_recent),
                        tint = lokaColors.muted,
                        modifier = Modifier.size(20.dp),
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
    val baseCacheKey = "${page.uri}|${page.rotationDegrees}"
    val cacheKey = if (usesLocalProcessing) {
        "$baseCacheKey|${page.filter}"
    } else {
        baseCacheKey
    }
    val decodeFilter = if (usesLocalProcessing) page.filter else PageFilter.ORIGINAL

    val matrixColorFilter = remember(page.filter) {
        PageImageProcessor.filterColorMatrixValues(page.filter)?.let {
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
        )?.asImageBitmap()
    }.getOrNull()
}
