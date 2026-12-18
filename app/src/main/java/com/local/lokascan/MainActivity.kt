package com.local.lokascan

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.IntentCompat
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
import com.local.lokascan.ui.AllFeaturesScreen
import com.local.lokascan.ui.BusyProgressStrip
import com.local.lokascan.ui.ClearRecentsConfirmDialog
import com.local.lokascan.ui.CompressPdfDialog
import com.local.lokascan.ui.EmptyScanWorkspace
import com.local.lokascan.ui.ErrorNoticeBanner
import com.local.lokascan.ui.ExtractTextSourceDialog
import com.local.lokascan.ui.IncomingImagesActionDialog
import com.local.lokascan.ui.IncomingPdfActionsDialog
import com.local.lokascan.ui.LeaveToolConfirmDialog
import com.local.lokascan.ui.LokaSnackbar
import com.local.lokascan.ui.LokaTopBar
import com.local.lokascan.ui.MergePdfScreen
import com.local.lokascan.ui.OcrResultBottomSheet
import com.local.lokascan.ui.PageEditorBottomSheet
import com.local.lokascan.ui.PageEditorLabels
import com.local.lokascan.ui.PageNumbersPdfDialog
import com.local.lokascan.ui.PdfPreviewDialog
import com.local.lokascan.ui.PdfPreviewStrings
import com.local.lokascan.ui.PdfRedactScreen
import com.local.lokascan.ui.PdfRedactStrings
import com.local.lokascan.ui.PdfToWordDialog
import com.local.lokascan.ui.ProtectPdfDialog
import com.local.lokascan.ui.RecentsHistoryScreen
import com.local.lokascan.ui.ReorderPdfScreen
import com.local.lokascan.ui.SanitizePdfDialog
import com.local.lokascan.ui.SavePdfDialog
import com.local.lokascan.ui.ScannedDocumentWorkspace
import com.local.lokascan.ui.SettingsScreen
import com.local.lokascan.ui.SignPdfScreen
import com.local.lokascan.ui.SignaturePadDialog
import com.local.lokascan.ui.SimpleSavePdfDialog
import com.local.lokascan.ui.SplitPdfDialog
import com.local.lokascan.ui.UnlockPdfDialog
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
private const val ACTION_SHORTCUT_SCAN = "com.local.lokascan.action.SHORTCUT_SCAN"
private const val ACTION_SHORTCUT_ID_CARD = "com.local.lokascan.action.SHORTCUT_ID_CARD"
private const val ACTION_SHORTCUT_EXTRACT_TEXT = "com.local.lokascan.action.SHORTCUT_EXTRACT_TEXT"

private enum class ActiveScreen {
    HOME_OR_SCAN,
    ALL_FEATURES,
    RECENTS,
    SETTINGS,
    MERGE_PDF,
    REORDER_PDF,
    SIGN_PDF,
    REDACT_PDF,
}

private enum class IncomingShareKind {
    PDF,
    IMAGES,
}

private data class ParsedIncomingShare(
    val kind: IncomingShareKind,
    val uris: List<Uri>,
)

private fun extractActionableIntent(intent: Intent?): Intent? {
    val action = intent?.action ?: return null
    return when (action) {
        Intent.ACTION_SEND,
        Intent.ACTION_SEND_MULTIPLE,
        Intent.ACTION_VIEW,
        ACTION_SHORTCUT_SCAN,
        ACTION_SHORTCUT_ID_CARD,
        ACTION_SHORTCUT_EXTRACT_TEXT -> intent
        else -> null
    }
}

private fun isPdfMimeOrUri(mimeType: String?, uri: Uri): Boolean {
    if (mimeType.equals("application/pdf", ignoreCase = true)) return true
    if (mimeType == null) {
        val lastSegment = uri.lastPathSegment.orEmpty()
        if (lastSegment.endsWith(".pdf", ignoreCase = true)) return true
    }
    return false
}

private fun isImageMimeOrUri(mimeType: String?, uri: Uri): Boolean {
    if (mimeType?.startsWith("image/", ignoreCase = true) == true) return true
    if (mimeType == null) {
        val lower = uri.lastPathSegment.orEmpty().lowercase()
        if (lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".png") ||
            lower.endsWith(".webp") ||
            lower.endsWith(".heic")
        ) {
            return true
        }
    }
    return false
}

