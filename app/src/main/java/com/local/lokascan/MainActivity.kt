package com.local.lokascan

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaScanEasing
import com.local.lokascan.ui.theme.LokaScanTheme
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val A4_ASPECT_RATIO = 0.707f
private const val THUMBNAIL_MAX_DIMENSION_PX = 640
private const val THUMBNAIL_CACHE_MAX_ITEMS = 24
private const val SCAN_PAGE_LIMIT = 50

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LokaScanTheme {
                LokaScanApp(activity = this)
            }
        }
    }
}

@Composable
private fun LokaScanApp(
    activity: Activity,
    viewModel: ScanViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showSaveDialog by remember { mutableStateOf(false) }

    val scannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE_WITH_FILTER)
            .setResultFormats(
                GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
            )
            .setGalleryImportAllowed(true)
            .setPageLimit(SCAN_PAGE_LIMIT)
            .build()
    }
    val scanner = remember(scannerOptions) {
        GmsDocumentScanning.getClient(scannerOptions)
    }

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
            val pdfUri = scanResult?.pdf?.uri
            val pageUris = scanResult?.pages?.map { it.imageUri }.orEmpty()
            if (pdfUri != null || pageUris.isNotEmpty()) {
                viewModel.onScanResult(pdfUri = pdfUri, pageUris = pageUris)
            } else {
                viewModel.onScanError(context.getString(R.string.error_scan_empty))
            }
        }
    }

    fun launchDocumentScanner() {
        scanner.getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
            }
            .addOnFailureListener { error ->
                val fallback = context.getString(R.string.error_scanner_unavailable)
                val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                viewModel.onScanError(detail ?: fallback)
            }
    }

    LaunchedEffect(uiState.statusMessage) {
        val message = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short,
        )
        viewModel.consumeMessages()
    }

    val hasScan = uiState.pageUris.isNotEmpty() || uiState.pdfUri != null
    val isBusy = uiState.isSavingPdf || uiState.isRunningOcr

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            LokaTopBar(
                hasScan = hasScan,
                isBusy = isBusy,
                onRescan = ::launchDocumentScanner,
                onClearSession = viewModel::clearSession,
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = hasScan,
                enter = fadeIn(tween(240, easing = LokaScanEasing)) +
                    expandVertically(tween(280, easing = LokaScanEasing)),
                exit = fadeOut(tween(180, easing = LokaScanEasing)) +
                    shrinkVertically(tween(220, easing = LokaScanEasing)),
            ) {
                WorkspaceActionBar(
                    canSavePdf = uiState.pdfUri != null && !isBusy,
                    canRunOcr = uiState.pageUris.isNotEmpty() && !isBusy,
                    onSavePdf = { showSaveDialog = true },
                    onReadAllText = viewModel::runOcrAllPages,
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                LokaSnackbar(message = data.visuals.message)
            }
        },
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
                AnimatedVisibility(
                    visible = isBusy,
                    enter = fadeIn(tween(200, easing = LokaScanEasing)) +
                        expandVertically(tween(240, easing = LokaScanEasing)),
                    exit = fadeOut(tween(160, easing = LokaScanEasing)) +
                        shrinkVertically(tween(200, easing = LokaScanEasing)),
                ) {
                    BusyProgressStrip(
                        label = if (uiState.isSavingPdf) {
                            stringResource(R.string.status_saving_pdf)
                        } else {
                            stringResource(R.string.status_running_ocr)
                        },
                    )
                }

                AnimatedVisibility(
                    visible = uiState.errorMessage != null,
                    enter = fadeIn(tween(200, easing = LokaScanEasing)) +
                        expandVertically(tween(240, easing = LokaScanEasing)),
                    exit = fadeOut(tween(160, easing = LokaScanEasing)) +
                        shrinkVertically(tween(200, easing = LokaScanEasing)),
                ) {
                    val errorText = uiState.errorMessage.orEmpty()
                    ErrorNoticeBanner(
                        message = errorText,
                        onDismiss = viewModel::consumeMessages,
                    )
                }

                AnimatedContent(
                    targetState = hasScan,
                    transitionSpec = {
                        fadeIn(tween(280, easing = LokaScanEasing)) togetherWith
                            fadeOut(tween(180, easing = LokaScanEasing))
                    },
                    label = "workspace_transition",
                    modifier = Modifier.weight(1f),
                ) { activeWorkspace ->
                    if (!activeWorkspace) {
                        EmptyScanWorkspace(
                            onScanClick = ::launchDocumentScanner,
                        )
                    } else {
                        ScannedDocumentWorkspace(
                            uiState = uiState,
                            isBusy = isBusy,
                            onRunPageOcr = viewModel::runOcrSinglePage,
                            onOpenSavedPdf = { uri ->
                                openPdfExternally(
                                    context = context,
                                    uri = uri,
                                    onError = viewModel::onScanError,
                                )
                            },
                            onShareSavedPdf = { uri ->
                                sharePdfExternally(
                                    context = context,
                                    uri = uri,
                                    onError = viewModel::onScanError,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        SavePdfDialog(
            initialFileName = viewModel.defaultPdfFileName(),
            onDismiss = { showSaveDialog = false },
            onConfirm = { fileName ->
                showSaveDialog = false
                viewModel.savePdfToDownloads(fileName)
            },
        )
    }

    if (uiState.ocrText != null) {
        OcrResultBottomSheet(
            pageLabel = uiState.ocrPageLabel ?: stringResource(R.string.ocr_sheet_title),
            text = uiState.ocrText.orEmpty(),
            onTextChange = viewModel::updateOcrText,
            onDismiss = viewModel::dismissOcrSheet,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LokaTopBar(
    hasScan: Boolean,
    isBusy: Boolean,
    onRescan: () -> Unit,
    onClearSession: () -> Unit,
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                OfflineSignaturePill(
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }

            if (hasScan) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
            }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = lokaColors.hairline,
        )
    }
}

@Composable
private fun OfflineSignaturePill(
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(lokaColors.positive.copy(alpha = 0.8f)),
            )
            Text(
                text = stringResource(R.string.status_local_offline),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BusyProgressStrip(label: String) {
    val lokaColors = LokaTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(lokaColors.raised),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = lokaColors.hairline,
        )
    }
}

@Composable
private fun ErrorNoticeBanner(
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

@Composable
private fun EmptyScanWorkspace(
    onScanClick: () -> Unit,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PaperStackIllustration()

        Spacer(modifier = Modifier.height(24.dp))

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

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onScanClick,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.DocumentScanner,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.action_scan_document),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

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
private fun ScannedDocumentWorkspace(
    uiState: ScanUiState,
    isBusy: Boolean,
    onRunPageOcr: (Int) -> Unit,
    onOpenSavedPdf: (Uri) -> Unit,
    onShareSavedPdf: (Uri) -> Unit,
) {
    val thumbnailCache = remember(uiState.pageUris) {
        LruCache<Uri, ImageBitmap>(THUMBNAIL_CACHE_MAX_ITEMS)
    }
    val pageCountFormatted = remember(uiState.pageUris.size) {
        String.format(Locale.US, "%02d", uiState.pageUris.size)
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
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
                    text = stringResource(R.string.page_count_format, pageCountFormatted),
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
            items = uiState.pageUris,
            key = { index, uri -> "${index}_${uri}" },
        ) { index, pageUri ->
            PageSheetCard(
                pageIndex = index,
                pageUri = pageUri,
                thumbnailCache = thumbnailCache,
                isBusy = isBusy,
                onReadPageText = { onRunPageOcr(index) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedPdfConfirmationCard(
    fileName: String,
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
                        text = stringResource(R.string.saved_banner_title),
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
    pageUri: Uri,
    thumbnailCache: LruCache<Uri, ImageBitmap>,
    isBusy: Boolean,
    onReadPageText: () -> Unit,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val pageNumber = remember(pageIndex) {
        String.format(Locale.US, "%02d", pageIndex + 1)
    }

    val thumbnail by produceState<ImageBitmap?>(
        initialValue = thumbnailCache.get(pageUri),
        key1 = pageUri,
        key2 = thumbnailCache,
    ) {
        val cached = thumbnailCache.get(pageUri)
        if (cached != null) {
            value = cached
        } else {
            val decoded = loadDownsampledBitmap(
                context = context,
                uri = pageUri,
                maxDimensionPx = THUMBNAIL_MAX_DIMENSION_PX,
            )
            if (decoded != null) {
                thumbnailCache.put(pageUri, decoded)
                value = decoded
            }
        }
    }

    // Outer radius 16dp - 8dp padding = 8dp inner thumbnail radius
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = Modifier.fillMaxWidth(),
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
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail!!,
                        contentDescription = stringResource(R.string.cd_page_preview, pageNumber),
                        contentScale = ContentScale.Crop,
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
                    .padding(start = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = pageNumber,
                    style = LokaMonoTabularStyle,
                    color = lokaColors.muted,
                )
                IconButton(
                    onClick = onReadPageText,
                    enabled = !isBusy,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TextSnippet,
                        contentDescription = stringResource(R.string.action_read_page_text, pageNumber),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspaceActionBar(
    canSavePdf: Boolean,
    canRunOcr: Boolean,
    onSavePdf: () -> Unit,
    onReadAllText: () -> Unit,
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
                Row(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onReadAllText,
                        enabled = canRunOcr,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TextSnippet,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_read_text),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }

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
                            .weight(1f)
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
private fun SavePdfDialog(
    initialFileName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by remember(defaultStem) { mutableStateOf(defaultStem) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.save_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = fileNameInput,
                    onValueChange = { fileNameInput = it },
                    label = { Text(text = stringResource(R.string.save_dialog_label)) },
                    suffix = {
                        Text(
                            text = stringResource(R.string.save_dialog_suffix),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LokaTheme.colors.muted,
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.save_dialog_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = LokaTheme.colors.muted,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = fileNameInput.trim().ifEmpty { defaultStem }
                    onConfirm(trimmed)
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OcrResultBottomSheet(
    pageLabel: String,
    text: String,
    onTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var copiedRecently by remember { mutableStateOf(false) }

    val formattedCharCount = remember(text.length) {
        NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(text.length)
    }

    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(2000L)
            copiedRecently = false
        }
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
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.ocr_sheet_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = pageLabel,
                                style = MaterialTheme.typography.labelMedium.withTabularFigures(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "·",
                                style = MaterialTheme.typography.labelMedium,
                                color = lokaColors.muted,
                            )
                            Text(
                                text = stringResource(R.string.ocr_char_count_format, formattedCharCount),
                                style = MaterialTheme.typography.labelMedium.withTabularFigures(),
                                color = lokaColors.muted,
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

                HorizontalDivider(
                    thickness = 1.dp,
                    color = lokaColors.hairline,
                )

                val ocrFieldCd = stringResource(R.string.ocr_field_label)
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ocr_empty_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = lokaColors.muted,
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = lokaColors.hairline,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 320.dp)
                        .semantics { contentDescription = ocrFieldCd },
                )

                AnimatedVisibility(
                    visible = copiedRecently,
                    enter = fadeIn(tween(180, easing = LokaScanEasing)),
                    exit = fadeOut(tween(180, easing = LokaScanEasing)),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = lokaColors.positive,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.ocr_copied_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = lokaColors.positive,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    copyTextToClipboard(
                        context = context,
                        label = context.getString(R.string.ocr_clipboard_label),
                        text = text,
                    )
                    copiedRecently = true
                },
                enabled = text.isNotBlank(),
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
                Icon(
                    imageVector = if (copiedRecently) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (copiedRecently) {
                        stringResource(R.string.action_copied)
                    } else {
                        stringResource(R.string.action_copy_all)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun LokaSnackbar(message: String) {
    Snackbar(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private fun copyTextToClipboard(
    context: Context,
    label: String,
    text: String,
) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openPdfExternally(
    context: Context,
    uri: Uri,
    onError: (String) -> Unit,
) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onError(context.getString(R.string.error_open_pdf_unavailable))
    }
}

private fun sharePdfExternally(
    context: Context,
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
        context.getString(R.string.share_pdf_chooser_title),
    )
    try {
        context.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
        onError(context.getString(R.string.error_share_pdf_unavailable))
    }
}

private suspend fun loadDownsampledBitmap(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int,
): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return@runCatching null

        var sampleSize = 1
        val longestEdge = maxOf(rawWidth, rawHeight)
        while (longestEdge / (sampleSize * 2) >= maxDimensionPx) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)?.asImageBitmap()
        }
    }.getOrNull()
}
