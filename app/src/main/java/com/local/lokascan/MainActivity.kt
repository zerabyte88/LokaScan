package com.local.lokascan

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.local.lokascan.ui.BusyProgressStrip
import com.local.lokascan.ui.CompressPdfDialog
import com.local.lokascan.ui.EmptyScanWorkspace
import com.local.lokascan.ui.ErrorNoticeBanner
import com.local.lokascan.ui.ExtractTextSourceDialog
import com.local.lokascan.ui.LeaveToolConfirmDialog
import com.local.lokascan.ui.LokaSnackbar
import com.local.lokascan.ui.LokaTopBar
import com.local.lokascan.ui.MergePdfScreen
import com.local.lokascan.ui.OcrResultBottomSheet
import com.local.lokascan.ui.PageEditorBottomSheet
import com.local.lokascan.ui.PdfToWordDialog
import com.local.lokascan.ui.ReorderPdfScreen
import com.local.lokascan.ui.SavePdfDialog
import com.local.lokascan.ui.ScannedDocumentWorkspace
import com.local.lokascan.ui.SettingsScreen
import com.local.lokascan.ui.SimpleSavePdfDialog
import com.local.lokascan.ui.WatermarkPdfDialog
import com.local.lokascan.ui.WorkspaceActionBar
import com.local.lokascan.ui.WorkspaceActionConfirmDialog
import com.local.lokascan.ui.WorkspaceConfirmAction
import com.local.lokascan.ui.theme.LokaScanEasing
import com.local.lokascan.ui.theme.LokaScanTheme
import com.local.lokascan.ui.theme.resolveIsDarkTheme
import com.local.lokascan.util.openDocumentExternally
import com.local.lokascan.util.openPdfExternally
import com.local.lokascan.util.shareDocumentExternally
import com.local.lokascan.util.sharePdfExternally
import com.local.lokascan.util.shareTextExternally

private const val SCAN_PAGE_LIMIT = 50
private const val ID_CARD_SCAN_PAGE_LIMIT = 2

private enum class ActiveScreen {
    HOME_OR_SCAN,
    SETTINGS,
    MERGE_PDF,
    REORDER_PDF,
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
    viewModel: ScanViewModel = viewModel(),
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
        val snackbarHostState = remember { SnackbarHostState() }
        var showSaveDialog by rememberSaveable { mutableStateOf(false) }
        var saveDialogInitialName by rememberSaveable { mutableStateOf("") }
        var showExtractTextSourceDialog by rememberSaveable { mutableStateOf(false) }
        var pendingWatermarkPdfUriString by rememberSaveable { mutableStateOf<String?>(null) }
        var watermarkDialogInitialName by rememberSaveable { mutableStateOf("") }
        var pendingPdfToWordUriString by rememberSaveable { mutableStateOf<String?>(null) }
        var pdfToWordDialogInitialName by rememberSaveable { mutableStateOf("") }
        var mergePickerAppending by rememberSaveable { mutableStateOf(false) }
        var showMergeSaveDialog by rememberSaveable { mutableStateOf(false) }
        var mergeDialogInitialName by rememberSaveable { mutableStateOf("") }
        var showReorderSaveDialog by rememberSaveable { mutableStateOf(false) }
        var reorderDialogInitialName by rememberSaveable { mutableStateOf("") }
        var showLeaveToolConfirm by rememberSaveable { mutableStateOf(false) }
        var pendingConfirmActionName by rememberSaveable { mutableStateOf<String?>(null) }
        var showSettings by rememberSaveable { mutableStateOf(false) }

        val pendingConfirmAction = pendingConfirmActionName?.let { name ->
            WorkspaceConfirmAction.entries.firstOrNull { it.name == name }
        }

        val hasScan = uiState.pages.isNotEmpty() || uiState.sourcePdfUri != null
        val isBusy = uiState.isSavingPdf ||
            uiState.isRunningOcr ||
            uiState.isExportingImage ||
            uiState.busyTaskKind != BusyTaskKind.NONE
        val activeScreen = when {
            showSettings -> ActiveScreen.SETTINGS
            uiState.mergePdfItems != null -> ActiveScreen.MERGE_PDF
            uiState.reorderPdfSession != null -> ActiveScreen.REORDER_PDF
            else -> ActiveScreen.HOME_OR_SCAN
        }

