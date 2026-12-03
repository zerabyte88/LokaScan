package com.local.lokascan

import android.app.Activity
import android.content.Context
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
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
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
import com.local.lokascan.ui.EmptyScanWorkspace
import com.local.lokascan.ui.ErrorNoticeBanner
import com.local.lokascan.ui.LokaSnackbar
import com.local.lokascan.ui.LokaTopBar
import com.local.lokascan.ui.OcrResultBottomSheet
import com.local.lokascan.ui.PageEditorBottomSheet
import com.local.lokascan.ui.SavePdfDialog
import com.local.lokascan.ui.ScannedDocumentWorkspace
import com.local.lokascan.ui.SettingsScreen
import com.local.lokascan.ui.WorkspaceActionBar
import com.local.lokascan.ui.WorkspaceActionConfirmDialog
import com.local.lokascan.ui.WorkspaceConfirmAction
import com.local.lokascan.ui.theme.LokaScanEasing
import com.local.lokascan.ui.theme.LokaScanTheme
import com.local.lokascan.ui.theme.resolveIsDarkTheme
import com.local.lokascan.util.openPdfExternally
import com.local.lokascan.util.sharePdfExternally
import com.local.lokascan.util.shareTextExternally

private const val SCAN_PAGE_LIMIT = 50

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
        var pendingConfirmActionName by rememberSaveable { mutableStateOf<String?>(null) }
        var showSettings by rememberSaveable { mutableStateOf(false) }

        val pendingConfirmAction = pendingConfirmActionName?.let { name ->
            WorkspaceConfirmAction.entries.firstOrNull { it.name == name }
        }

        val hasScan = uiState.pages.isNotEmpty() || uiState.sourcePdfUri != null
        val isBusy = uiState.isSavingPdf || uiState.isRunningOcr || uiState.isExportingImage

        BackHandler(enabled = showSettings) {
            showSettings = false
        }

        BackHandler(enabled = hasScan && !showSettings) {
            when {
                isBusy -> Unit
                uiState.savedDownloadUri != null -> viewModel.clearSession()
                else -> pendingConfirmActionName = WorkspaceConfirmAction.LEAVE_TO_HOME.name
            }
        }

        val scannerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
        ) { activityResult ->
            val shouldAppend = viewModel.consumePendingAppendScan()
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
                            append = shouldAppend,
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

        fun launchDocumentScanner(append: Boolean) {
            viewModel.setPendingAppendScan(append)
            val fallback = activity.getString(R.string.error_scanner_unavailable)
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
                            viewModel.consumePendingAppendScan()
                            val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                            viewModel.onScanError(detail ?: fallback)
                        }
                    }
                    .addOnFailureListener { error ->
                        viewModel.consumePendingAppendScan()
                        val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
                        viewModel.onScanError(detail ?: fallback)
                    }
            }.onFailure { error ->
                viewModel.consumePendingAppendScan()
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
                            onAddPages = { launchDocumentScanner(append = true) },
                            onRescan = { pendingConfirmActionName = WorkspaceConfirmAction.RESCAN.name },
                            onClearSession = {
                                pendingConfirmActionName = WorkspaceConfirmAction.CLEAR_SESSION.name
                            },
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
                                onSavePdf = {
                                    saveDialogInitialName = viewModel.defaultPdfFileName()
                                    showSaveDialog = true
                                },
                                onReadAllText = viewModel::runOcrAllPages,
                            )
                        }
                    },
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            LokaSnackbar(snackbarData = data)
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
                                val progressCurrent = uiState.busyProgressCurrent
                                val progressTotal = uiState.busyProgressTotal
                                val busyLabel = when {
                                    uiState.isSavingPdf && progressCurrent != null && progressTotal != null ->
                                        stringResource(
                                            R.string.status_saving_pdf_progress,
                                            progressCurrent,
                                            progressTotal,
                                        )
                                    uiState.isSavingPdf ->
                                        stringResource(R.string.status_saving_pdf)
                                    uiState.isRunningOcr && progressCurrent != null && progressTotal != null ->
                                        stringResource(
                                            R.string.status_running_ocr_progress,
                                            progressCurrent,
                                            progressTotal,
                                        )
                                    uiState.isRunningOcr ->
                                        stringResource(R.string.status_running_ocr)
                                    else ->
                                        stringResource(R.string.status_exporting_image)
                                }
                                BusyProgressStrip(
                                    label = busyLabel,
                                    progressCurrent = progressCurrent,
                                    progressTotal = progressTotal,
                                    onCancel = viewModel::cancelActiveTask,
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
                                    onDismiss = viewModel::consumeErrorMessage,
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
                                        thumbnailCache = viewModel.thumbnailCache,
                                        isBusy = isBusy,
                                        onEditPage = viewModel::selectPage,
                                        onRunPageOcr = viewModel::runOcrSinglePage,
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

                if (pendingConfirmAction != null && hasScan) {
                    WorkspaceActionConfirmDialog(
                        action = pendingConfirmAction,
                        pageCount = uiState.pages.size.coerceAtLeast(1),
                        onDismiss = { pendingConfirmActionName = null },
                        onConfirm = {
                            pendingConfirmActionName = null
                            when (pendingConfirmAction) {
                                WorkspaceConfirmAction.RESCAN -> launchDocumentScanner(append = false)
                                WorkspaceConfirmAction.CLEAR_SESSION,
                                WorkspaceConfirmAction.LEAVE_TO_HOME -> viewModel.clearSession()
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
}
