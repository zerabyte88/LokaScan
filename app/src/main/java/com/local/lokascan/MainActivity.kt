package com.local.lokascan

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AddPhotoAlternate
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
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Tune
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.local.lokascan.ui.SettingsScreen
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaScanEasing
import com.local.lokascan.ui.theme.LokaScanTheme
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.resolveIsDarkTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val A4_ASPECT_RATIO = 0.707f
private const val THUMBNAIL_MAX_DIMENSION_PX = 640
private const val EDITOR_PREVIEW_MAX_DIMENSION_PX = 960
private const val THUMBNAIL_CACHE_MAX_ITEMS = 24
private const val SCAN_PAGE_LIMIT = 50

private enum class WorkspaceConfirmAction {
    ADD_PAGES,
    RESCAN,
    CLEAR_SESSION,
    LEAVE_TO_HOME,
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val localized = AppPreferences.createLocalizedContext(
            base = newBase,
            language = AppPreferences.getLanguage(newBase),
        )
        super.attachBaseContext(localized)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LokaScanApp(activity = this)
        }
    }
}

@Composable
private fun LokaScanApp(
    activity: Activity,
    viewModel: ScanViewModel = viewModel(
        initializer = { ScanViewModel(activity.application) },
    ),
) {
    val uiState by viewModel.uiState.collectAsState()
    val isDarkTheme = resolveIsDarkTheme(uiState.themeMode, isSystemInDarkTheme())

    LaunchedEffect(isDarkTheme) {
        val barStyle = if (isDarkTheme) {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            )
        }
        (activity as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = barStyle,
            navigationBarStyle = barStyle,
        )
    }

    LokaScanTheme(themeMode = uiState.themeMode) {
        val localizedContext = remember(uiState.language, activity) {
            val localizedResources = AppPreferences
                .createLocalizedContext(activity, uiState.language)
                .resources
            object : ContextWrapper(activity) {
                override fun getResources(): Resources = localizedResources
            }
        }
        val thumbnailCache = remember {
            LruCache<String, ImageBitmap>(THUMBNAIL_CACHE_MAX_ITEMS)
        }
        val snackbarHostState = remember { SnackbarHostState() }
        var showSaveDialog by remember { mutableStateOf(false) }
        var pendingConfirmAction by remember { mutableStateOf<WorkspaceConfirmAction?>(null) }
        var appendNextScan by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }

        val hasScan = uiState.pages.isNotEmpty() || uiState.sourcePdfUri != null
        val isBusy = uiState.isSavingPdf || uiState.isRunningOcr

        BackHandler(enabled = showSettings) {
            showSettings = false
        }

        BackHandler(enabled = hasScan && !showSettings) {
            when {
                isBusy -> Unit
                uiState.savedDownloadUri != null -> viewModel.clearSession()
                else -> pendingConfirmAction = WorkspaceConfirmAction.LEAVE_TO_HOME
            }
        }

        val scannerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
        ) { activityResult ->
            if (activityResult.resultCode == Activity.RESULT_OK) {
                runCatching {
                    GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
                }.onSuccess { scanResult ->
                    val pdfUri = scanResult?.pdf?.uri
                    val pageUris = scanResult?.pages?.map { it.imageUri }.orEmpty()
                    if (pdfUri != null || pageUris.isNotEmpty()) {
                        viewModel.onScanResult(
                            pdfUri = pdfUri,
                            pageUris = pageUris,
                            append = appendNextScan,
                        )
                    } else {
                        viewModel.onScanError(localizedContext.getString(R.string.error_scan_empty))
                    }
                }.onFailure { error ->
                    val fallback = localizedContext.getString(R.string.error_scan_empty)
                    val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                    viewModel.onScanError(detail ?: fallback)
                }
            }
        }

        fun launchDocumentScanner(append: Boolean) {
            appendNextScan = append
            val fallback = localizedContext.getString(R.string.error_scanner_unavailable)
            runCatching {
                val scannerOptions = GmsDocumentScannerOptions.Builder()
                    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE_WITH_FILTER)
                    .setResultFormats(
                        GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                        GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                    )
                    .setGalleryImportAllowed(true)
                    .setPageLimit(SCAN_PAGE_LIMIT)
                    .build()
                GmsDocumentScanning.getClient(scannerOptions)
                    .getStartScanIntent(activity)
            }.onSuccess { intentTask ->
                intentTask
                    .addOnSuccessListener { intentSender ->
                        runCatching {
                            scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                        }.onFailure { error ->
                            val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                            viewModel.onScanError(detail ?: fallback)
                        }
                    }
                    .addOnFailureListener { error ->
                        val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                        viewModel.onScanError(detail ?: fallback)
                    }
            }.onFailure { error ->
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

        CompositionLocalProvider(
            LocalContext provides localizedContext,
            LocalConfiguration provides localizedContext.resources.configuration,
        ) {
            AnimatedContent(
                targetState = showSettings,
                transitionSpec = {
                    fadeIn(tween(220, easing = LokaScanEasing)) togetherWith
                        fadeOut(tween(160, easing = LokaScanEasing))
                },
                label = "screen_transition",
            ) { inSettings ->
                if (inSettings) {
                    SettingsScreen(
                        activity = activity,
                        currentLanguage = uiState.language,
                        onSelectLanguage = viewModel::setLanguage,
                        currentThemeMode = uiState.themeMode,
                        onSelectThemeMode = viewModel::setThemeMode,
                        currentSaveLocation = uiState.saveLocation,
                        onSelectDefaultSaveLocation = viewModel::setDefaultSaveLocation,
                        onSelectCustomSaveLocation = viewModel::setCustomSaveLocation,
                        onBack = { showSettings = false },
                    )
                } else {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        contentWindowInsets = WindowInsets.systemBars,
                        topBar = {
                            LokaTopBar(
                                hasScan = hasScan,
                                isBusy = isBusy,
                                onAddPages = { pendingConfirmAction = WorkspaceConfirmAction.ADD_PAGES },
                                onRescan = { pendingConfirmAction = WorkspaceConfirmAction.RESCAN },
                                onClearSession = { pendingConfirmAction = WorkspaceConfirmAction.CLEAR_SESSION },
                                onOpenSettings = { showSettings = true },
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
                                    canSavePdf = (uiState.pages.isNotEmpty() || uiState.sourcePdfUri != null) && !isBusy,
                                    canRunOcr = uiState.pages.isNotEmpty() && !isBusy,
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
                                            onScanClick = { launchDocumentScanner(append = false) },
                                        )
                                    } else {
                                        ScannedDocumentWorkspace(
                                            uiState = uiState,
                                            thumbnailCache = thumbnailCache,
                                            isBusy = isBusy,
                                            onEditPage = viewModel::selectPage,
                                            onRunPageOcr = viewModel::runOcrSinglePage,
                                            onDeletePage = viewModel::deletePage,
                                            onReorderPage = viewModel::reorderPage,
                                            onOpenSavedPdf = { uri ->
                                                openPdfExternally(
                                                    activity = activity,
                                                    localizedContext = localizedContext,
                                                    uri = uri,
                                                    onError = viewModel::onScanError,
                                                )
                                            },
                                            onShareSavedPdf = { uri ->
                                                sharePdfExternally(
                                                    activity = activity,
                                                    localizedContext = localizedContext,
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

                    val confirmAction = pendingConfirmAction
                    if (confirmAction != null && hasScan) {
                        WorkspaceActionConfirmDialog(
                            action = confirmAction,
                            pageCount = uiState.pages.size.coerceAtLeast(1),
                            onDismiss = { pendingConfirmAction = null },
                            onConfirm = {
                                pendingConfirmAction = null
                                when (confirmAction) {
                                    WorkspaceConfirmAction.ADD_PAGES -> launchDocumentScanner(append = true)
                                    WorkspaceConfirmAction.RESCAN -> launchDocumentScanner(append = false)
                                    WorkspaceConfirmAction.CLEAR_SESSION,
                                    WorkspaceConfirmAction.LEAVE_TO_HOME -> viewModel.clearSession()
                                }
                            },
                        )
                    }

                    if (showSaveDialog) {
                        SavePdfDialog(
                            initialFileName = viewModel.defaultPdfFileName(),
                            saveLocationLabel = uiState.saveLocation.displayLabel(),
                            onDismiss = { showSaveDialog = false },
                            onConfirm = { fileName, quality ->
                                showSaveDialog = false
                                viewModel.savePdf(fileName, quality)
                            },
                        )
                    }

                    val selectedPageIndex = uiState.pages.indexOfFirst { it.id == uiState.selectedPageId }
                    if (selectedPageIndex >= 0) {
                        val selectedPage = uiState.pages[selectedPageIndex]
                        PageEditorBottomSheet(
                            page = selectedPage,
                            pageIndex = selectedPageIndex,
                            totalPages = uiState.pages.size,
                            isBusy = isBusy,
                            onSelectFilter = { filter -> viewModel.setPageFilter(selectedPage.id, filter) },
                            onApplyFilterToAll = { viewModel.applyFilterToAllPages(selectedPage.filter) },
                            onRotate = { viewModel.rotatePage(selectedPage.id, 90) },
                            onMoveLeft = { viewModel.movePage(selectedPage.id, -1) },
                            onMoveRight = { viewModel.movePage(selectedPage.id, 1) },
                            onDelete = { viewModel.deletePage(selectedPage.id) },
                            onDismiss = { viewModel.selectPage(null) },
                        )
                    }

                    if (uiState.ocrText != null) {
                        OcrResultBottomSheet(
                            pageLabel = uiState.ocrPageLabel ?: stringResource(R.string.ocr_sheet_title),
                            text = uiState.ocrText.orEmpty(),
                            language = uiState.language,
                            onTextChange = viewModel::updateOcrText,
                            onDismiss = viewModel::dismissOcrSheet,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LokaTopBar(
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
    thumbnailCache: LruCache<String, ImageBitmap>,
    isBusy: Boolean,
    onEditPage: (Long) -> Unit,
    onRunPageOcr: (Long) -> Unit,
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
        while (draggingPageId == activeId) {
            val viewportHeight = gridState.layoutInfo.viewportSize.height.toFloat()
            val pointerY = currentPointerInGrid.y + gridState.layoutInfo.beforeContentPadding
            val scrollDelta = when {
                viewportHeight <= 0f -> 0f
                pointerY < edgeScrollThresholdPx -> {
                    val ratio = ((edgeScrollThresholdPx - pointerY) / edgeScrollThresholdPx).coerceIn(0f, 1f)
                    -maxAutoScrollStepPx * ratio
                }
                pointerY > viewportHeight - edgeScrollThresholdPx -> {
                    val ratio = ((pointerY - (viewportHeight - edgeScrollThresholdPx)) / edgeScrollThresholdPx).coerceIn(0f, 1f)
                    maxAutoScrollStepPx * ratio
                }
                else -> 0f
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
            delay(16L)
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
                onReadPageText = { onRunPageOcr(page.id) },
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
    onReadPageText: () -> Unit,
    onDeletePage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val pageNumber = remember(pageIndex) {
        String.format(Locale.US, "%02d", pageIndex + 1)
    }
    val cacheKey = "${page.uri}|${page.rotationDegrees}|${page.filter}"
    var thumbnail by remember(page.id) { mutableStateOf(thumbnailCache.get(cacheKey)) }

    LaunchedEffect(cacheKey, thumbnailCache) {
        val cached = thumbnailCache.get(cacheKey)
        if (cached != null) {
            thumbnail = cached
        } else {
            val decoded = loadTransformedPageBitmap(
                context = context,
                page = page,
                maxDimensionPx = THUMBNAIL_MAX_DIMENSION_PX,
            )
            if (decoded != null) {
                thumbnailCache.put(cacheKey, decoded)
                thumbnail = decoded
            }
        }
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
                val imageBitmap = thumbnail
                if (imageBitmap != null) {
                    Image(
                        bitmap = imageBitmap,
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
                    .padding(start = 4.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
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
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onEditPage,
                        enabled = !isBusy && !isDragging,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.action_edit_page, pageNumber),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onReadPageText,
                        enabled = !isBusy && !isDragging,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.TextSnippet,
                            contentDescription = stringResource(R.string.action_read_page_text, pageNumber),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onDeletePage,
                        enabled = !isBusy && !isDragging,
                        modifier = Modifier.size(36.dp),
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
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PageEditorBottomSheet(
    page: ScannedPage,
    pageIndex: Int,
    totalPages: Int,
    isBusy: Boolean,
    onSelectFilter: (PageFilter) -> Unit,
    onApplyFilterToAll: () -> Unit,
    onRotate: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pageNumber = remember(pageIndex) {
        String.format(Locale.US, "%02d", pageIndex + 1)
    }

    var previewBitmap by remember(page.id) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(page.id, page.uri, page.rotationDegrees) {
        val decoded = loadTransformedPageBitmap(
            context = context,
            page = page,
            maxDimensionPx = EDITOR_PREVIEW_MAX_DIMENSION_PX,
            filter = PageFilter.ORIGINAL,
        )
        if (decoded != null) {
            previewBitmap = decoded
        }
    }

    val previewColorFilter = remember(page.filter) {
        PageImageProcessor.filterColorMatrixValues(page.filter)?.let {
            ColorFilter.colorMatrix(ColorMatrix(it))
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

                // Live A4 preview card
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
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val imageBitmap = previewBitmap
                        if (imageBitmap != null) {
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = stringResource(R.string.cd_page_preview, pageNumber),
                                contentScale = ContentScale.Fit,
                                colorFilter = previewColorFilter,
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
}

@Composable
private fun filterLabel(filter: PageFilter): String = when (filter) {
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
private fun WorkspaceActionConfirmDialog(
    action: WorkspaceConfirmAction,
    pageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val titleRes: Int
    val messageRes: Int
    val confirmLabelRes: Int
    val isDestructive: Boolean

    when (action) {
        WorkspaceConfirmAction.ADD_PAGES -> {
            titleRes = R.string.confirm_add_pages_title
            messageRes = R.string.confirm_add_pages_message
            confirmLabelRes = R.string.confirm_add_pages_action
            isDestructive = false
        }
        WorkspaceConfirmAction.RESCAN -> {
            titleRes = R.string.confirm_rescan_title
            messageRes = R.string.confirm_rescan_message
            confirmLabelRes = R.string.confirm_rescan_action
            isDestructive = true
        }
        WorkspaceConfirmAction.CLEAR_SESSION -> {
            titleRes = R.string.confirm_clear_title
            messageRes = R.string.confirm_clear_message
            confirmLabelRes = R.string.confirm_clear_action
            isDestructive = true
        }
        WorkspaceConfirmAction.LEAVE_TO_HOME -> {
            titleRes = R.string.confirm_leave_title
            messageRes = R.string.confirm_leave_message
            confirmLabelRes = R.string.confirm_leave_action
            isDestructive = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = stringResource(messageRes, pageCount),
                style = MaterialTheme.typography.bodyMedium,
            )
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
                onClick = onConfirm,
                shape = MaterialTheme.shapes.medium,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(confirmLabelRes),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
private fun SavePdfDialog(
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, PdfQuality) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by remember(defaultStem) { mutableStateOf(defaultStem) }
    var selectedQuality by remember { mutableStateOf(PdfQuality.STANDARD) }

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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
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
                                color = lokaColors.muted,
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
                        text = stringResource(R.string.save_dialog_helper, saveLocationLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = lokaColors.muted,
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.save_dialog_quality_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = lokaColors.muted,
                    )
                    PdfQualityOptionCard(
                        title = stringResource(R.string.pdf_quality_standard_title),
                        description = stringResource(R.string.pdf_quality_standard_desc),
                        isSelected = selectedQuality == PdfQuality.STANDARD,
                        onClick = { selectedQuality = PdfQuality.STANDARD },
                    )
                    PdfQualityOptionCard(
                        title = stringResource(R.string.pdf_quality_compact_title),
                        description = stringResource(R.string.pdf_quality_compact_desc),
                        isSelected = selectedQuality == PdfQuality.COMPACT,
                        onClick = { selectedQuality = PdfQuality.COMPACT },
                    )
                }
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
                    onConfirm(trimmed, selectedQuality)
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

@Composable
private fun PdfQualityOptionCard(
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            lokaColors.raised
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
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { selected = isSelected },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        lokaColors.muted
                    },
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OcrResultBottomSheet(
    pageLabel: String,
    text: String,
    language: AppLanguage,
    onTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lokaColors = LokaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var copiedRecently by remember { mutableStateOf(false) }

    val formattedCharCount = remember(text.length, language) {
        val localeTag = if (language == AppLanguage.EN) "en-US" else "id-ID"
        NumberFormat.getIntegerInstance(Locale.forLanguageTag(localeTag)).format(text.length)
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
    activity: Activity,
    localizedContext: Context,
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
        onError(localizedContext.getString(R.string.error_open_pdf_unavailable))
    }
}

private fun sharePdfExternally(
    activity: Activity,
    localizedContext: Context,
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
        localizedContext.getString(R.string.share_pdf_chooser_title),
    )
    try {
        activity.startActivity(chooser)
    } catch (_: ActivityNotFoundException) {
        onError(localizedContext.getString(R.string.error_share_pdf_unavailable))
    }
}

private suspend fun loadTransformedPageBitmap(
    context: Context,
    page: ScannedPage,
    maxDimensionPx: Int,
    filter: PageFilter = page.filter,
): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching {
        PageImageProcessor.decodeTransformedBitmap(
            context = context,
            uri = page.uri,
            rotationDegrees = page.rotationDegrees,
            filter = filter,
            maxDimensionPx = maxDimensionPx,
        )?.asImageBitmap()
    }.getOrNull()
}
