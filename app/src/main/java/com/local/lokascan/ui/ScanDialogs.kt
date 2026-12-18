package com.local.lokascan.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.local.lokascan.CompressPdfTarget
import com.local.lokascan.HomeFeature
import com.local.lokascan.PageNumbersPdfTarget
import com.local.lokascan.PdfCompressionLevel
import com.local.lokascan.PdfLayoutMode
import com.local.lokascan.PdfPageNumberFormat
import com.local.lokascan.PdfPageNumberPosition
import com.local.lokascan.PdfPaperSize
import com.local.lokascan.PdfQuality
import com.local.lokascan.R
import com.local.lokascan.SanitizePdfTarget
import com.local.lokascan.ScanPageNumberOptions
import com.local.lokascan.SignatureInkColor
import com.local.lokascan.SplitPdfTarget
import com.local.lokascan.formatFileSizeBytes
import com.local.lokascan.parsePageRanges
import com.local.lokascan.ui.theme.LokaScanEasing
import com.local.lokascan.ui.theme.LokaTheme
import com.local.lokascan.ui.theme.withTabularFigures
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MAX_WATERMARK_LENGTH = 80
private val WATERMARK_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US)

enum class WorkspaceConfirmAction {
    RESCAN,
    CLEAR_SESSION,
    LEAVE_TO_HOME,
}

