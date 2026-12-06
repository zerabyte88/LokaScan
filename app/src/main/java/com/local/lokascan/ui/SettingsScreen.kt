package com.local.lokascan.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.lokascan.AppLanguage
import com.local.lokascan.AppThemeMode
import com.local.lokascan.ImageSaveLocation
import com.local.lokascan.PdfSaveLocation
import com.local.lokascan.R
import com.local.lokascan.displayLabel
import com.local.lokascan.formatFileSizeBytes
import com.local.lokascan.formatTreeDocumentLabel
import com.local.lokascan.ui.theme.LokaMonoTabularStyle
import com.local.lokascan.ui.theme.LokaScanEasing
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import kotlinx.coroutines.launch

private const val DEVELOPER_GITHUB_URL = "https://github.com/zerabyte88"

private data class AppVersionInfo(
    val versionName: String,
    val versionCode: Long,
)

private sealed interface SettingsRoute {
    data object Root : SettingsRoute
    data object Licenses : SettingsRoute
    data class LicenseDetail(val entry: LicenseEntry) : SettingsRoute
}

private enum class FolderPickerTarget {
    PDF,
    IMAGE,
}

@Composable
fun SettingsScreen(
    activity: Activity,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    currentThemeMode: AppThemeMode,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    currentSaveLocation: PdfSaveLocation,
    onSelectDefaultSaveLocation: () -> Unit,
    onSelectCustomSaveLocation: (Uri, String) -> Unit,
    currentImageSaveLocation: ImageSaveLocation,
    onSelectDefaultImageSaveLocation: () -> Unit,
    onSelectCustomImageSaveLocation: (Uri, String) -> Unit,
    isBusy: Boolean,
    onComputeCacheSizeBytes: suspend () -> Long,
    onClearCache: suspend () -> Long,
    onBack: () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val versionInfo = remember(activity) { resolveAppVersionInfo(activity) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showSaveLocationDialog by rememberSaveable { mutableStateOf(false) }
    var showImageSaveLocationDialog by rememberSaveable { mutableStateOf(false) }
    var showClearCacheDialog by rememberSaveable { mutableStateOf(false) }
    var pendingFolderTargetName by rememberSaveable { mutableStateOf(FolderPickerTarget.PDF.name) }
    var cacheSizeBytes by remember { mutableStateOf<Long?>(null) }
    var isClearingCache by remember { mutableStateOf(false) }
    var routeIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedLicenseIndex by rememberSaveable { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) {
        cacheSizeBytes = onComputeCacheSizeBytes()
    }

    val route: SettingsRoute = when (routeIndex) {
        1 -> SettingsRoute.Licenses
        2 -> APP_LICENSES.getOrNull(selectedLicenseIndex)
            ?.let { SettingsRoute.LicenseDetail(it) }
            ?: SettingsRoute.Licenses
        else -> SettingsRoute.Root
    }

    fun showSettingsSnackbar(message: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            val target = FolderPickerTarget.entries
                .firstOrNull { it.name == pendingFolderTargetName }
                ?: FolderPickerTarget.PDF
            val permissionResult = runCatching {
                activity.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            if (permissionResult.isFailure) {
                showSaveLocationDialog = false
                showImageSaveLocationDialog = false
                showSettingsSnackbar(
                    activity.getString(R.string.error_folder_permission_failed),
                )
                return@rememberLauncherForActivityResult
            }
            val label = formatTreeDocumentLabel(
                runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull(),
                currentLanguage,
            )
            when (target) {
                FolderPickerTarget.PDF -> {
                    onSelectCustomSaveLocation(treeUri, label)
                    showSaveLocationDialog = false
                }
                FolderPickerTarget.IMAGE -> {
                    onSelectCustomImageSaveLocation(treeUri, label)
                    showImageSaveLocationDialog = false
                }
            }
        }
    }

    BackHandler(enabled = route != SettingsRoute.Root) {
        when (route) {
            is SettingsRoute.LicenseDetail -> {
                routeIndex = 1
                selectedLicenseIndex = -1
            }
            SettingsRoute.Licenses -> {
                routeIndex = 0
                selectedLicenseIndex = -1
            }
            SettingsRoute.Root -> Unit
        }
    }

    AnimatedContent(
        targetState = route,
        transitionSpec = {
            fadeIn(tween(200, easing = LokaScanEasing)) togetherWith
                fadeOut(tween(140, easing = LokaScanEasing))
        },
        label = "settings_route_transition",
    ) { activeRoute ->
        when (activeRoute) {
            SettingsRoute.Root -> {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    contentWindowInsets = WindowInsets.systemBars,
                    topBar = {
                        SettingsTopBar(
                            title = stringResource(R.string.settings_title),
                            onBack = onBack,
                        )
                    },
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                shape = MaterialTheme.shapes.medium,
                                containerColor = MaterialTheme.colorScheme.inverseSurface,
                                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            ) {
                                Text(
                                    text = data.visuals.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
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
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_section_general),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = lokaColors.muted,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                LanguageSettingCard(
                                    currentLanguage = currentLanguage,
                                    onClick = { showLanguageDialog = true },
                                )
                                ThemeSettingCard(
                                    currentThemeMode = currentThemeMode,
                                    onClick = { showThemeDialog = true },
                                )
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_section_storage),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = lokaColors.muted,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                SaveLocationSettingCard(
                                    currentSaveLocation = currentSaveLocation,
                                    onClick = { showSaveLocationDialog = true },
                                )
                                ImageSaveLocationSettingCard(
                                    currentImageSaveLocation = currentImageSaveLocation,
                                    onClick = { showImageSaveLocationDialog = true },
                                )
                                val cacheSizeLabel = when {
                                    isClearingCache -> stringResource(R.string.settings_clear_cache_clearing)
                                    cacheSizeBytes == null -> stringResource(R.string.settings_clear_cache_calculating)
                                    else -> formatFileSizeBytes(cacheSizeBytes ?: 0L)
                                }
                                ClearCacheSettingCard(
                                    value = cacheSizeLabel,
                                    onClick = {
                                        if (isClearingCache) return@ClearCacheSettingCard
                                        if (isBusy) {
                                            showSettingsSnackbar(
                                                activity.getString(R.string.settings_clear_cache_busy),
                                            )
                                            return@ClearCacheSettingCard
                                        }
                                        val currentBytes = cacheSizeBytes ?: return@ClearCacheSettingCard
                                        if (currentBytes <= 0L) {
                                            showSettingsSnackbar(
                                                activity.getString(R.string.settings_clear_cache_empty),
                                            )
                                        } else {
                                            showClearCacheDialog = true
                                        }
                                    },
                                )
                            }

                            AboutDeveloperCard(
                                versionInfo = versionInfo,
                                onLicenseClick = {
                                    routeIndex = 1
                                    selectedLicenseIndex = -1
                                },
                                onOpenGitHub = {
                                    val openResult = runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(DEVELOPER_GITHUB_URL))
                                        activity.startActivity(intent)
                                    }
                                    if (openResult.isFailure) {
                                        showSettingsSnackbar(
                                            activity.getString(R.string.error_open_link_unavailable),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            SettingsRoute.Licenses -> {
                LicensesListScreen(
                    versionInfo = versionInfo,
                    onSelectLicense = { index ->
                        selectedLicenseIndex = index
                        routeIndex = 2
                    },
                    onBack = {
                        routeIndex = 0
                        selectedLicenseIndex = -1
                    },
                )
            }

            is SettingsRoute.LicenseDetail -> {
                LicenseDetailScreen(
                    entry = activeRoute.entry,
                    onBack = {
                        routeIndex = 1
                        selectedLicenseIndex = -1
                    },
                )
            }
        }
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentLanguage = currentLanguage,
            onSelect = { selected ->
                showLanguageDialog = false
                onSelectLanguage(selected)
            },
            onDismiss = { showLanguageDialog = false },
        )
    }

    if (showThemeDialog) {
        ThemePickerDialog(
            currentThemeMode = currentThemeMode,
            onSelect = { selected ->
                showThemeDialog = false
                onSelectThemeMode(selected)
            },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showSaveLocationDialog) {
        SaveLocationDialog(
            title = stringResource(R.string.settings_save_location_dialog_title),
            defaultTitle = stringResource(R.string.save_location_default_title),
            defaultDescription = stringResource(R.string.save_location_default_desc),
            isDefaultSelected = currentSaveLocation is PdfSaveLocation.DefaultDocuments,
            customFolderLabel = (currentSaveLocation as? PdfSaveLocation.CustomFolder)?.displayLabel(),
            onSelectDefault = {
                showSaveLocationDialog = false
                onSelectDefaultSaveLocation()
            },
            onPickCustomFolder = {
                pendingFolderTargetName = FolderPickerTarget.PDF.name
                val launchResult = runCatching { folderPickerLauncher.launch(null) }
                if (launchResult.isFailure) {
                    showSaveLocationDialog = false
                    showSettingsSnackbar(
                        activity.getString(R.string.error_folder_permission_failed),
                    )
                }
            },
            onDismiss = { showSaveLocationDialog = false },
        )
    }

    if (showImageSaveLocationDialog) {
        SaveLocationDialog(
            title = stringResource(R.string.settings_image_save_location_dialog_title),
            defaultTitle = stringResource(R.string.image_save_location_default_title),
            defaultDescription = stringResource(R.string.image_save_location_default_desc),
            isDefaultSelected = currentImageSaveLocation is ImageSaveLocation.DefaultPictures,
            customFolderLabel = (currentImageSaveLocation as? ImageSaveLocation.CustomFolder)?.displayLabel(),
            onSelectDefault = {
                showImageSaveLocationDialog = false
                onSelectDefaultImageSaveLocation()
            },
            onPickCustomFolder = {
                pendingFolderTargetName = FolderPickerTarget.IMAGE.name
                val launchResult = runCatching { folderPickerLauncher.launch(null) }
                if (launchResult.isFailure) {
                    showImageSaveLocationDialog = false
                    showSettingsSnackbar(
                        activity.getString(R.string.error_folder_permission_failed),
                    )
                }
            },
            onDismiss = { showImageSaveLocationDialog = false },
        )
    }

    if (showClearCacheDialog) {
        val pendingSizeText = formatFileSizeBytes((cacheSizeBytes ?: 0L).coerceAtLeast(0L))
        ClearCacheConfirmDialog(
            sizeLabel = pendingSizeText,
            onDismiss = { showClearCacheDialog = false },
            onConfirm = {
                showClearCacheDialog = false
                if (isClearingCache) return@ClearCacheConfirmDialog
                isClearingCache = true
                coroutineScope.launch {
                    val freedBytes = runCatching { onClearCache() }.getOrDefault(0L)
                    val remainingBytes = runCatching { onComputeCacheSizeBytes() }.getOrDefault(0L)
                    cacheSizeBytes = remainingBytes
                    isClearingCache = false
                    val message = if (freedBytes > 0L) {
                        activity.getString(
                            R.string.settings_clear_cache_done,
                            formatFileSizeBytes(freedBytes),
                        )
                    } else {
                        activity.getString(R.string.settings_clear_cache_empty)
                    }
                    showSettingsSnackbar(message)
                }
            },
        )
    }
}

@Composable
private fun SettingsTopBar(
    title: String,
    onBack: () -> Unit,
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
                .padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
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
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = lokaColors.hairline,
        )
    }
}

