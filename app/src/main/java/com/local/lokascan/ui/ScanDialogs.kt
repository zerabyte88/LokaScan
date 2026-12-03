package com.local.lokascan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.local.lokascan.PdfQuality
import com.local.lokascan.R
import com.local.lokascan.ui.theme.LokaTheme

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
fun SavePdfDialog(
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
    var fileNameInput by rememberSaveable(defaultStem) { mutableStateOf(defaultStem) }
    var selectedQualityName by rememberSaveable { mutableStateOf(PdfQuality.STANDARD.name) }
    val selectedQuality = remember(selectedQualityName) {
        PdfQuality.entries.firstOrNull { it.name == selectedQualityName } ?: PdfQuality.STANDARD
    }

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
                        onClick = { selectedQualityName = PdfQuality.STANDARD.name },
                    )
                    PdfQualityOptionCard(
                        title = stringResource(R.string.pdf_quality_compact_title),
                        description = stringResource(R.string.pdf_quality_compact_desc),
                        isSelected = selectedQuality == PdfQuality.COMPACT,
                        onClick = { selectedQualityName = PdfQuality.COMPACT.name },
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