        fun requestLeaveMerge() {
            if (isBusy) return
            if (uiState.mergePdfItems.orEmpty().isNotEmpty()) {
                showLeaveToolConfirm = true
            } else {
                viewModel.closeMergeSession()
            }
        }

        fun requestLeaveReorder() {
            if (isBusy) return
            if (uiState.reorderPdfSession?.hasEdits == true) {
                showLeaveToolConfirm = true
            } else {
                viewModel.closeReorderPdfSession()
            }
        }

        BackHandler(enabled = activeScreen == ActiveScreen.SETTINGS) {
            showSettings = false
        }

        BackHandler(enabled = activeScreen == ActiveScreen.MERGE_PDF) {
            requestLeaveMerge()
        }

        BackHandler(enabled = activeScreen == ActiveScreen.REORDER_PDF) {
            requestLeaveReorder()
        }

        BackHandler(enabled = hasScan && activeScreen == ActiveScreen.HOME_OR_SCAN) {
            when {
                isBusy -> Unit
                uiState.savedDownloadUri != null -> viewModel.clearSession()
                else -> pendingConfirmActionName = WorkspaceConfirmAction.LEAVE_TO_HOME.name
            }
        }

        val watermarkPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                watermarkDialogInitialName = viewModel.defaultWatermarkedPdfFileName(uri)
                pendingWatermarkPdfUriString = uri.toString()
            }
        }

        val pdfToImagesPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.convertPdfToImages(uri)
            }
        }

        val extractTextFilePickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.runOcrFromDocumentUri(uri)
            }
        }

        val mergePdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            val appending = mergePickerAppending
            mergePickerAppending = false
            if (uris.isNotEmpty()) {
                if (appending) {
                    viewModel.addMergeFiles(uris)
                } else {
                    viewModel.startMergeSession(uris)
                }
            }
        }

        val reorderPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.startReorderPdfSession(uri)
            }
        }

        val compressPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.prepareCompressPdf(uri)
            }
        }

        val pdfToWordPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                pdfToWordDialogInitialName = viewModel.defaultDocxFileName(
                    viewModel.resolvePdfDisplayName(uri),
                )
                pendingPdfToWordUriString = uri.toString()
            }
        }

        val scannerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
        ) { activityResult ->
            val consumedMode = viewModel.consumePendingScanMode()
            if (activityResult.resultCode == Activity.RESULT_OK) {
                runCatching {
                    GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
                }.onSuccess { scanResult ->
                    val pdfUri = scanResult?.pdf?.uri
                    val pageUris = scanResult?.pages?.map { it.imageUri }.orEmpty()
                    if (consumedMode == PendingScanMode.EXTRACT_TEXT) {
                        when {
                            pageUris.isNotEmpty() -> viewModel.runOcrFromScannedUris(pageUris)
                            pdfUri != null -> viewModel.runOcrFromDocumentUri(pdfUri)
                            else -> viewModel.onScanError(activity.getString(R.string.error_scan_empty))
                        }
                    } else if (pdfUri != null || pageUris.isNotEmpty()) {
                        viewModel.onScanResult(
                            pdfUri = pdfUri,
                            pageUris = pageUris,
                            append = consumedMode == PendingScanMode.APPEND,
                            idCardMode = consumedMode == PendingScanMode.ID_CARD,
                        )
                    } else {
                        viewModel.onScanError(activity.getString(R.string.error_scan_empty))
                    }
                }.onFailure { error ->
                    val fallback = activity.getString(R.string.error_scan_empty)
                    val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                    viewModel.onScanError(detail ?: fallback)
                }
            }
        }

        fun launchDocumentScanner(mode: PendingScanMode) {
            viewModel.setPendingScanMode(mode)
            val pageLimit = if (mode == PendingScanMode.ID_CARD) {
                ID_CARD_SCAN_PAGE_LIMIT
            } else {
                SCAN_PAGE_LIMIT
            }
            val fallback = activity.getString(R.string.error_scanner_unavailable)
            runCatching {
                val scannerOptions = GmsDocumentScannerOptions.Builder()
                    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE_WITH_FILTER)
                    .setResultFormats(
                        GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                        GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                    )
                    .setGalleryImportAllowed(true)
                    .setPageLimit(pageLimit)
                    .build()
                GmsDocumentScanning.getClient(scannerOptions)
                    .getStartScanIntent(activity)
            }.onSuccess { intentTask ->
                intentTask
                    .addOnSuccessListener { intentSender ->
                        runCatching {
                            scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                        }.onFailure { error ->
                            viewModel.consumePendingScanMode()
                            val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                            viewModel.onScanError(detail ?: fallback)
                        }
                    }
                    .addOnFailureListener { error ->
                        viewModel.consumePendingScanMode()
                        val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                        viewModel.onScanError(detail ?: fallback)
                    }
            }.onFailure { error ->
                viewModel.consumePendingScanMode()
                val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                viewModel.onScanError(detail ?: fallback)
            }
        }

        val undoLabel = stringResource(R.string.action_undo)
        LaunchedEffect(uiState.statusMessageId, uiState.statusMessage == null) {
            val message = uiState.statusMessage
            if (message == null) {
                snackbarHostState.currentSnackbarData?.dismiss()
                return@LaunchedEffect
            }
            val showUndo = uiState.canUndoDelete
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (showUndo) undoLabel else null,
                duration = if (showUndo) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && showUndo) {
                viewModel.undoDeletePage()
            } else {
                viewModel.consumeStatusMessage()
            }
        }

        val sharedBanners: @Composable () -> Unit = {
            AppStatusBanners(
                uiState = uiState,
                isBusy = isBusy,
                onCancelActiveTask = viewModel::cancelActiveTask,
                onDismissError = viewModel::consumeErrorMessage,
            )
        }
        val sharedSnackbarHost: @Composable () -> Unit = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                LokaSnackbar(snackbarData = data)
            }
        }

        AnimatedContent(
            targetState = activeScreen,
            transitionSpec = {
                fadeIn(tween(220, easing = LokaScanEasing)) togetherWith
                    fadeOut(tween(160, easing = LokaScanEasing))
            },
            label = "screen_transition",
        ) { screen ->
            when (screen) {
                ActiveScreen.SETTINGS -> {
                    SettingsScreen(
                        activity = activity,
                        currentLanguage = uiState.language,
                        onSelectLanguage = { selected ->
                            if (selected != uiState.language) {
                                viewModel.setLanguage(selected)
                                activity.recreate()
                            }
                        },
                        currentThemeMode = uiState.themeMode,
                        onSelectThemeMode = viewModel::setThemeMode,
                        currentSaveLocation = uiState.saveLocation,
                        onSelectDefaultSaveLocation = viewModel::setDefaultSaveLocation,
                        onSelectCustomSaveLocation = viewModel::setCustomSaveLocation,
                        onBack = { showSettings = false },
                    )
                }

                ActiveScreen.MERGE_PDF -> {
                    val mergeItems = uiState.mergePdfItems.orEmpty()
                    MergePdfScreen(
                        items = mergeItems,
                        isBusy = isBusy,
                        onMoveItem = viewModel::moveMergeFile,
                        onRemoveItem = viewModel::removeMergeFile,
                        onAddFiles = {
                            mergePickerAppending = true
                            runCatching {
                                mergePdfPickerLauncher.launch(arrayOf("application/pdf"))
                            }.onFailure { error ->
                                mergePickerAppending = false
                                viewModel.onScanError(error.localizedMessage.orEmpty())
                            }
                        },
                        onMergeAndSave = {
                            mergeDialogInitialName = viewModel.defaultMergedPdfFileName()
                            showMergeSaveDialog = true
                        },
                        onBack = ::requestLeaveMerge,
                        bannerContent = sharedBanners,
                        snackbarHost = sharedSnackbarHost,
                    )
                }

                ActiveScreen.REORDER_PDF -> {
                    val reorderSession = uiState.reorderPdfSession
                    if (reorderSession != null) {
                        ReorderPdfScreen(
                            session = reorderSession,
                            thumbnailCache = viewModel.thumbnailCache,
                            isBusy = isBusy,
                            onReorderPage = viewModel::reorderExistingPdfPage,
                            onRotatePage = { pageId -> viewModel.rotateExistingPdfPage(pageId, 90) },
                            onDeletePage = viewModel::deleteExistingPdfPage,
                            onSavePdf = {
                                reorderDialogInitialName = viewModel.defaultEditedPdfFileName(
                                    reorderSession.displayName,
                                )
                                showReorderSaveDialog = true
                            },
                            onBack = ::requestLeaveReorder,
                            bannerContent = sharedBanners,
                            snackbarHost = sharedSnackbarHost,
                        )
                    }
                }

                ActiveScreen.HOME_OR_SCAN -> {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        contentWindowInsets = WindowInsets.systemBars,
                        topBar = {
                            LokaTopBar(
                                hasScan = hasScan,
                                isBusy = isBusy,
                                onAddPages = { launchDocumentScanner(PendingScanMode.APPEND) },
                                onRescan = { pendingConfirmActionName = WorkspaceConfirmAction.RESCAN.name },
                                onClearSession = {
                                    pendingConfirmActionName = WorkspaceConfirmAction.CLEAR_SESSION.name
                                },
                                onOpenSettings = { showSettings = true },
                            )
                        },
                        floatingActionButtonPosition = FabPosition.Center,
                        floatingActionButton = {
                            AnimatedVisibility(
                                visible = !hasScan,
                                enter = fadeIn(tween(220, easing = LokaScanEasing)) +
                                    scaleIn(tween(220, easing = LokaScanEasing), initialScale = 0.85f),
                                exit = fadeOut(tween(160, easing = LokaScanEasing)) +
                                    scaleOut(tween(160, easing = LokaScanEasing), targetScale = 0.85f),
                            ) {
                                FloatingActionButton(
                                    onClick = {
                                        if (!isBusy) {
                                            launchDocumentScanner(PendingScanMode.NORMAL)
                                        }
                                    },
                                    shape = CircleShape,
                                    containerColor = if (isBusy) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = stringResource(R.string.action_scan_document),
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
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
                                    onSavePdf = {
                                        saveDialogInitialName = viewModel.defaultPdfFileName()
                                        showSaveDialog = true
                                    },
                                )
                            }
                        },
                        snackbarHost = sharedSnackbarHost,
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
                                sharedBanners()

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
                                            recentExports = uiState.recentExports,
                                            isBusy = isBusy,
                                            onAddWatermarkClick = {
                                                runCatching {
                                                    watermarkPdfPickerLauncher.launch(arrayOf("application/pdf"))
                                                }.onFailure { error ->
                                                    viewModel.onScanError(
                                                        error.localizedMessage.orEmpty(),
                                                    )
                                                }
                                            },
                                            onIdCardScanClick = {
                                                launchDocumentScanner(PendingScanMode.ID_CARD)
                                            },
                                            onPdfToImagesClick = {
                                                runCatching {
                                                    pdfToImagesPickerLauncher.launch(arrayOf("application/pdf"))
                                                }.onFailure { error ->
                                                    viewModel.onScanError(
                                                        error.localizedMessage.orEmpty(),
                                                    )
                                                }
                                            },
                                            onExtractTextClick = {
                                                showExtractTextSourceDialog = true
                                            },
                                            onMergePdfClick = {
                                                mergePickerAppending = false
                                                runCatching {
                                                    mergePdfPickerLauncher.launch(arrayOf("application/pdf"))
                                                }.onFailure { error ->
                                                    viewModel.onScanError(
                                                        error.localizedMessage.orEmpty(),
                                                    )
                                                }
                                            },
                                            onReorderPdfClick = {
                                                runCatching {
                                                    reorderPdfPickerLauncher.launch(arrayOf("application/pdf"))
                                                }.onFailure { error ->
                                                    viewModel.onScanError(
                                                        error.localizedMessage.orEmpty(),
                                                    )
                                                }
                                            },
                                            onCompressPdfClick = {
                                                runCatching {
                                                    compressPdfPickerLauncher.launch(arrayOf("application/pdf"))
                                                }.onFailure { error ->
                                                    viewModel.onScanError(
                                                        error.localizedMessage.orEmpty(),
                                                    )
                                                }
                                            },
                                            onPdfToWordClick = {
                                                runCatching {
                                                    pdfToWordPickerLauncher.launch(arrayOf("application/pdf"))
                                                }.onFailure { error ->
                                                    viewModel.onScanError(
                                                        error.localizedMessage.orEmpty(),
                                                    )
                                                }
                                            },
                                            onOpenRecentExport = { item ->
                                                val parsedUri = runCatching { Uri.parse(item.uri) }.getOrNull()
                                                if (parsedUri != null && viewModel.isUriReadable(parsedUri)) {
                                                    openDocumentExternally(
                                                        activity = activity,
                                                        uri = parsedUri,
                                                        mimeType = item.mimeType,
                                                        onError = viewModel::onScanError,
                                                    )
                                                } else {
                                                    viewModel.onRecentExportMissing(item.uri)
                                                }
                                            },
                                            onShareRecentExport = { item ->
                                                val parsedUri = runCatching { Uri.parse(item.uri) }.getOrNull()
                                                if (parsedUri != null && viewModel.isUriReadable(parsedUri)) {
                                                    shareDocumentExternally(
                                                        activity = activity,
                                                        uri = parsedUri,
                                                        mimeType = item.mimeType,
                                                        onError = viewModel::onScanError,
                                                    )
                                                } else {
                                                    viewModel.onRecentExportMissing(item.uri)
                                                }
                                            },
                                            onRemoveRecentExport = { item ->
                                                viewModel.removeRecentExport(item.uri)
                                            },
                                            onClearRecentExports = viewModel::clearRecentExports,
                                        )
                                    } else {
                                        ScannedDocumentWorkspace(
                                            uiState = uiState,
                                            thumbnailCache = viewModel.thumbnailCache,
                                            isBusy = isBusy,
                                            onEditPage = viewModel::selectPage,
                                            onDeletePage = viewModel::deletePage,
                                            onReorderPage = viewModel::reorderPage,
                                            onOpenSavedPdf = { uri ->
                                                openPdfExternally(
                                                    activity = activity,
                                                    uri = uri,
                                                    onError = viewModel::onScanError,
                                                )
                                            },
                                            onShareSavedPdf = { uri ->
                                                sharePdfExternally(
                                                    activity = activity,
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
                }
            }
        }

        if (activeScreen != ActiveScreen.SETTINGS) {
            if (pendingConfirmAction != null && hasScan) {
                WorkspaceActionConfirmDialog(
                    action = pendingConfirmAction,
                    pageCount = uiState.pages.size.coerceAtLeast(1),
                    onDismiss = { pendingConfirmActionName = null },
                    onConfirm = {
                        pendingConfirmActionName = null
                        when (pendingConfirmAction) {
                            WorkspaceConfirmAction.RESCAN ->
                                launchDocumentScanner(PendingScanMode.NORMAL)
                            WorkspaceConfirmAction.CLEAR_SESSION,
                            WorkspaceConfirmAction.LEAVE_TO_HOME -> viewModel.clearSession()
                        }
                    },
                )
            }

            if (showLeaveToolConfirm && (activeScreen == ActiveScreen.MERGE_PDF || activeScreen == ActiveScreen.REORDER_PDF)) {
                LeaveToolConfirmDialog(
                    onDismiss = { showLeaveToolConfirm = false },
                    onConfirm = {
                        showLeaveToolConfirm = false
                        when (activeScreen) {
                            ActiveScreen.MERGE_PDF -> viewModel.closeMergeSession()
                            ActiveScreen.REORDER_PDF -> viewModel.closeReorderPdfSession()
                            else -> Unit
                        }
                    },
                )
            }

            if (showSaveDialog) {
                val effectiveInitialName = saveDialogInitialName.ifBlank {
                    viewModel.defaultPdfFileName().also { saveDialogInitialName = it }
                }
                SavePdfDialog(
                    initialFileName = effectiveInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    pageCount = uiState.pages.size,
                    initialLayoutMode = uiState.preferredPdfLayoutMode,
                    onDismiss = { showSaveDialog = false },
                    onConfirm = { fileName, quality, layoutMode, watermarkText ->
                        showSaveDialog = false
                        viewModel.savePdf(
                            rawName = fileName,
                            quality = quality,
                            layoutMode = layoutMode,
                            watermarkText = watermarkText,
                        )
                    },
                )
            }

            if (showMergeSaveDialog && uiState.mergePdfItems != null) {
                val effectiveInitialName = mergeDialogInitialName.ifBlank {
                    viewModel.defaultMergedPdfFileName().also { mergeDialogInitialName = it }
                }
                SimpleSavePdfDialog(
                    title = stringResource(R.string.merge_dialog_title),
                    initialFileName = effectiveInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    confirmLabel = stringResource(R.string.action_save),
                    onDismiss = { showMergeSaveDialog = false },
                    onConfirm = { fileName ->
                        showMergeSaveDialog = false
                        viewModel.saveMergedPdf(fileName)
                    },
                )
            }

            if (showReorderSaveDialog && uiState.reorderPdfSession != null) {
                val session = uiState.reorderPdfSession!!
                val effectiveInitialName = reorderDialogInitialName.ifBlank {
                    viewModel.defaultEditedPdfFileName(session.displayName)
                        .also { reorderDialogInitialName = it }
                }
                SimpleSavePdfDialog(
                    title = stringResource(R.string.reorder_dialog_title),
                    initialFileName = effectiveInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    confirmLabel = stringResource(R.string.action_save),
                    onDismiss = { showReorderSaveDialog = false },
                    onConfirm = { fileName ->
                        showReorderSaveDialog = false
                        viewModel.saveReorderedPdf(fileName)
                    },
                )
            }

            val compressTarget = uiState.compressPdfTarget
            if (compressTarget != null) {
                val initialCompressedName = remember(compressTarget.sourceUri) {
                    viewModel.defaultCompressedPdfFileName(compressTarget.displayName)
                }
                CompressPdfDialog(
                    target = compressTarget,
                    initialFileName = initialCompressedName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = viewModel::dismissCompressPdfDialog,
                    onConfirm = { fileName, level ->
                        viewModel.compressExistingPdf(
                            target = compressTarget,
                            rawName = fileName,
                            level = level,
                        )
                    },
                )
            }

            val pendingWatermarkUri = pendingWatermarkPdfUriString?.let {
                runCatching { Uri.parse(it) }.getOrNull()
            }
            if (pendingWatermarkUri != null) {
                WatermarkPdfDialog(
                    initialFileName = watermarkDialogInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = { pendingWatermarkPdfUriString = null },
                    onConfirm = { fileName, watermarkText ->
                        pendingWatermarkPdfUriString = null
                        viewModel.watermarkExistingPdf(
                            sourcePdfUri = pendingWatermarkUri,
                            rawName = fileName,
                            watermarkText = watermarkText,
                        )
                    },
                )
            }

            val pendingPdfToWordUri = pendingPdfToWordUriString?.let {
                runCatching { Uri.parse(it) }.getOrNull()
            }
            if (pendingPdfToWordUri != null) {
                PdfToWordDialog(
                    initialFileName = pdfToWordDialogInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = { pendingPdfToWordUriString = null },
                    onConfirm = { fileName ->
                        pendingPdfToWordUriString = null
                        viewModel.convertPdfToWord(
                            sourcePdfUri = pendingPdfToWordUri,
                            rawName = fileName,
                        )
                    },
                )
            }

            if (showExtractTextSourceDialog) {
                ExtractTextSourceDialog(
                    onScanClick = {
                        showExtractTextSourceDialog = false
                        launchDocumentScanner(PendingScanMode.EXTRACT_TEXT)
                    },
                    onPickFileClick = {
                        showExtractTextSourceDialog = false
                        runCatching {
                            extractTextFilePickerLauncher.launch(
                                arrayOf("image/*", "application/pdf"),
                            )
                        }.onFailure { error ->
                            viewModel.onScanError(error.localizedMessage.orEmpty())
                        }
                    },
                    onDismiss = { showExtractTextSourceDialog = false },
                )
            }

            val selectedPageIndex = uiState.pages.indexOfFirst { it.id == uiState.selectedPageId }
            if (selectedPageIndex >= 0 && activeScreen == ActiveScreen.HOME_OR_SCAN) {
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
                    onExportJpeg = {
                        viewModel.selectPage(null)
                        viewModel.exportPageAsJpeg(selectedPage.id)
                    },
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
                    onShareText = { textToShare ->
                        shareTextExternally(
                            activity = activity,
                            text = textToShare,
                            onError = viewModel::onScanError,
                        )
                    },
                    onDismiss = viewModel::dismissOcrSheet,
                )
            }
        }
    }
}