@Composable
private fun LanguageSettingCard(
    currentLanguage: AppLanguage,
    onClick: () -> Unit,
) {
    GeneralSettingCard(
        icon = Icons.Outlined.Translate,
        title = stringResource(R.string.settings_language_title),
        value = currentLanguage.nativeName,
        onClick = onClick,
    )
}

@Composable
private fun ThemeSettingCard(
    currentThemeMode: AppThemeMode,
    onClick: () -> Unit,
) {
    GeneralSettingCard(
        icon = Icons.Outlined.DarkMode,
        title = stringResource(R.string.settings_theme_title),
        value = themeModeLabel(currentThemeMode),
        onClick = onClick,
    )
}

@Composable
private fun SaveLocationSettingCard(
    currentSaveLocation: PdfSaveLocation,
    onClick: () -> Unit,
) {
    GeneralSettingCard(
        icon = Icons.Outlined.Folder,
        title = stringResource(R.string.settings_save_location_title),
        value = currentSaveLocation.displayLabel(),
        onClick = onClick,
    )
}

@Composable
private fun ImageSaveLocationSettingCard(
    currentImageSaveLocation: ImageSaveLocation,
    onClick: () -> Unit,
) {
    GeneralSettingCard(
        icon = Icons.Outlined.PhotoLibrary,
        title = stringResource(R.string.settings_image_save_location_title),
        value = currentImageSaveLocation.displayLabel(),
        onClick = onClick,
    )
}

