package com.local.lokascan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.lokascan.CompressPdfTarget
import com.local.lokascan.PdfCompressionLevel
import com.local.lokascan.PdfLayoutMode
import com.local.lokascan.PdfQuality
import com.local.lokascan.R
import com.local.lokascan.formatFileSizeBytes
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatermarkInputSection(
    watermarkText: String,
    onWatermarkTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    labelText: String = stringResource(R.string.save_dialog_watermark_section),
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
            label = { Text(text = labelText) },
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
                focusedContainerColor = MaterialTheme.colorScheme.background,
                unfocusedContainerColor = MaterialTheme.colorScheme.background,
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

@Composable
fun SavePdfDialog(
    initialFileName: String,
    saveLocationLabel: String,
    pageCount: Int,
    initialLayoutMode: PdfLayoutMode = PdfLayoutMode.STANDARD,
    onDismiss: () -> Unit,
    onConfirm: (String, PdfQuality, PdfLayoutMode, String) -> Unit,
) {
    val lokaColors = LokaTheme.colors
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
    var watermarkInput by rememberSaveable { mutableStateOf("") }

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
                    DialogOptionCard(
                        title = stringResource(R.string.pdf_quality_standard_title),
                        description = stringResource(R.string.pdf_quality_standard_desc),
                        isSelected = selectedQuality == PdfQuality.STANDARD,
                        onClick = { selectedQualityName = PdfQuality.STANDARD.name },
                    )
                    DialogOptionCard(
                        title = stringResource(R.string.pdf_quality_compact_title),
                        description = stringResource(R.string.pdf_quality_compact_desc),
                        isSelected = selectedQuality == PdfQuality.COMPACT,
                        onClick = { selectedQualityName = PdfQuality.COMPACT.name },
                    )
                }

                if (showLayoutSection) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.save_dialog_layout_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = lokaColors.muted,
                        )
                        DialogOptionCard(
                            title = stringResource(R.string.pdf_layout_standard_title),
                            description = stringResource(R.string.pdf_layout_standard_desc),
                            isSelected = selectedLayout == PdfLayoutMode.STANDARD,
                            onClick = { selectedLayoutName = PdfLayoutMode.STANDARD.name },
                        )
                        DialogOptionCard(
                            title = stringResource(R.string.pdf_layout_id_card_title),
                            description = stringResource(R.string.pdf_layout_id_card_desc),
                            isSelected = selectedLayout == PdfLayoutMode.ID_CARD,
                            onClick = { selectedLayoutName = PdfLayoutMode.ID_CARD.name },
                        )
                    }
                }

                WatermarkInputSection(
                    watermarkText = watermarkInput,
                    onWatermarkTextChange = { watermarkInput = it },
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
                    val effectiveLayout = if (showLayoutSection) {
                        selectedLayout
                    } else {
                        PdfLayoutMode.STANDARD
                    }
                    onConfirm(trimmed, selectedQuality, effectiveLayout, watermarkInput.trim())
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