@Composable
private fun AppStatusBanners(
    uiState: ScanUiState,
    isBusy: Boolean,
    onCancelActiveTask: () -> Unit,
    onDismissError: () -> Unit,
) {
    AnimatedVisibility(
        visible = isBusy,
        enter = fadeIn(tween(200, easing = LokaScanEasing)) +
            expandVertically(tween(240, easing = LokaScanEasing)),
        exit = fadeOut(tween(160, easing = LokaScanEasing)) +
            shrinkVertically(tween(200, easing = LokaScanEasing)),
    ) {
        val progressCurrent = uiState.busyProgressCurrent
        val progressTotal = uiState.busyProgressTotal
        val busyLabel = when (uiState.busyTaskKind) {
            BusyTaskKind.LOADING_PDF ->
                stringResource(R.string.status_loading_pdf)
            BusyTaskKind.MERGING_PDF ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_merging_pdf_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_saving_pdf)
                }
            BusyTaskKind.REORDERING_PDF ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_reordering_pdf_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_saving_pdf)
                }
            BusyTaskKind.COMPRESSING_PDF ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_compressing_pdf_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_compressing_pdf)
                }
            BusyTaskKind.CONVERTING_PDF_IMAGES ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(
                        R.string.status_converting_pdf_images_progress,
                        progressCurrent,
                        progressTotal,
                    )
                } else {
                    stringResource(R.string.status_exporting_image)
                }
            BusyTaskKind.CONVERTING_PDF_WORD ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(
                        R.string.status_converting_pdf_word_progress,
                        progressCurrent,
                        progressTotal,
                    )
                } else {
                    stringResource(R.string.status_converting_pdf_word)
                }
            BusyTaskKind.RUNNING_OCR ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_running_ocr_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_running_ocr)
                }
            BusyTaskKind.SAVING_PDF ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_saving_pdf_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_saving_pdf)
                }
            BusyTaskKind.EXPORTING_IMAGE ->
                stringResource(R.string.status_exporting_image)
            BusyTaskKind.NONE -> when {
                uiState.isSavingPdf && progressCurrent != null && progressTotal != null ->
                    stringResource(R.string.status_saving_pdf_progress, progressCurrent, progressTotal)
                uiState.isSavingPdf ->
                    stringResource(R.string.status_saving_pdf)
                uiState.isRunningOcr && progressCurrent != null && progressTotal != null ->
                    stringResource(R.string.status_running_ocr_progress, progressCurrent, progressTotal)
                uiState.isRunningOcr ->
                    stringResource(R.string.status_running_ocr)
                uiState.isExportingImage && progressCurrent != null && progressTotal != null ->
                    stringResource(
                        R.string.status_converting_pdf_images_progress,
                        progressCurrent,
                        progressTotal,
                    )
                else ->
                    stringResource(R.string.status_exporting_image)
            }
        }
        BusyProgressStrip(
            label = busyLabel,
            progressCurrent = progressCurrent,
            progressTotal = progressTotal,
            onCancel = onCancelActiveTask,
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
            onDismiss = onDismissError,
        )
    }
}