@Composable
fun WorkspaceActionConfirmDialog(
    action: WorkspaceConfirmAction,
    pageCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val titleRes: Int
    val messagePluralsRes: Int
    val confirmLabelRes: Int

    when (action) {
        WorkspaceConfirmAction.RESCAN -> {
            titleRes = R.string.confirm_rescan_title
            messagePluralsRes = R.plurals.confirm_rescan_message_plural
            confirmLabelRes = R.string.confirm_rescan_action
        }
        WorkspaceConfirmAction.CLEAR_SESSION -> {
            titleRes = R.string.confirm_clear_title
            messagePluralsRes = R.plurals.confirm_clear_message_plural
            confirmLabelRes = R.string.confirm_clear_action
        }
        WorkspaceConfirmAction.LEAVE_TO_HOME -> {
            titleRes = R.string.confirm_leave_title
            messagePluralsRes = R.plurals.confirm_leave_message_plural
            confirmLabelRes = R.string.confirm_leave_action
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
                text = pluralStringResource(messagePluralsRes, pageCount, pageCount),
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
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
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
fun ClearRecentsConfirmDialog(
    count: Int,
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
                text = stringResource(R.string.confirm_clear_recents_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = pluralStringResource(
                    R.plurals.confirm_clear_recents_message_plural,
                    count.coerceAtLeast(1),
                    count.coerceAtLeast(1),
                ),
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
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_clear_recent),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatermarkInputSection(
    watermarkText: String,
    onWatermarkTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    labelText: String = stringResource(R.string.save_dialog_watermark_section),
    showFieldLabel: Boolean = true,
    fieldContainerColor: Color = MaterialTheme.colorScheme.background,
) {
    val lokaColors = LokaTheme.colors
    val todayDate = remember { LocalDate.now().format(WATERMARK_DATE_FORMATTER) }
    val presets = listOf(
        stringResource(R.string.watermark_preset_verification_label) to
            stringResource(R.string.watermark_preset_verification_text, todayDate),
        stringResource(R.string.watermark_preset_copy_label) to
            stringResource(R.string.watermark_preset_copy_text, todayDate),
        stringResource(R.string.watermark_preset_confidential_label) to
            stringResource(R.string.watermark_preset_confidential_text),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = watermarkText,
            onValueChange = { next ->
                onWatermarkTextChange(next.replace('\n', ' ').replace('\r', ' ').take(MAX_WATERMARK_LENGTH))
            },
            label = if (showFieldLabel) {
                { Text(text = labelText) }
            } else {
                null
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.save_dialog_watermark_placeholder),
                    color = lokaColors.muted,
                )
            },
            trailingIcon = if (watermarkText.isNotEmpty()) {
                {
                    IconButton(onClick = { onWatermarkTextChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_clear_watermark),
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
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = fieldContainerColor,
                unfocusedContainerColor = fieldContainerColor,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { (chipLabel, presetText) ->
                val isSelected = watermarkText.trim().equals(presetText, ignoreCase = true)
                Surface(
                    onClick = { onWatermarkTextChange(presetText.take(MAX_WATERMARK_LENGTH)) },
                    shape = MaterialTheme.shapes.small,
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
                        .heightIn(min = 36.dp)
                        .semantics { selected = isSelected },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

private data class SaveSegmentedOption<T>(
    val value: T,
    val label: String,
)

@Composable
private fun <T> SaveSettingSegmentedRow(
    label: String,
    options: List<SaveSegmentedOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    trackWidth: Dp = 196.dp,
) {
    val lokaColors = LokaTheme.colors
    val stackVertically = LocalDensity.current.fontScale > 1.25f

    val segmentedTrack: @Composable (Modifier) -> Unit = { trackModifier ->
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = lokaColors.raised,
            border = BorderStroke(1.dp, lokaColors.hairline),
            modifier = trackModifier,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                options.forEach { option ->
                    val isSelected = option.value == selectedValue
                    Surface(
                        onClick = { onSelect(option.value) },
                        shape = MaterialTheme.shapes.small,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        border = if (isSelected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 36.dp)
                            .semantics { selected = isSelected },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (stackVertically) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            segmentedTrack(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            segmentedTrack(Modifier.width(trackWidth))
        }
    }
}

private enum class SavePageNumberOption {
    OFF,
    CENTER,
    RIGHT,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavePdfDialog(
    initialFileName: String,
    saveLocationLabel: String,
    pageCount: Int,
    initialLayoutMode: PdfLayoutMode = PdfLayoutMode.STANDARD,
    onDismiss: () -> Unit,
    onConfirm: (String, PdfQuality, PdfLayoutMode, String, PdfPaperSize, Boolean, ScanPageNumberOptions) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    val showLayoutSection = pageCount >= 2 || initialLayoutMode == PdfLayoutMode.ID_CARD
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var selectedQualityName by rememberSaveable { mutableStateOf(PdfQuality.STANDARD.name) }
    val selectedQuality = remember(selectedQualityName) {
        PdfQuality.entries.firstOrNull { it.name == selectedQualityName } ?: PdfQuality.STANDARD
    }
    var selectedLayoutName by rememberSaveable(initialLayoutMode) { mutableStateOf(initialLayoutMode.name) }
    val selectedLayout = remember(selectedLayoutName) {
        PdfLayoutMode.entries.firstOrNull { it.name == selectedLayoutName } ?: PdfLayoutMode.STANDARD
    }
    var selectedPaperSizeName by rememberSaveable { mutableStateOf(PdfPaperSize.A4.name) }
    val selectedPaperSize = remember(selectedPaperSizeName) {
        PdfPaperSize.entries.firstOrNull { it.name == selectedPaperSizeName } ?: PdfPaperSize.A4
    }
    var searchablePdf by rememberSaveable { mutableStateOf(false) }
    var selectedPageNumberOptionName by rememberSaveable { mutableStateOf(SavePageNumberOption.OFF.name) }
    val selectedPageNumberOption = remember(selectedPageNumberOptionName) {
        SavePageNumberOption.entries.firstOrNull { it.name == selectedPageNumberOptionName }
            ?: SavePageNumberOption.OFF
    }
    var watermarkInput by rememberSaveable { mutableStateOf("") }
    var watermarkExpanded by rememberSaveable { mutableStateOf(false) }

    val pageNumberSegmentedOptions = listOf(
        SaveSegmentedOption(SavePageNumberOption.OFF, stringResource(R.string.page_number_option_off)),
        SaveSegmentedOption(SavePageNumberOption.CENTER, stringResource(R.string.page_number_option_center)),
        SaveSegmentedOption(SavePageNumberOption.RIGHT, stringResource(R.string.page_number_option_right)),
    )

    val qualityOptions = listOf(
        SaveSegmentedOption(PdfQuality.STANDARD, stringResource(R.string.pdf_quality_standard_title)),
        SaveSegmentedOption(PdfQuality.COMPACT, stringResource(R.string.pdf_quality_compact_title)),
    )
    val layoutOptions = listOf(
        SaveSegmentedOption(PdfLayoutMode.STANDARD, stringResource(R.string.pdf_layout_standard_title)),
        SaveSegmentedOption(PdfLayoutMode.ID_CARD, stringResource(R.string.pdf_layout_id_card_short)),
    )
    val paperOptions = if (showLayoutSection && selectedLayout == PdfLayoutMode.ID_CARD) {
        listOf(
            SaveSegmentedOption(PdfPaperSize.A4, stringResource(R.string.paper_size_a4)),
            SaveSegmentedOption(PdfPaperSize.F4, stringResource(R.string.paper_size_f4_short)),
        )
    } else {
        listOf(
            SaveSegmentedOption(PdfPaperSize.A4, stringResource(R.string.paper_size_a4)),
            SaveSegmentedOption(PdfPaperSize.F4, stringResource(R.string.paper_size_f4_short)),
            SaveSegmentedOption(PdfPaperSize.FIT_IMAGE, stringResource(R.string.paper_size_fit_short)),
        )
    }
    val effectivePaperSelection = if (paperOptions.any { it.value == selectedPaperSize }) {
        selectedPaperSize
    } else {
        PdfPaperSize.A4
    }
    val trimmedWatermark = watermarkInput.trim()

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
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.save_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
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
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = lokaColors.muted,
                            modifier = Modifier.size(16.dp),
                        )
                        val metaLabel = if (pageCount > 0) {
                            val pagesText = pluralStringResource(
                                R.plurals.page_count_plural,
                                pageCount,
                                pageCount.toString(),
                            )
                            stringResource(R.string.save_dialog_meta_with_pages, saveLocationLabel, pagesText)
                        } else {
                            saveLocationLabel
                        }
                        Text(
                            text = metaLabel,
                            style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                            color = lokaColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Group 1: Format settings (Quality, Layout, Paper)
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SaveSettingSegmentedRow(
                            label = stringResource(R.string.save_dialog_quality_row_label),
                            options = qualityOptions,
                            selectedValue = selectedQuality,
                            onSelect = { selectedQualityName = it.name },
                            trackWidth = 188.dp,
                        )

                        if (showLayoutSection) {
                            HorizontalDivider(thickness = 1.dp, color = lokaColors.hairline)
                            SaveSettingSegmentedRow(
                                label = stringResource(R.string.save_dialog_layout_row_label),
                                options = layoutOptions,
                                selectedValue = selectedLayout,
                                onSelect = { selectedLayoutName = it.name },
                                trackWidth = 188.dp,
                            )
                        }

                        if (pageCount > 0) {
                            HorizontalDivider(thickness = 1.dp, color = lokaColors.hairline)
                            SaveSettingSegmentedRow(
                                label = stringResource(R.string.save_dialog_paper_row_label),
                                options = paperOptions,
                                selectedValue = effectivePaperSelection,
                                onSelect = { selectedPaperSizeName = it.name },
                                trackWidth = 188.dp,
                            )
                            HorizontalDivider(thickness = 1.dp, color = lokaColors.hairline)
                            SaveSettingSegmentedRow(
                                label = stringResource(R.string.save_dialog_page_numbers_row_label),
                                options = pageNumberSegmentedOptions,
                                selectedValue = selectedPageNumberOption,
                                onSelect = { selectedPageNumberOptionName = it.name },
                                trackWidth = 188.dp,
                            )
                        }
                    }
                }

                // Group 2: Extra features (Text search OCR + Watermark)
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (pageCount > 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Switch) { searchablePdf = !searchablePdf }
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
                                        text = stringResource(R.string.save_dialog_searchable_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.save_dialog_searchable_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = lokaColors.muted,
                                    )
                                }
                                Switch(
                                    checked = searchablePdf,
                                    onCheckedChange = { searchablePdf = it },
                                )
                            }
                            HorizontalDivider(thickness = 1.dp, color = lokaColors.hairline)
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { watermarkExpanded = !watermarkExpanded }
                                    .heightIn(min = 40.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.save_dialog_watermark_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = trimmedWatermark.ifEmpty {
                                            stringResource(R.string.save_dialog_watermark_none)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (trimmedWatermark.isNotEmpty()) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            lokaColors.muted
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                val highlightWatermarkPill = watermarkExpanded || trimmedWatermark.isNotEmpty()
                                val watermarkActionLabel = when {
                                    watermarkExpanded -> stringResource(R.string.action_done)
                                    trimmedWatermark.isNotEmpty() -> stringResource(R.string.save_dialog_watermark_edit)
                                    else -> stringResource(R.string.save_dialog_watermark_add)
                                }
                                Surface(
                                    onClick = { watermarkExpanded = !watermarkExpanded },
                                    shape = MaterialTheme.shapes.small,
                                    color = if (highlightWatermarkPill) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        lokaColors.raised
                                    },
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (highlightWatermarkPill) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        } else {
                                            lokaColors.hairline
                                        },
                                    ),
                                    modifier = Modifier.heightIn(min = 36.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = watermarkActionLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (highlightWatermarkPill) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(
                                visible = watermarkExpanded,
                                enter = expandVertically(
                                    animationSpec = tween(durationMillis = 200, easing = LokaScanEasing),
                                ) + fadeIn(animationSpec = tween(durationMillis = 160)),
                                exit = shrinkVertically(
                                    animationSpec = tween(durationMillis = 180, easing = LokaScanEasing),
                                ) + fadeOut(animationSpec = tween(durationMillis = 140)),
                            ) {
                                WatermarkInputSection(
                                    watermarkText = watermarkInput,
                                    onWatermarkTextChange = { watermarkInput = it },
                                    showFieldLabel = false,
                                    fieldContainerColor = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val trimmed = fileNameInput.trim().ifEmpty { defaultStem }
                    val effectiveLayout = if (showLayoutSection) {
                        selectedLayout
                    } else {
                        PdfLayoutMode.STANDARD
                    }
                    val effectivePaperSize = if (effectiveLayout == PdfLayoutMode.ID_CARD &&
                        selectedPaperSize == PdfPaperSize.FIT_IMAGE
                    ) {
                        PdfPaperSize.A4
                    } else {
                        selectedPaperSize
                    }
                    val effectivePageNumbers = if (pageCount > 0 && selectedPageNumberOption != SavePageNumberOption.OFF) {
                        ScanPageNumberOptions(
                            enabled = true,
                            bottomRight = selectedPageNumberOption == SavePageNumberOption.RIGHT,
                            includeTotal = true,
                        )
                    } else {
                        ScanPageNumberOptions(enabled = false)
                    }
                    onConfirm(
                        trimmed,
                        selectedQuality,
                        effectiveLayout,
                        trimmedWatermark,
                        effectivePaperSize,
                        searchablePdf && pageCount > 0,
                        effectivePageNumbers,
                    )
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_save_pdf),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
fun WatermarkPdfDialog(
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var watermarkInput by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.watermark_dialog_title),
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

                WatermarkInputSection(
                    watermarkText = watermarkInput,
                    onWatermarkTextChange = { watermarkInput = it },
                    labelText = stringResource(R.string.watermark_dialog_label),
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
                    val trimmedName = fileNameInput.trim().ifEmpty { defaultStem }
                    val trimmedWatermark = watermarkInput.trim()
                    if (trimmedWatermark.isNotEmpty()) {
                        onConfirm(trimmedName, trimmedWatermark)
                    }
                },
                enabled = watermarkInput.isNotBlank(),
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
fun ExtractTextSourceDialog(
    onScanClick: () -> Unit,
    onPickFileClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.extract_text_source_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SourceOptionCard(
                    icon = Icons.Outlined.DocumentScanner,
                    title = stringResource(R.string.extract_text_source_scan_title),
                    description = stringResource(R.string.extract_text_source_scan_desc),
                    onClick = onScanClick,
                )
                SourceOptionCard(
                    icon = Icons.Outlined.FolderOpen,
                    title = stringResource(R.string.extract_text_source_file_title),
                    description = stringResource(R.string.extract_text_source_file_desc),
                    onClick = onPickFileClick,
                )
            }
        },
        confirmButton = {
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
    )
}

@Composable
fun SimpleSavePdfDialog(
    title: String,
    initialFileName: String,
    saveLocationLabel: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }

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
                    text = confirmLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun CompressPdfDialog(
    target: CompressPdfTarget,
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, PdfCompressionLevel) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var selectedLevelName by rememberSaveable { mutableStateOf(PdfCompressionLevel.MEDIUM.name) }
    val selectedLevel = remember(selectedLevelName) {
        PdfCompressionLevel.entries.firstOrNull { it.name == selectedLevelName }
            ?: PdfCompressionLevel.MEDIUM
    }
    val safePageCount = target.pageCount.coerceAtLeast(1)
    val pageLabel = pluralStringResource(
        R.plurals.recent_page_count_short_plural,
        safePageCount,
        safePageCount,
    )
    val sizeLabel = remember(target.sizeBytes) {
        formatFileSizeBytes(target.sizeBytes.coerceAtLeast(0L))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.compress_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = lokaColors.raised,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = target.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.compress_original_info,
                                pageLabel,
                                sizeLabel,
                            ),
                            style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                            color = lokaColors.muted,
                        )
                    }
                }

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
                        text = stringResource(R.string.compress_level_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = lokaColors.muted,
                    )
                    DialogOptionCard(
                        title = stringResource(R.string.compress_level_light_title),
                        description = stringResource(R.string.compress_level_light_desc),
                        isSelected = selectedLevel == PdfCompressionLevel.LIGHT,
                        onClick = { selectedLevelName = PdfCompressionLevel.LIGHT.name },
                    )
                    DialogOptionCard(
                        title = stringResource(R.string.compress_level_medium_title),
                        description = stringResource(R.string.compress_level_medium_desc),
                        isSelected = selectedLevel == PdfCompressionLevel.MEDIUM,
                        onClick = { selectedLevelName = PdfCompressionLevel.MEDIUM.name },
                    )
                    DialogOptionCard(
                        title = stringResource(R.string.compress_level_extreme_title),
                        description = stringResource(R.string.compress_level_extreme_desc),
                        isSelected = selectedLevel == PdfCompressionLevel.EXTREME,
                        onClick = { selectedLevelName = PdfCompressionLevel.EXTREME.name },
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
                    onConfirm(trimmed, selectedLevel)
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_compress),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun LeaveToolConfirmDialog(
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
                text = stringResource(R.string.confirm_leave_tool_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.confirm_leave_tool_message),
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
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.confirm_leave_tool_action),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun PdfToWordDialog(
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        when {
            initialFileName.endsWith(".docx", ignoreCase = true) -> initialFileName.dropLast(5)
            initialFileName.endsWith(".pdf", ignoreCase = true) -> initialFileName.dropLast(4)
            else -> initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.pdf_to_word_dialog_title),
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
                                text = stringResource(R.string.pdf_to_word_dialog_suffix),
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
                        text = stringResource(R.string.pdf_to_word_dialog_helper, saveLocationLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = lokaColors.muted,
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = lokaColors.raised,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.pdf_to_word_dialog_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                    text = stringResource(R.string.action_convert),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun ProtectPdfDialog(
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (fileName: String, password: String) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var passwordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var showValidationError by remember { mutableStateOf(false) }

    val isEmptyError = showValidationError && passwordInput.isEmpty()
    val isMismatchError = showValidationError && passwordInput.isNotEmpty() &&
        confirmPasswordInput != passwordInput

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.protect_dialog_title),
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

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { next ->
                        passwordInput = next
                        if (showValidationError) showValidationError = false
                    },
                    label = { Text(text = stringResource(R.string.protect_dialog_password_label)) },
                    singleLine = true,
                    isError = isEmptyError,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(
                                    if (passwordVisible) {
                                        R.string.action_hide_password
                                    } else {
                                        R.string.action_show_password
                                    },
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = confirmPasswordInput,
                    onValueChange = { next ->
                        confirmPasswordInput = next
                        if (showValidationError) showValidationError = false
                    },
                    label = { Text(text = stringResource(R.string.protect_dialog_confirm_password_label)) },
                    singleLine = true,
                    isError = isMismatchError,
                    visualTransformation = if (confirmPasswordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    trailingIcon = {
                        IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                            Icon(
                                imageVector = if (confirmPasswordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(
                                    if (confirmPasswordVisible) {
                                        R.string.action_hide_password
                                    } else {
                                        R.string.action_show_password
                                    },
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                when {
                    isEmptyError -> {
                        Text(
                            text = stringResource(R.string.protect_dialog_password_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    isMismatchError -> {
                        Text(
                            text = stringResource(R.string.protect_dialog_password_mismatch),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    else -> {
                        Text(
                            text = stringResource(R.string.protect_dialog_password_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = lokaColors.muted,
                        )
                    }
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
                    if (passwordInput.isEmpty() || confirmPasswordInput != passwordInput) {
                        showValidationError = true
                    } else {
                        val trimmedName = fileNameInput.trim().ifEmpty { defaultStem }
                        onConfirm(trimmedName, passwordInput)
                    }
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_protect),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun SignaturePadDialog(
    onDismiss: () -> Unit,
    onSaveStrokes: (List<List<Pair<Float, Float>>>, SignatureInkColor) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    var completedStrokes by remember { mutableStateOf<List<List<Pair<Float, Float>>>>(emptyList()) }
    var activeStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var selectedInkKey by rememberSaveable { mutableStateOf(SignatureInkColor.BLACK.key) }
    val selectedInk = remember(selectedInkKey) { SignatureInkColor.fromKey(selectedInkKey) }
    var showEmptyError by remember { mutableStateOf(false) }

    val hasAnyStrokes = completedStrokes.isNotEmpty() || activeStroke.isNotEmpty()
    val inkColor = Color(selectedInk.argb)
    val guideLineColor = Color(0xFFE2E6EE)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.signature_pad_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.signature_pad_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = lokaColors.muted,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.signature_ink_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = lokaColors.muted,
                        modifier = Modifier.weight(1f),
                    )
                    listOf(
                        SignatureInkColor.BLACK to R.string.signature_ink_black,
                        SignatureInkColor.BLUE to R.string.signature_ink_blue,
                    ).forEach { (inkOption, labelRes) ->
                        val isInkSelected = selectedInk == inkOption
                        Surface(
                            onClick = { selectedInkKey = inkOption.key },
                            shape = MaterialTheme.shapes.small,
                            color = if (isInkSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                lokaColors.raised
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isInkSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                } else {
                                    lokaColors.hairline
                                },
                            ),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .semantics { selected = isInkSelected },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(inkOption.argb)),
                                )
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isInkSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (showEmptyError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            lokaColors.hairline
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val startPoint = (down.position.x / w).coerceIn(0f, 1f) to
                                        (down.position.y / h).coerceIn(0f, 1f)
                                    showEmptyError = false
                                    val currentPoints = mutableListOf(startPoint)
                                    activeStroke = currentPoints.toList()

                                    var pointerId = down.id
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                            ?: event.changes.firstOrNull()
                                            ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        pointerId = change.id
                                        change.consume()
                                        val nx = (change.position.x / w).coerceIn(0f, 1f)
                                        val ny = (change.position.y / h).coerceIn(0f, 1f)
                                        val prev = currentPoints.last()
                                        val dx = nx - prev.first
                                        val dy = ny - prev.second
                                        if (dx * dx + dy * dy >= 0.000004f) {
                                            currentPoints.add(nx to ny)
                                            activeStroke = currentPoints.toList()
                                        }
                                    }

                                    if (currentPoints.isNotEmpty()) {
                                        completedStrokes = completedStrokes + listOf(currentPoints.toList())
                                    }
                                    activeStroke = emptyList()
                                }
                            },
                    ) {
                        val guideY = size.height * 0.78f
                        drawLine(
                            color = guideLineColor,
                            start = Offset(16.dp.toPx(), guideY),
                            end = Offset(size.width - 16.dp.toPx(), guideY),
                            strokeWidth = 1.dp.toPx(),
                        )

                        val strokeWidthPx = 3.dp.toPx()
                        val dotRadiusPx = strokeWidthPx * 0.55f
                        val drawStrokePoints: (List<Pair<Float, Float>>) -> Unit = { points ->
                            if (points.size == 1) {
                                val pt = points.first()
                                drawCircle(
                                    color = inkColor,
                                    radius = dotRadiusPx,
                                    center = Offset(pt.first * size.width, pt.second * size.height),
                                )
                            } else if (points.size > 1) {
                                val path = Path().apply {
                                    val first = points.first()
                                    moveTo(first.first * size.width, first.second * size.height)
                                    for (i in 1 until points.size) {
                                        val prev = points[i - 1]
                                        val curr = points[i]
                                        val prevX = prev.first * size.width
                                        val prevY = prev.second * size.height
                                        val currX = curr.first * size.width
                                        val currY = curr.second * size.height
                                        quadraticTo(
                                            prevX,
                                            prevY,
                                            (prevX + currX) / 2f,
                                            (prevY + currY) / 2f,
                                        )
                                    }
                                    val last = points.last()
                                    lineTo(last.first * size.width, last.second * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = inkColor,
                                    style = Stroke(
                                        width = strokeWidthPx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                    ),
                                )
                            }
                        }

                        completedStrokes.forEach(drawStrokePoints)
                        if (activeStroke.isNotEmpty()) {
                            drawStrokePoints(activeStroke)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (showEmptyError) {
                        Text(
                            text = stringResource(R.string.signature_pad_empty_error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Box(modifier = Modifier.weight(1f))
                    }
                    TextButton(
                        onClick = {
                            completedStrokes = emptyList()
                            activeStroke = emptyList()
                            showEmptyError = false
                        },
                        enabled = hasAnyStrokes,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.signature_pad_clear),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (hasAnyStrokes) {
                                MaterialTheme.colorScheme.error
                            } else {
                                lokaColors.muted.copy(alpha = 0.45f)
                            },
                        )
                    }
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
                    val allStrokes = if (activeStroke.isNotEmpty()) {
                        completedStrokes + listOf(activeStroke)
                    } else {
                        completedStrokes
                    }
                    if (allStrokes.isEmpty()) {
                        showEmptyError = true
                    } else {
                        onSaveStrokes(allStrokes, selectedInk)
                    }
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.signature_pad_save),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun UnlockPdfDialog(
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (fileName: String, password: String) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var passwordInput by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var attemptedSubmit by rememberSaveable { mutableStateOf(false) }
    val showEmptyError = attemptedSubmit && passwordInput.isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.unlock_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(text = stringResource(R.string.protect_dialog_password_label)) },
                        singleLine = true,
                        isError = showEmptyError,
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = { showPassword = !showPassword },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (showPassword) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = stringResource(
                                        if (showPassword) {
                                            R.string.action_hide_password
                                        } else {
                                            R.string.action_show_password
                                        },
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        },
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
                        text = stringResource(
                            if (showEmptyError) {
                                R.string.protect_dialog_password_empty
                            } else {
                                R.string.unlock_dialog_hint
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (showEmptyError) MaterialTheme.colorScheme.error else lokaColors.muted,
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
                    attemptedSubmit = true
                    if (passwordInput.isNotEmpty()) {
                        val trimmed = fileNameInput.trim().ifEmpty { defaultStem }
                        onConfirm(trimmed, passwordInput)
                    }
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_unlock),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun SplitPdfDialog(
    target: SplitPdfTarget,
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (fileName: String, pageIndices: List<Int>) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    val defaultRange = remember(target.pageCount) {
        if (target.pageCount <= 1) "1" else "1-${target.pageCount}"
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var rangeInput by rememberSaveable(target.sourceUri.toString()) { mutableStateOf(defaultRange) }
    val parsedIndices = remember(rangeInput, target.pageCount) {
        parsePageRanges(rangeInput, target.pageCount)
    }
    val isRangeInvalid = rangeInput.isNotBlank() && parsedIndices == null

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.split_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = rangeInput,
                        onValueChange = { rangeInput = it },
                        label = { Text(text = stringResource(R.string.split_dialog_range_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.split_dialog_range_placeholder),
                                color = lokaColors.muted,
                            )
                        },
                        isError = isRangeInvalid,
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
                        text = when {
                            isRangeInvalid -> stringResource(
                                R.string.split_dialog_range_invalid,
                                target.pageCount,
                            )
                            parsedIndices != null -> pluralStringResource(
                                R.plurals.split_selected_pages_plural,
                                parsedIndices.size,
                                parsedIndices.size,
                            )
                            else -> stringResource(
                                R.string.split_dialog_range_helper,
                                target.pageCount,
                            )
                        },
                        style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                        color = when {
                            isRangeInvalid -> MaterialTheme.colorScheme.error
                            parsedIndices != null -> MaterialTheme.colorScheme.primary
                            else -> lokaColors.muted
                        },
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
                    val indices = parsedIndices ?: return@Button
                    val trimmed = fileNameInput.trim().ifEmpty { defaultStem }
                    onConfirm(trimmed, indices)
                },
                enabled = parsedIndices != null,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_split),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun IncomingPdfActionsDialog(
    displayName: String,
    onSelectFeature: (HomeFeature) -> Unit,
    onDismiss: () -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val actions = remember {
        listOf(
            HomeFeature.WATERMARK,
            HomeFeature.COMPRESS_PDF,
            HomeFeature.REORDER_PDF,
            HomeFeature.SPLIT_PDF,
            HomeFeature.PROTECT_PDF,
            HomeFeature.UNLOCK_PDF,
            HomeFeature.SIGN_PDF,
            HomeFeature.REDACT_PDF,
            HomeFeature.SANITIZE_PDF,
            HomeFeature.PAGE_NUMBERS_PDF,
            HomeFeature.EXTRACT_TEXT,
            HomeFeature.PDF_TO_WORD,
            HomeFeature.PDF_TO_IMAGES,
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
                text = stringResource(R.string.incoming_pdf_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = lokaColors.raised,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                actions.forEach { feature ->
                    Surface(
                        onClick = { onSelectFeature(feature) },
                        shape = MaterialTheme.shapes.medium,
                        color = lokaColors.raised,
                        border = BorderStroke(1.dp, lokaColors.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(8.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = feature.icon(),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = stringResource(feature.labelRes()),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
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
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
fun IncomingImagesActionDialog(
    imageCount: Int,
    onCreatePdf: () -> Unit,
    onExtractText: () -> Unit,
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
                text = stringResource(R.string.incoming_images_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (imageCount > 0) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.page_count_plural,
                            imageCount,
                            imageCount.toString(),
                        ),
                        style = MaterialTheme.typography.labelMedium.withTabularFigures(),
                        color = lokaColors.muted,
                    )
                }
                SourceOptionCard(
                    icon = Icons.Outlined.PictureAsPdf,
                    title = stringResource(R.string.incoming_action_create_pdf_title),
                    description = stringResource(R.string.incoming_action_create_pdf_desc),
                    onClick = onCreatePdf,
                )
                SourceOptionCard(
                    icon = Icons.AutoMirrored.Outlined.TextSnippet,
                    title = stringResource(R.string.quick_tool_extract_text),
                    description = stringResource(R.string.incoming_action_extract_text_desc),
                    onClick = onExtractText,
                )
            }
        },
        confirmButton = {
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
    )
}

@Composable
private fun SourceOptionCard(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = lokaColors.raised,
        border = BorderStroke(1.dp, lokaColors.hairline),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = lokaColors.muted,
                )
            }
        }
    }
}

@Composable
private fun DialogOptionCard(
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
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
            SelectionRadioIndicator(isSelected = isSelected)
        }
    }
}

@Composable
internal fun SelectionRadioIndicator(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    val ringColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = CircleShape,
            )
            .border(
                width = 1.5.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else ringColor,
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
fun SanitizePdfDialog(
    target: SanitizePdfTarget,
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    val metadataEntries = remember(target.metadata) { target.metadata.entries.toList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.sanitize_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.sanitize_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = lokaColors.muted,
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = lokaColors.raised,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (metadataEntries.isEmpty()) {
                            Text(
                                text = stringResource(R.string.sanitize_no_metadata_detected),
                                style = MaterialTheme.typography.bodySmall,
                                color = lokaColors.muted,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.sanitize_detected_header, metadataEntries.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            metadataEntries.forEach { (key, value) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "$key:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lokaColors.muted,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = lokaColors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = saveLocationLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = lokaColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                    text = stringResource(R.string.sanitize_action_save),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun PageNumbersPdfDialog(
    target: PageNumbersPdfTarget,
    initialFileName: String,
    saveLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, PdfPageNumberPosition, PdfPageNumberFormat) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    val defaultStem = remember(initialFileName) {
        if (initialFileName.endsWith(".pdf", ignoreCase = true)) {
            initialFileName.dropLast(4)
        } else {
            initialFileName
        }
    }
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var selectedPositionName by rememberSaveable {
        mutableStateOf(PdfPageNumberPosition.BOTTOM_CENTER.name)
    }
    val selectedPosition = remember(selectedPositionName) {
        PdfPageNumberPosition.entries.firstOrNull { it.name == selectedPositionName }
            ?: PdfPageNumberPosition.BOTTOM_CENTER
    }
    var selectedFormatName by rememberSaveable {
        mutableStateOf(PdfPageNumberFormat.PAGE_OF_TOTAL.name)
    }
    val selectedFormat = remember(selectedFormatName) {
        PdfPageNumberFormat.entries.firstOrNull { it.name == selectedFormatName }
            ?: PdfPageNumberFormat.PAGE_OF_TOTAL
    }

    val positionOptions = listOf(
        SaveSegmentedOption(PdfPageNumberPosition.BOTTOM_LEFT, stringResource(R.string.page_number_option_left)),
        SaveSegmentedOption(PdfPageNumberPosition.BOTTOM_CENTER, stringResource(R.string.page_number_option_center)),
        SaveSegmentedOption(PdfPageNumberPosition.BOTTOM_RIGHT, stringResource(R.string.page_number_option_right)),
    )
    val formatOptions = listOf(
        SaveSegmentedOption(PdfPageNumberFormat.PAGE_OF_TOTAL, stringResource(R.string.page_numbers_format_of_total)),
        SaveSegmentedOption(PdfPageNumberFormat.NUMBER_ONLY, stringResource(R.string.page_numbers_format_number_only)),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.page_numbers_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val pagesLabel = pluralStringResource(
                    R.plurals.page_count_plural,
                    target.pageCount.coerceAtLeast(1),
                    target.pageCount.coerceAtLeast(1).toString(),
                )
                Text(
                    text = "${target.displayName} • $pagesLabel",
                    style = MaterialTheme.typography.bodySmall.withTabularFigures(),
                    color = lokaColors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, lokaColors.hairline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.page_numbers_position_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = lokaColors.muted,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            positionOptions.forEach { option ->
                                val isSelected = option.value == selectedPosition
                                Surface(
                                    onClick = { selectedPositionName = option.value.name },
                                    shape = MaterialTheme.shapes.small,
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
                                        .weight(1f)
                                        .heightIn(min = 38.dp)
                                        .semantics { selected = isSelected },
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 1.dp, color = lokaColors.hairline)

                        Text(
                            text = stringResource(R.string.page_numbers_format_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = lokaColors.muted,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            formatOptions.forEach { option ->
                                val isSelected = option.value == selectedFormat
                                Surface(
                                    onClick = { selectedFormatName = option.value.name },
                                    shape = MaterialTheme.shapes.small,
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
                                        .weight(1f)
                                        .heightIn(min = 38.dp)
                                        .semantics { selected = isSelected },
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    shape = MaterialTheme.shapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.background,
                        unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = lokaColors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = saveLocationLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = lokaColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                    onConfirm(trimmed, selectedPosition, selectedFormat)
                },
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.page_numbers_action_save),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}
