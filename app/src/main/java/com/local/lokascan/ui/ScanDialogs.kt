package com.local.lokascan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.local.lokascan.CompressPdfTarget
import com.local.lokascan.HomeFeature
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
    onSaveStrokes: (List<List<Pair<Float, Float>>>) -> Unit,
) {
    val lokaColors = LokaTheme.colors
    var completedStrokes by remember { mutableStateOf<List<List<Pair<Float, Float>>>>(emptyList()) }
    var activeStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var showEmptyError by remember { mutableStateOf(false) }

    val hasAnyStrokes = completedStrokes.isNotEmpty() || activeStroke.isNotEmpty()
    val inkColor = Color(0xFF121826)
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
                        onSaveStrokes(allStrokes)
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
            HomeFeature.PROTECT_PDF,
            HomeFeature.SIGN_PDF,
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
                    icon = Icons.Outlined.TextSnippet,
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