private fun parseIncomingShareIntent(
    intent: Intent,
    contentResolver: ContentResolver,
): ParsedIncomingShare? {
    val action = intent.action ?: return null
    val rawType = intent.type
    val collectedUris = ArrayList<Uri>()

    when (action) {
        Intent.ACTION_VIEW -> {
            intent.data?.let { collectedUris.add(it) }
        }

        Intent.ACTION_SEND -> {
            val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            val fallbackClipUri = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            val uri = streamUri ?: fallbackClipUri ?: intent.data
            if (uri != null) {
                collectedUris.add(uri)
            }
        }

        Intent.ACTION_SEND_MULTIPLE -> {
            val streamList = IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java,
            )
            if (!streamList.isNullOrEmpty()) {
                collectedUris.addAll(streamList)
            } else {
                val clipData = intent.clipData
                if (clipData != null) {
                    for (i in 0 until clipData.itemCount) {
                        clipData.getItemAt(i)?.uri?.let { collectedUris.add(it) }
                    }
                }
            }
        }

        else -> return null
    }

    val distinctUris = collectedUris.distinct()
    if (distinctUris.isEmpty()) return null

    val pdfUris = ArrayList<Uri>()
    val imageUris = ArrayList<Uri>()
    for (uri in distinctUris) {
        val resolvedType = runCatching { contentResolver.getType(uri) }.getOrNull() ?: rawType
        when {
            isPdfMimeOrUri(resolvedType, uri) -> pdfUris.add(uri)
            isImageMimeOrUri(resolvedType, uri) -> imageUris.add(uri)
            rawType.equals("application/pdf", ignoreCase = true) -> pdfUris.add(uri)
            rawType?.startsWith("image/", ignoreCase = true) == true -> imageUris.add(uri)
        }
    }

    return when {
        pdfUris.isNotEmpty() -> ParsedIncomingShare(IncomingShareKind.PDF, pdfUris)
        imageUris.isNotEmpty() -> ParsedIncomingShare(IncomingShareKind.IMAGES, imageUris)
        else -> null
    }
}