@Composable
private fun ClearCacheSettingCard(
    value: String,
    onClick: () -> Unit,
) {
    GeneralSettingCard(
        icon = Icons.Outlined.CleaningServices,
        title = stringResource(R.string.settings_clear_cache_title),
        value = value,
        onClick = onClick,
    )
}

@Composable
private fun GeneralSettingCard(
    icon: ImageVector,
    title: String,
    value: String,
    onClick: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(lokaColors.raised)
                    .border(
                        width = 1.dp,
                        color = lokaColors.hairline,
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = lokaColors.muted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun themeModeLabel(themeMode: AppThemeMode): String = when (themeMode) {
    AppThemeMode.AUTO -> stringResource(R.string.theme_auto)
    AppThemeMode.LIGHT -> stringResource(R.string.theme_light)
    AppThemeMode.DARK -> stringResource(R.string.theme_dark)
    AppThemeMode.DEEP_DARK -> stringResource(R.string.theme_deep_dark)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutDeveloperCard(
    versionInfo: AppVersionInfo,
    onLicenseClick: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(R.string.settings_about_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                AboutDetailRow(
                    label = stringResource(R.string.settings_app_version),
                    value = stringResource(R.string.settings_version_format, versionInfo.versionName),
                )
                AboutDetailRow(
                    label = stringResource(R.string.settings_build_number),
                    value = versionInfo.versionCode.toString(),
                )
                AboutDetailRow(
                    label = stringResource(R.string.settings_license_label),
                    value = stringResource(R.string.settings_license_value),
                    onClick = onLicenseClick,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalDivider(
                thickness = 1.dp,
                color = lokaColors.hairline,
            )

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.developer_avatar),
                        contentDescription = stringResource(R.string.cd_developer_avatar),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = 1.dp,
                                color = lokaColors.hairline,
                                shape = RoundedCornerShape(8.dp),
                            ),
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_developer_name),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.settings_developer_handle),
                            style = MaterialTheme.typography.bodySmall,
                            color = lokaColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(lokaColors.raised)
                        .border(
                            width = 1.dp,
                            color = lokaColors.hairline,
                            shape = MaterialTheme.shapes.small,
                        )
                        .clickable(role = Role.Button, onClick = onOpenGitHub)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_github_action),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutDetailRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    val lokaColors = LokaTheme.colors
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 36.dp)
        .then(
            if (onClick != null) {
                Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClick = onClick)
            } else {
                Modifier
            },
        )
        .padding(vertical = 6.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = lokaColors.muted,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.withTabularFigures(),
            color = if (onClick != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun LicensesListScreen(
    versionInfo: AppVersionInfo,
    onSelectLicense: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            SettingsTopBar(
                title = stringResource(R.string.license_dialog_title),
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            ) {
                item(key = "license_app_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_background),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(
                                R.string.license_version_format,
                                versionInfo.versionName,
                                versionInfo.versionCode,
                            ),
                            style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                            color = lokaColors.muted,
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = stringResource(R.string.license_copyright),
                            style = MaterialTheme.typography.bodySmall,
                            color = lokaColors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                item(key = "license_header_divider") {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = lokaColors.hairline,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }

                item(key = "license_list_card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, lokaColors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            APP_LICENSES.forEachIndexed { index, entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(
                                            role = Role.Button,
                                            onClick = { onSelectLicense(index) },
                                        )
                                        .heightIn(min = 56.dp)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = entry.licenseType,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = lokaColors.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.ChevronRight,
                                        contentDescription = null,
                                        tint = lokaColors.muted,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                if (index < APP_LICENSES.lastIndex) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = lokaColors.hairline,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenseDetailScreen(
    entry: LicenseEntry,
    onBack: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.systemBars,
        topBar = {
            SettingsTopBar(
                title = entry.name,
                onBack = onBack,
            )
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
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = entry.licenseType,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = entry.artifacts,
                        style = LokaMonoTabularStyle,
                        color = lokaColors.muted,
                    )
                }

                HorizontalDivider(
                    thickness = 1.dp,
                    color = lokaColors.hairline,
                )

                SelectionContainer {
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    currentLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.settings_language_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppLanguage.entries.forEach { language ->
                    val isSelected = language == currentLanguage
                    Surface(
                        onClick = { onSelect(language) },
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
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = language.nativeName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            SelectionRadioIndicator(isSelected = isSelected)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_close),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun ThemePickerDialog(
    currentThemeMode: AppThemeMode,
    onSelect: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val themeModes = remember {
        listOf(
            AppThemeMode.AUTO,
            AppThemeMode.LIGHT,
            AppThemeMode.DARK,
            AppThemeMode.DEEP_DARK,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.settings_theme_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                themeModes.forEach { mode ->
                    val isSelected = mode == currentThemeMode
                    Surface(
                        onClick = { onSelect(mode) },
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
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = themeModeLabel(mode),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            SelectionRadioIndicator(isSelected = isSelected)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_close),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun SaveLocationDialog(
    title: String,
    defaultTitle: String,
    defaultDescription: String,
    isDefaultSelected: Boolean,
    customFolderLabel: String?,
    onSelectDefault: () -> Unit,
    onPickCustomFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isCustomSelected = !isDefaultSelected
    val customDesc = if (customFolderLabel != null) {
        stringResource(
            R.string.save_location_custom_desc_selected,
            customFolderLabel,
        )
    } else {
        stringResource(R.string.save_location_custom_desc_empty)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SaveLocationOptionCard(
                    title = defaultTitle,
                    description = defaultDescription,
                    isSelected = isDefaultSelected,
                    trailingChevronWhenUnselected = false,
                    onClick = onSelectDefault,
                )
                SaveLocationOptionCard(
                    title = stringResource(R.string.save_location_custom_title),
                    description = customDesc,
                    isSelected = isCustomSelected,
                    trailingChevronWhenUnselected = true,
                    onClick = onPickCustomFolder,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_close),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun ClearCacheConfirmDialog(
    sizeLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.settings_clear_cache_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.settings_clear_cache_dialog_message, sizeLabel),
                style = MaterialTheme.typography.bodyMedium.withTabularFigures(),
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
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_clear_cache_action),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
private fun SaveLocationOptionCard(
    title: String,
    description: String,
    isSelected: Boolean,
    trailingChevronWhenUnselected: Boolean,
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
            .heightIn(min = 56.dp)
            .semantics { selected = isSelected },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        lokaColors.muted
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (!isSelected && trailingChevronWhenUnselected) {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = lokaColors.muted,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                SelectionRadioIndicator(isSelected = isSelected)
            }
        }
    }
}

private fun resolveAppVersionInfo(activity: Activity): AppVersionInfo = runCatching {
    val pm = activity.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(activity.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(activity.packageName, 0)
    }
    AppVersionInfo(
        versionName = info.versionName.orEmpty().ifBlank { "-" },
        versionCode = info.longVersionCode,
    )
}.getOrDefault(
    AppVersionInfo(
        versionName = "-",
        versionCode = 0L,
    ),
)