class MainActivity : ComponentActivity() {
    private val incomingIntentState = mutableStateOf<Intent?>(null)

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
        if (savedInstanceState == null) {
            incomingIntentState.value = extractActionableIntent(intent)
        }
        setContent {
            LokaScanApp(
                activity = this,
                incomingIntent = incomingIntentState.value,
                onConsumeIncomingIntent = {
                    incomingIntentState.value = null
                    setIntent(Intent(Intent.ACTION_MAIN))
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntentState.value = extractActionableIntent(intent)
    }
}

@Composable
private fun LokaScanApp(
    activity: Activity,
    incomingIntent: Intent?,
    onConsumeIncomingIntent: () -> Unit,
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
        var pendingProtectPdfUriString by rememberSaveable { mutableStateOf<String?>(null) }
        var protectDialogInitialName by rememberSaveable { mutableStateOf("") }
        var pendingUnlockPdfUriString by rememberSaveable { mutableStateOf<String?>(null) }
        var unlockDialogInitialName by rememberSaveable { mutableStateOf("") }
        var showSignaturePadDialog by rememberSaveable { mutableStateOf(false) }
        var showSignSaveDialog by rememberSaveable { mutableStateOf(false) }
        var signDialogInitialName by rememberSaveable { mutableStateOf("") }
        var showRedactSaveDialog by rememberSaveable { mutableStateOf(false) }
        var redactDialogInitialName by rememberSaveable { mutableStateOf("") }
        var pendingRedactions by remember { mutableStateOf<List<PdfRedactionRect>>(emptyList()) }
        var previewPdfUriString by rememberSaveable { mutableStateOf<String?>(null) }
        var previewPdfTitle by rememberSaveable { mutableStateOf("") }
        var mergePickerAppending by rememberSaveable { mutableStateOf(false) }
        var showMergeSaveDialog by rememberSaveable { mutableStateOf(false) }
        var mergeDialogInitialName by rememberSaveable { mutableStateOf("") }
        var showReorderSaveDialog by rememberSaveable { mutableStateOf(false) }
        var reorderDialogInitialName by rememberSaveable { mutableStateOf("") }
        var showLeaveToolConfirm by rememberSaveable { mutableStateOf(false) }
        var showClearRecentsConfirm by rememberSaveable { mutableStateOf(false) }
        var pendingConfirmActionName by rememberSaveable { mutableStateOf<String?>(null) }
        var showSettings by rememberSaveable { mutableStateOf(false) }
        var showAllFeatures by rememberSaveable { mutableStateOf(false) }
        var showRecentsHistory by rememberSaveable { mutableStateOf(false) }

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
            uiState.signPdfSession != null -> ActiveScreen.SIGN_PDF
            uiState.redactPdfSession != null -> ActiveScreen.REDACT_PDF
            showAllFeatures && !hasScan -> ActiveScreen.ALL_FEATURES
            showRecentsHistory && !hasScan -> ActiveScreen.RECENTS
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

        fun requestLeaveSign() {
            if (isBusy) return
            showLeaveToolConfirm = true
        }

        fun requestLeaveRedact() {
            if (isBusy) return
            showLeaveToolConfirm = true
        }

        val activeSignSourceUri = uiState.signPdfSession?.sourceUri
        LaunchedEffect(activeSignSourceUri) {
            if (activeSignSourceUri != null && !viewModel.hasSavedSignature()) {
                showSignaturePadDialog = true
            }
        }

        BackHandler(enabled = activeScreen == ActiveScreen.SETTINGS) {
            showSettings = false
        }

        BackHandler(enabled = activeScreen == ActiveScreen.ALL_FEATURES) {
            showAllFeatures = false
        }

        BackHandler(enabled = activeScreen == ActiveScreen.RECENTS) {
            showRecentsHistory = false
        }

        BackHandler(enabled = activeScreen == ActiveScreen.MERGE_PDF) {
            requestLeaveMerge()
        }

        BackHandler(enabled = activeScreen == ActiveScreen.REORDER_PDF) {
            requestLeaveReorder()
        }

        BackHandler(enabled = activeScreen == ActiveScreen.SIGN_PDF) {
            requestLeaveSign()
        }

        BackHandler(enabled = activeScreen == ActiveScreen.REDACT_PDF) {
            requestLeaveRedact()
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

        val protectPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                protectDialogInitialName = viewModel.defaultProtectedPdfFileName(uri)
                pendingProtectPdfUriString = uri.toString()
            }
        }

        val signPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.startSignPdfSession(uri)
            }
        }

        val unlockPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                unlockDialogInitialName = viewModel.defaultUnlockedPdfFileName(uri)
                pendingUnlockPdfUriString = uri.toString()
            }
        }

        val splitPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.prepareSplitPdf(uri)
            }
        }

        val redactPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.startRedactPdfSession(uri)
            }
        }

        val sanitizePdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.prepareSanitizePdf(uri)
            }
        }

        val pageNumbersPdfPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.preparePageNumbersPdf(uri)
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

        LaunchedEffect(incomingIntent) {
            val intentToProcess = incomingIntent ?: return@LaunchedEffect
            onConsumeIncomingIntent()
            showSettings = false
            showAllFeatures = false
            showRecentsHistory = false
            when (intentToProcess.action) {
                ACTION_SHORTCUT_SCAN -> {
                    if (!isBusy) launchDocumentScanner(PendingScanMode.NORMAL)
                    return@LaunchedEffect
                }
                ACTION_SHORTCUT_ID_CARD -> {
                    if (!isBusy) launchDocumentScanner(PendingScanMode.ID_CARD)
                    return@LaunchedEffect
                }
                ACTION_SHORTCUT_EXTRACT_TEXT -> {
                    if (!isBusy) showExtractTextSourceDialog = true
                    return@LaunchedEffect
                }
            }
            val parsed = parseIncomingShareIntent(intentToProcess, activity.contentResolver)
            if (parsed == null) {
                viewModel.onScanError(activity.getString(R.string.error_incoming_file_unreadable))
                return@LaunchedEffect
            }
            when (parsed.kind) {
                IncomingShareKind.PDF -> viewModel.handleIncomingPdfUris(parsed.uris)
                IncomingShareKind.IMAGES -> viewModel.handleIncomingImageUris(parsed.uris)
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
        val handleFeatureClick: (HomeFeature) -> Unit = { feature ->
            showAllFeatures = false
            when (feature) {
                HomeFeature.WATERMARK -> {
                    runCatching {
                        watermarkPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.ID_CARD -> {
                    launchDocumentScanner(PendingScanMode.ID_CARD)
                }
                HomeFeature.PDF_TO_IMAGES -> {
                    runCatching {
                        pdfToImagesPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.EXTRACT_TEXT -> {
                    showExtractTextSourceDialog = true
                }
                HomeFeature.MERGE_PDF -> {
                    mergePickerAppending = false
                    runCatching {
                        mergePdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.REORDER_PDF -> {
                    runCatching {
                        reorderPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.COMPRESS_PDF -> {
                    runCatching {
                        compressPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.PDF_TO_WORD -> {
                    runCatching {
                        pdfToWordPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.PROTECT_PDF -> {
                    runCatching {
                        protectPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.SIGN_PDF -> {
                    runCatching {
                        signPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.UNLOCK_PDF -> {
                    runCatching {
                        unlockPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.SPLIT_PDF -> {
                    runCatching {
                        splitPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.REDACT_PDF -> {
                    runCatching {
                        redactPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.SANITIZE_PDF -> {
                    runCatching {
                        sanitizePdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
                HomeFeature.PAGE_NUMBERS_PDF -> {
                    runCatching {
                        pageNumbersPdfPickerLauncher.launch(arrayOf("application/pdf"))
                    }.onFailure { error ->
                        viewModel.onScanError(error.localizedMessage.orEmpty())
                    }
                }
            }
        }
        val handleOpenRecentExport: (RecentExport) -> Unit = { item ->
            val parsedUri = runCatching { Uri.parse(item.uri) }.getOrNull()
            if (parsedUri != null && viewModel.isUriReadable(parsedUri)) {
                if (item.mimeType == MIME_PDF) {
                    previewPdfTitle = item.fileName
                    previewPdfUriString = item.uri
                } else {
                    openDocumentExternally(
                        activity = activity,
                        uri = parsedUri,
                        mimeType = item.mimeType,
                        onError = viewModel::onScanError,
                    )
                }
            } else {
                viewModel.onRecentExportMissing(item.uri)
            }
        }
        val handleShareRecentExport: (RecentExport) -> Unit = { item ->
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
                        currentImageSaveLocation = uiState.imageSaveLocation,
                        onSelectDefaultImageSaveLocation = viewModel::setDefaultImageSaveLocation,
                        onSelectCustomImageSaveLocation = viewModel::setCustomImageSaveLocation,
                        isBusy = isBusy,
                        onComputeCacheSizeBytes = viewModel::computeClearableCacheSizeBytes,
                        onClearCache = viewModel::clearAppCache,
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

                ActiveScreen.SIGN_PDF -> {
                    val signSession = uiState.signPdfSession
                    if (signSession != null) {
                        SignPdfScreen(
                            session = signSession,
                            thumbnailCache = viewModel.thumbnailCache,
                            isBusy = isBusy,
                            onChangePage = viewModel::setSignPdfPage,
                            onUpdatePlacement = viewModel::updateSignaturePlacement,
                            onUpdateWidth = viewModel::updateSignatureWidth,
                            onToggleIncludeSignature = viewModel::toggleSignIncludeSignature,
                            onAddTextStamp = viewModel::addSignTextStamp,
                            onUpdateTextStamp = viewModel::updateSignTextStamp,
                            onMoveTextStamp = viewModel::moveSignTextStamp,
                            onRemoveTextStamp = viewModel::removeSignTextStamp,
                            onRedrawSignature = { showSignaturePadDialog = true },
                            onSavePdf = {
                                signDialogInitialName = viewModel.defaultSignedPdfFileName(
                                    signSession.displayName,
                                )
                                showSignSaveDialog = true
                            },
                            onBack = ::requestLeaveSign,
                            bannerContent = sharedBanners,
                            snackbarHost = sharedSnackbarHost,
                        )
                    }
                }

                ActiveScreen.REDACT_PDF -> {
                    val redactSession = uiState.redactPdfSession
                    if (redactSession != null) {
                        val pageIndicatorPattern = stringResource(R.string.sign_page_indicator)
                        val totalCountPattern = stringResource(R.string.redact_total_count)
                        val pagePreviewPattern = stringResource(R.string.cd_page_preview)
                        PdfRedactScreen(
                            pdfUri = redactSession.sourceUri,
                            displayName = redactSession.displayName,
                            isBusy = isBusy,
                            onSave = { boxes ->
                                pendingRedactions = boxes.map { box ->
                                    PdfRedactionRect(
                                        pageIndex = box.pageIndex,
                                        left = box.left,
                                        top = box.top,
                                        right = box.right,
                                        bottom = box.bottom,
                                    )
                                }
                                redactDialogInitialName = viewModel.defaultRedactedPdfFileName(
                                    redactSession.displayName,
                                )
                                showRedactSaveDialog = true
                            },
                            onBack = ::requestLeaveRedact,
                            bannerContent = sharedBanners,
                            snackbarHost = sharedSnackbarHost,
                            strings = PdfRedactStrings(
                                title = stringResource(R.string.redact_screen_title),
                                back = stringResource(R.string.action_back),
                                privacyBanner = stringResource(R.string.redact_privacy_banner),
                                dragHint = stringResource(R.string.redact_drag_hint),
                                undo = stringResource(R.string.action_undo),
                                clearPage = stringResource(R.string.redact_action_clear_page),
                                removeSelected = stringResource(R.string.redact_action_remove_box),
                                previousPage = stringResource(R.string.sign_prev_page),
                                nextPage = stringResource(R.string.sign_next_page),
                                saveAction = stringResource(R.string.redact_action_save),
                                loadingPage = stringResource(R.string.pdf_preview_loading),
                                passwordProtectedError = stringResource(R.string.redact_error_locked),
                                loadError = stringResource(R.string.pdf_preview_error_corrupt),
                                pageIndicator = { cur, total ->
                                    String.format(pageIndicatorPattern, cur, total)
                                },
                                totalRedactionsLabel = { total, onPage ->
                                    String.format(totalCountPattern, total, onPage)
                                },
                                pagePreviewDescription = { pageNum ->
                                    String.format(pagePreviewPattern, String.format("%02d", pageNum))
                                },
                            ),
                        )
                    }
                }

                ActiveScreen.ALL_FEATURES -> {
                    AllFeaturesScreen(
                        pinnedFeatures = uiState.homeFeatures,
                        availableFeatures = resolveAvailableFeatures(
                            pinned = uiState.homeFeatures,
                            savedOrder = uiState.hiddenFeaturesOrder,
                        ),
                        isBusy = isBusy,
                        onFeatureClick = handleFeatureClick,
                        onUpdateFeatureLayout = viewModel::setFeatureLayout,
                        onResetFeatures = viewModel::resetHomeFeaturesToDefault,
                        onBack = { showAllFeatures = false },
                        bannerContent = sharedBanners,
                        snackbarHost = sharedSnackbarHost,
                    )
                }

                ActiveScreen.RECENTS -> {
                    RecentsHistoryScreen(
                        recentExports = uiState.recentExports,
                        isBusy = isBusy,
                        onOpenRecentExport = handleOpenRecentExport,
                        onShareRecentExport = handleShareRecentExport,
                        onRemoveRecentExport = { item -> viewModel.removeRecentExport(item.uri) },
                        onClearRecentExports = {
                            if (uiState.recentExports.isNotEmpty()) {
                                showClearRecentsConfirm = true
                            }
                        },
                        onBack = { showRecentsHistory = false },
                        bannerContent = sharedBanners,
                        snackbarHost = sharedSnackbarHost,
                    )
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
                                            homeFeatures = uiState.homeFeatures,
                                            recentExports = uiState.recentExports,
                                            isBusy = isBusy,
                                            onFeatureClick = handleFeatureClick,
                                            onOpenAllFeatures = { showAllFeatures = true },
                                            onOpenAllRecents = { showRecentsHistory = true },
                                            onOpenRecentExport = handleOpenRecentExport,
                                            onShareRecentExport = handleShareRecentExport,
                                            onRemoveRecentExport = { item ->
                                                viewModel.removeRecentExport(item.uri)
                                            },
                                            onClearRecentExports = {
                                                if (uiState.recentExports.isNotEmpty()) {
                                                    showClearRecentsConfirm = true
                                                }
                                            },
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
                                            onPreviewSavedPdf = { uri, fileName ->
                                                previewPdfTitle = fileName
                                                previewPdfUriString = uri.toString()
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

            if (showLeaveToolConfirm && (
                    activeScreen == ActiveScreen.MERGE_PDF ||
                        activeScreen == ActiveScreen.REORDER_PDF ||
                        activeScreen == ActiveScreen.SIGN_PDF ||
                        activeScreen == ActiveScreen.REDACT_PDF
                    )
            ) {
                LeaveToolConfirmDialog(
                    onDismiss = { showLeaveToolConfirm = false },
                    onConfirm = {
                        showLeaveToolConfirm = false
                        when (activeScreen) {
                            ActiveScreen.MERGE_PDF -> viewModel.closeMergeSession()
                            ActiveScreen.REORDER_PDF -> viewModel.closeReorderPdfSession()
                            ActiveScreen.SIGN_PDF -> viewModel.closeSignPdfSession()
                            ActiveScreen.REDACT_PDF -> {
                                pendingRedactions = emptyList()
                                viewModel.closeRedactPdfSession()
                            }
                        }
                    },
                )
            }

            if (showClearRecentsConfirm && uiState.recentExports.isNotEmpty()) {
                ClearRecentsConfirmDialog(
                    count = uiState.recentExports.size,
                    onDismiss = { showClearRecentsConfirm = false },
                    onConfirm = {
                        showClearRecentsConfirm = false
                        viewModel.clearRecentExports()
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
                    onConfirm = { fileName, quality, layoutMode, watermarkText, paperSize, searchablePdf, pageNumberOptions ->
                        showSaveDialog = false
                        viewModel.savePdf(
                            rawName = fileName,
                            quality = quality,
                            layoutMode = layoutMode,
                            watermarkText = watermarkText,
                            paperSize = paperSize,
                            searchablePdf = searchablePdf,
                            pageNumberOptions = pageNumberOptions,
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

            if (showSignSaveDialog && uiState.signPdfSession != null) {
                val session = uiState.signPdfSession!!
                val effectiveInitialName = signDialogInitialName.ifBlank {
                    viewModel.defaultSignedPdfFileName(session.displayName)
                        .also { signDialogInitialName = it }
                }
                SimpleSavePdfDialog(
                    title = stringResource(R.string.sign_dialog_title),
                    initialFileName = effectiveInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    confirmLabel = stringResource(R.string.action_save),
                    onDismiss = { showSignSaveDialog = false },
                    onConfirm = { fileName ->
                        showSignSaveDialog = false
                        viewModel.saveSignedPdf(fileName)
                    },
                )
            }

            if (showRedactSaveDialog && uiState.redactPdfSession != null) {
                val session = uiState.redactPdfSession!!
                val effectiveInitialName = redactDialogInitialName.ifBlank {
                    viewModel.defaultRedactedPdfFileName(session.displayName)
                        .also { redactDialogInitialName = it }
                }
                SimpleSavePdfDialog(
                    title = stringResource(R.string.redact_dialog_title),
                    initialFileName = effectiveInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    confirmLabel = stringResource(R.string.action_save),
                    onDismiss = { showRedactSaveDialog = false },
                    onConfirm = { fileName ->
                        showRedactSaveDialog = false
                        val redactionsToApply = pendingRedactions
                        pendingRedactions = emptyList()
                        viewModel.saveRedactedPdf(fileName, redactionsToApply)
                    },
                )
            }

            val sanitizeTarget = uiState.sanitizePdfTarget
            if (sanitizeTarget != null) {
                val initialSanitizedName = remember(sanitizeTarget.sourceUri, sanitizeTarget.displayName) {
                    viewModel.defaultSanitizedPdfFileName(sanitizeTarget.displayName)
                }
                SanitizePdfDialog(
                    target = sanitizeTarget,
                    initialFileName = initialSanitizedName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = viewModel::dismissSanitizePdfDialog,
                    onConfirm = { fileName ->
                        viewModel.sanitizeExistingPdf(
                            target = sanitizeTarget,
                            rawName = fileName,
                        )
                    },
                )
            }

            val pageNumbersTarget = uiState.pageNumbersPdfTarget
            if (pageNumbersTarget != null) {
                val initialNumberedName = remember(pageNumbersTarget.sourceUri, pageNumbersTarget.displayName) {
                    viewModel.defaultNumberedPdfFileName(pageNumbersTarget.displayName)
                }
                PageNumbersPdfDialog(
                    target = pageNumbersTarget,
                    initialFileName = initialNumberedName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = viewModel::dismissPageNumbersPdfDialog,
                    onConfirm = { fileName, position, format ->
                        viewModel.addPageNumbersToExistingPdf(
                            target = pageNumbersTarget,
                            rawName = fileName,
                            position = position,
                            format = format,
                        )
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

            val pendingProtectUri = pendingProtectPdfUriString?.let {
                runCatching { Uri.parse(it) }.getOrNull()
            }
            if (pendingProtectUri != null) {
                ProtectPdfDialog(
                    initialFileName = protectDialogInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = { pendingProtectPdfUriString = null },
                    onConfirm = { fileName, password ->
                        pendingProtectPdfUriString = null
                        viewModel.protectExistingPdf(
                            sourcePdfUri = pendingProtectUri,
                            rawName = fileName,
                            password = password,
                        )
                    },
                )
            }

            val pendingUnlockUri = pendingUnlockPdfUriString?.let {
                runCatching { Uri.parse(it) }.getOrNull()
            }
            if (pendingUnlockUri != null) {
                UnlockPdfDialog(
                    initialFileName = unlockDialogInitialName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = { pendingUnlockPdfUriString = null },
                    onConfirm = { fileName, password ->
                        pendingUnlockPdfUriString = null
                        viewModel.unlockExistingPdf(
                            sourcePdfUri = pendingUnlockUri,
                            rawName = fileName,
                            password = password,
                        )
                    },
                )
            }

            val splitTarget = uiState.splitPdfTarget
            if (splitTarget != null) {
                val initialSplitName = remember(splitTarget.sourceUri, splitTarget.displayName) {
                    viewModel.defaultSplitPdfFileName(splitTarget.displayName)
                }
                SplitPdfDialog(
                    target = splitTarget,
                    initialFileName = initialSplitName,
                    saveLocationLabel = uiState.saveLocation.displayLabel(),
                    onDismiss = viewModel::dismissSplitPdfDialog,
                    onConfirm = { fileName, pageIndices ->
                        viewModel.splitExistingPdf(
                            target = splitTarget,
                            rawName = fileName,
                            pageIndices = pageIndices,
                        )
                    },
                )
            }

            if (showSignaturePadDialog) {
                SignaturePadDialog(
                    onDismiss = {
                        showSignaturePadDialog = false
                        if (uiState.signPdfSession != null && !viewModel.hasSavedSignature()) {
                            viewModel.toggleSignIncludeSignature(false)
                        }
                    },
                    onSaveStrokes = { strokes, inkColor ->
                        if (viewModel.saveDrawnSignature(strokes, inkColor)) {
                            showSignaturePadDialog = false
                        }
                    },
                )
            }

            val incomingPdf = uiState.incomingSharedPdf
            if (incomingPdf != null) {
                IncomingPdfActionsDialog(
                    displayName = incomingPdf.displayName,
                    onSelectFeature = { feature ->
                        viewModel.dismissIncomingSharedPdf()
                        when (feature) {
                            HomeFeature.WATERMARK -> {
                                watermarkDialogInitialName = viewModel.defaultWatermarkedPdfFileName(
                                    sourcePdfUri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                                pendingWatermarkPdfUriString = incomingPdf.uri.toString()
                            }

                            HomeFeature.COMPRESS_PDF -> {
                                viewModel.prepareCompressPdf(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.REORDER_PDF -> {
                                if (uiState.mergePdfItems != null) viewModel.closeMergeSession()
                                if (uiState.signPdfSession != null) viewModel.closeSignPdfSession()
                                viewModel.startReorderPdfSession(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.PROTECT_PDF -> {
                                protectDialogInitialName = viewModel.defaultProtectedPdfFileName(
                                    sourceUri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                                pendingProtectPdfUriString = incomingPdf.uri.toString()
                            }

                            HomeFeature.UNLOCK_PDF -> {
                                unlockDialogInitialName = viewModel.defaultUnlockedPdfFileName(
                                    sourceUri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                                pendingUnlockPdfUriString = incomingPdf.uri.toString()
                            }

                            HomeFeature.SPLIT_PDF -> {
                                viewModel.prepareSplitPdf(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.SIGN_PDF -> {
                                if (uiState.mergePdfItems != null) viewModel.closeMergeSession()
                                if (uiState.reorderPdfSession != null) viewModel.closeReorderPdfSession()
                                if (uiState.redactPdfSession != null) viewModel.closeRedactPdfSession()
                                viewModel.startSignPdfSession(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.REDACT_PDF -> {
                                if (uiState.mergePdfItems != null) viewModel.closeMergeSession()
                                if (uiState.reorderPdfSession != null) viewModel.closeReorderPdfSession()
                                if (uiState.signPdfSession != null) viewModel.closeSignPdfSession()
                                viewModel.startRedactPdfSession(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.SANITIZE_PDF -> {
                                viewModel.prepareSanitizePdf(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.PAGE_NUMBERS_PDF -> {
                                viewModel.preparePageNumbersPdf(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.EXTRACT_TEXT -> {
                                viewModel.runOcrFromDocumentUri(
                                    uri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            HomeFeature.PDF_TO_WORD -> {
                                pdfToWordDialogInitialName = viewModel.defaultDocxFileName(
                                    incomingPdf.displayName,
                                )
                                pendingPdfToWordUriString = incomingPdf.uri.toString()
                            }

                            HomeFeature.PDF_TO_IMAGES -> {
                                viewModel.convertPdfToImages(
                                    sourcePdfUri = incomingPdf.uri,
                                    displayNameOverride = incomingPdf.displayName,
                                )
                            }

                            else -> Unit
                        }
                    },
                    onDismiss = viewModel::dismissIncomingSharedPdf,
                )
            }

            val incomingImages = uiState.incomingSharedImages
            if (incomingImages != null) {
                IncomingImagesActionDialog(
                    imageCount = incomingImages.uris.size,
                    onCreatePdf = {
                        viewModel.importIncomingImagesAsScan(incomingImages.uris)
                    },
                    onExtractText = {
                        viewModel.extractTextFromIncomingImages(incomingImages.uris)
                    },
                    onDismiss = viewModel::dismissIncomingSharedImages,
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
                    adjustments = selectedPage.adjustments,
                    onUpdateAdjustments = { adj -> viewModel.setPageAdjustments(selectedPage.id, adj) },
                    onApplyAdjustmentsToAll = { viewModel.applyToneAdjustmentsToAllPages(selectedPage.id) },
                    labels = PageEditorLabels(
                        tabFilter = stringResource(R.string.editor_filter_section),
                        tabAdjust = stringResource(R.string.editor_tab_adjust),
                        tabCrop = stringResource(R.string.editor_tab_crop),
                        brightnessLabel = stringResource(R.string.editor_brightness_label),
                        contrastLabel = stringResource(R.string.editor_contrast_label),
                        resetAdjustments = stringResource(R.string.action_reset_features),
                        cropHint = stringResource(R.string.editor_crop_hint),
                        resetCrop = stringResource(R.string.editor_reset_crop),
                        applyAdjustmentsToAll = stringResource(R.string.action_apply_filter_all),
                    ),
                )
            }

            val activePreviewUri = previewPdfUriString?.let {
                runCatching { Uri.parse(it) }.getOrNull()
            }
            if (activePreviewUri != null) {
                val pageIndicatorPattern = stringResource(R.string.sign_page_indicator)
                val pagePreviewPattern = stringResource(R.string.cd_page_preview)
                PdfPreviewDialog(
                    pdfUri = activePreviewUri,
                    title = previewPdfTitle,
                    onDismiss = { previewPdfUriString = null },
                    onShare = {
                        sharePdfExternally(
                            activity = activity,
                            uri = activePreviewUri,
                            onError = viewModel::onScanError,
                        )
                    },
                    onOpenExternal = {
                        openPdfExternally(
                            activity = activity,
                            uri = activePreviewUri,
                            onError = viewModel::onScanError,
                        )
                    },
                    strings = PdfPreviewStrings(
                        close = stringResource(R.string.action_close),
                        share = stringResource(R.string.action_share_pdf),
                        openExternal = stringResource(R.string.pdf_preview_open_external),
                        previousPage = stringResource(R.string.sign_prev_page),
                        nextPage = stringResource(R.string.sign_next_page),
                        resetZoom = stringResource(R.string.pdf_preview_reset_zoom),
                        loading = stringResource(R.string.pdf_preview_loading),
                        passwordProtectedError = stringResource(R.string.pdf_preview_error_locked),
                        corruptOrUnreadableError = stringResource(R.string.pdf_preview_error_corrupt),
                        pageIndicator = { cur, total ->
                            String.format(pageIndicatorPattern, cur, total)
                        },
                        pagePreviewDescription = { pageNum ->
                            String.format(pagePreviewPattern, String.format("%02d", pageNum))
                        },
                    ),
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
            BusyTaskKind.PROTECTING_PDF ->
                stringResource(R.string.status_protecting_pdf)
            BusyTaskKind.UNLOCKING_PDF ->
                stringResource(R.string.status_unlocking_pdf)
            BusyTaskKind.SPLITTING_PDF ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_splitting_pdf_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_splitting_pdf)
                }
            BusyTaskKind.SIGNING_PDF ->
                stringResource(R.string.status_signing_pdf)
            BusyTaskKind.REDACTING_PDF ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_redacting_pdf_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_redacting_pdf)
                }
            BusyTaskKind.SANITIZING_PDF ->
                stringResource(R.string.status_sanitizing_pdf)
            BusyTaskKind.NUMBERING_PDF ->
                if (progressCurrent != null && progressTotal != null) {
                    stringResource(R.string.status_numbering_pdf_progress, progressCurrent, progressTotal)
                } else {
                    stringResource(R.string.status_numbering_pdf)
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
