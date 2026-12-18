package com.local.lokascan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.TextFields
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.lokascan.SignatureInkColor
import com.local.lokascan.ui.theme.LokaTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

private const val A4_STANDARD_WIDTH_PT = 595f

/**
 * Text or symbol stamp placed on a PDF page.
 * [normalizedX] and [normalizedY] represent the top-left anchor in normalized 0f..1f page coordinates
 * (top-left origin).
 */
@Immutable
data class UiTextStamp(
    val id: String,
    val pageIndex: Int,
    val text: String,
    val normalizedX: Float,
    val normalizedY: Float,
    val fontSizeSp: Float = 14f,
    val isBlueInk: Boolean = false,
)

enum class FillSignFontSize(val sizeSp: Float) {
    SMALL(11f),
    MEDIUM(14f),
    LARGE(18f);

    fun next(): FillSignFontSize = when (this) {
        SMALL -> MEDIUM
        MEDIUM -> LARGE
        LARGE -> SMALL
    }

    companion object {
        fun fromSp(sizeSp: Float): FillSignFontSize = when {
            sizeSp <= 12f -> SMALL
            sizeSp >= 16.5f -> LARGE
            else -> MEDIUM
        }
    }
}

@Immutable
data class FillSignStrings(
    val addTextButton: String = "Teks",
    val todayDateChip: String = "Tanggal",
    val checkmarkChip: String = "Centang",
    val dialogTitleAdd: String = "Tambah Teks / Cap",
    val dialogTitleEdit: String = "Edit Teks / Cap",
    val textFieldLabel: String = "Isi teks",
    val textFieldPlaceholder: String = "Contoh: Nama lengkap atau tanggal",
    val quickPresetsLabel: String = "Sisipkan cepat",
    val inkColorLabel: String = "Warna tinta",
    val inkBlack: String = "Hitam",
    val inkBlue: String = "Biru",
    val fontSizeLabel: String = "Ukuran teks",
    val fontSizeSmall: String = "Kecil",
    val fontSizeMedium: String = "Sedang",
    val fontSizeLarge: String = "Besar",
    val confirmAdd: String = "Tambahkan",
    val confirmUpdate: String = "Perbarui",
    val cancel: String = "Batal",
    val removeStamp: String = "Hapus teks",
    val presetStamps: List<String> = listOf("LUNAS", "SALINAN"),
)

fun formatTodayFillSignDate(nowMillis: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(nowMillis))

fun createUiTextStamp(
    pageIndex: Int,
    text: String,
    fontSizeSp: Float = FillSignFontSize.MEDIUM.sizeSp,
    isBlueInk: Boolean = false,
    existingOnPageCount: Int = 0,
): UiTextStamp {
    // Stagger newly added stamps slightly so consecutive additions remain visible and easy to grab
    val step = existingOnPageCount % 6
    val x = (0.18f + step * 0.04f).coerceIn(0.05f, 0.72f)
    val y = (0.28f + step * 0.07f).coerceIn(0.05f, 0.82f)
    return UiTextStamp(
        id = UUID.randomUUID().toString(),
        pageIndex = pageIndex,
        text = text.trim(),
        normalizedX = x,
        normalizedY = y,
        fontSizeSp = fontSizeSp,
        isBlueInk = isBlueInk,
    )
}

/**
 * Compact horizontal quick-insert bar designed to embed inside SignPdfScreen's bottom controls.
 * Lets users add custom text, today's date (dd/MM/yyyy), checkmark, or preset stamps with one tap.
 */
@Composable
fun FillSignQuickInsertBar(
    enabled: Boolean,
    isBlueInk: Boolean,
    fontSize: FillSignFontSize,
    onOpenCustomTextDialog: () -> Unit,
    onQuickInsertText: (String) -> Unit,
    onToggleInkColor: (Boolean) -> Unit,
    onCycleFontSize: () -> Unit,
    modifier: Modifier = Modifier,
    strings: FillSignStrings = FillSignStrings(),
) {
    val lokaColors = LokaTheme.colors
    val todayFormatted = remember { formatTodayFillSignDate() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuickInsertChip(
            label = strings.addTextButton,
            icon = Icons.Outlined.Add,
            highlighted = true,
            enabled = enabled,
            onClick = onOpenCustomTextDialog,
        )

        QuickInsertChip(
            label = todayFormatted,
            icon = Icons.Outlined.Event,
            highlighted = false,
            enabled = enabled,
            onClick = { onQuickInsertText(todayFormatted) },
        )

        QuickInsertChip(
            label = "\u2713",
            icon = null,
            highlighted = false,
            enabled = enabled,
            contentDescriptionOverride = strings.checkmarkChip,
            onClick = { onQuickInsertText("\u2713") },
        )

        strings.presetStamps.forEach { preset ->
            if (preset.isNotBlank()) {
                QuickInsertChip(
                    label = preset,
                    icon = null,
                    highlighted = false,
                    enabled = enabled,
                    onClick = { onQuickInsertText(preset) },
                )
            }
        }

        // Compact ink toggle chip (Black / Blue)
        Surface(
            onClick = { onToggleInkColor(!isBlueInk) },
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            color = lokaColors.raised,
            border = BorderStroke(1.dp, lokaColors.hairline),
            modifier = Modifier.heightIn(min = 38.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(
                            Color(
                                if (isBlueInk) SignatureInkColor.BLUE.argb else SignatureInkColor.BLACK.argb,
                            ),
                        ),
                )
                Text(
                    text = if (isBlueInk) strings.inkBlue else strings.inkBlack,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }

        // Compact font size stepper chip (Small / Medium / Large)
        Surface(
            onClick = onCycleFontSize,
            enabled = enabled,
            shape = RoundedCornerShape(10.dp),
            color = lokaColors.raised,
            border = BorderStroke(1.dp, lokaColors.hairline),
            modifier = Modifier.heightIn(min = 38.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.TextFields,
                    contentDescription = strings.fontSizeLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = when (fontSize) {
                        FillSignFontSize.SMALL -> strings.fontSizeSmall
                        FillSignFontSize.MEDIUM -> strings.fontSizeMedium
                        FillSignFontSize.LARGE -> strings.fontSizeLarge
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Dialog for inserting or editing a text stamp with free text input, quick chips, ink color toggle,
 * and Small/Medium/Large font size selector.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FillSignTextStampDialog(
    initialText: String = "",
    initialIsBlueInk: Boolean = false,
    initialFontSize: FillSignFontSize = FillSignFontSize.MEDIUM,
    isEditing: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (text: String, fontSizeSp: Float, isBlueInk: Boolean) -> Unit,
    strings: FillSignStrings = FillSignStrings(),
) {
    val lokaColors = LokaTheme.colors
    val todayFormatted = remember { formatTodayFillSignDate() }

    var textInput by remember(initialText) { mutableStateOf(initialText) }
    var isBlueInk by remember(initialIsBlueInk) { mutableStateOf(initialIsBlueInk) }
    var selectedSize by remember(initialFontSize) { mutableStateOf(initialFontSize) }

    val inkPreviewColor = Color(
        if (isBlueInk) SignatureInkColor.BLUE.argb else SignatureInkColor.BLACK.argb,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = if (isEditing) strings.dialogTitleEdit else strings.dialogTitleAdd,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text(text = strings.textFieldLabel) },
                    placeholder = {
                        Text(
                            text = strings.textFieldPlaceholder,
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

                // Quick presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.quickPresetsLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = lokaColors.muted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickInsertChip(
                            label = "${strings.todayDateChip} ($todayFormatted)",
                            icon = Icons.Outlined.Event,
                            highlighted = false,
                            enabled = true,
                            onClick = { textInput = todayFormatted },
                        )
                        QuickInsertChip(
                            label = "\u2713 ${strings.checkmarkChip}",
                            icon = null,
                            highlighted = false,
                            enabled = true,
                            onClick = { textInput = "\u2713" },
                        )
                        strings.presetStamps.forEach { preset ->
                            if (preset.isNotBlank()) {
                                QuickInsertChip(
                                    label = preset,
                                    icon = null,
                                    highlighted = false,
                                    enabled = true,
                                    onClick = { textInput = preset },
                                )
                            }
                        }
                    }
                }

                // Ink color toggle
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.inkColorLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = lokaColors.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InkOptionButton(
                            label = strings.inkBlack,
                            dotColor = Color(SignatureInkColor.BLACK.argb),
                            selected = !isBlueInk,
                            onClick = { isBlueInk = false },
                            modifier = Modifier.weight(1f),
                        )
                        InkOptionButton(
                            label = strings.inkBlue,
                            dotColor = Color(SignatureInkColor.BLUE.argb),
                            selected = isBlueInk,
                            onClick = { isBlueInk = true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Font size stepper (Small / Medium / Large)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.fontSizeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = lokaColors.muted,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val sizeOptions = listOf(
                            FillSignFontSize.SMALL to strings.fontSizeSmall,
                            FillSignFontSize.MEDIUM to strings.fontSizeMedium,
                            FillSignFontSize.LARGE to strings.fontSizeLarge,
                        )
                        sizeOptions.forEach { (option, label) ->
                            val isSelected = selectedSize == option
                            Surface(
                                onClick = { selectedSize = option },
                                shape = MaterialTheme.shapes.medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    lokaColors.raised
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        lokaColors.hairline
                                    },
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .semantics { selected = isSelected },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Live paper preview strip
                if (textInput.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = Color.White,
                        border = BorderStroke(1.dp, lokaColors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = textInput.trim(),
                                color = inkPreviewColor,
                                fontSize = selectedSize.sizeSp.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                    text = strings.cancel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = textInput.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed, selectedSize.sizeSp, isBlueInk)
                    }
                },
                enabled = textInput.isNotBlank(),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (isEditing) strings.confirmUpdate else strings.confirmAdd,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

/**
 * Draggable overlay composable for rendering, repositioning, selecting, and removing [UiTextStamp]
 * items on top of a PDF page preview box.
 *
 * Only individual stamp boxes consume pointer gestures, so underlying page gestures (such as
 * dragging a handwritten signature in SignPdfScreen) remain unobstructed outside stamp bounds.
 */
@Composable
fun FillSignTextOverlay(
    stamps: List<UiTextStamp>,
    currentPageIndex: Int,
    pageWidthPx: Float,
    pageHeightPx: Float,
    isBusy: Boolean,
    selectedStampId: String?,
    onSelectStamp: (String?) -> Unit,
    onMoveStamp: (stampId: String, normalizedX: Float, normalizedY: Float) -> Unit,
    onRemoveStamp: (stampId: String) -> Unit,
    onEditStamp: ((UiTextStamp) -> Unit)? = null,
    modifier: Modifier = Modifier,
    strings: FillSignStrings = FillSignStrings(),
) {
    val density = LocalDensity.current
    val safePageW = pageWidthPx.coerceAtLeast(1f)
    val safePageH = pageHeightPx.coerceAtLeast(1f)

    // Scale font size proportionally to preview width (assuming standard A4 595pt width)
    val pageWidthDp = with(density) { safePageW.toDp().value }
    val ptToDpScale = (pageWidthDp / A4_STANDARD_WIDTH_PT).coerceIn(0.45f, 1.5f)

    val pageStamps = remember(stamps, currentPageIndex) {
        stamps.filter { it.pageIndex == currentPageIndex }
    }

    Box(modifier = modifier.fillMaxSize()) {
        pageStamps.forEach { stamp ->
            DraggableTextStampItem(
                stamp = stamp,
                pageWidthPx = safePageW,
                pageHeightPx = safePageH,
                ptToDpScale = ptToDpScale,
                isBusy = isBusy,
                isSelected = stamp.id == selectedStampId,
                onSelect = { onSelectStamp(stamp.id) },
                onMove = { nx, ny -> onMoveStamp(stamp.id, nx, ny) },
                onRemove = { onRemoveStamp(stamp.id) },
                onEdit = onEditStamp?.let { edit -> { edit(stamp) } },
                removeContentDescription = strings.removeStamp,
            )
        }
    }
}

@Composable
private fun DraggableTextStampItem(
    stamp: UiTextStamp,
    pageWidthPx: Float,
    pageHeightPx: Float,
    ptToDpScale: Float,
    isBusy: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onRemove: () -> Unit,
    onEdit: (() -> Unit)?,
    removeContentDescription: String,
) {
    val latestIsBusy by rememberUpdatedState(isBusy)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnMove by rememberUpdatedState(onMove)

    var itemSizePx by remember(stamp.id) { mutableStateOf(IntSize.Zero) }
    val widthFrac = (itemSizePx.width / pageWidthPx).coerceIn(0f, 0.95f)
    val heightFrac = (itemSizePx.height / pageHeightPx).coerceIn(0f, 0.95f)
    val maxX = (1f - widthFrac).coerceAtLeast(0f)
    val maxY = (1f - heightFrac).coerceAtLeast(0f)

    val clampedX = stamp.normalizedX.coerceIn(0f, maxX)
    val clampedY = stamp.normalizedY.coerceIn(0f, maxY)

    val latestX by rememberUpdatedState(clampedX)
    val latestY by rememberUpdatedState(clampedY)
    val latestMaxX by rememberUpdatedState(maxX)
    val latestMaxY by rememberUpdatedState(maxY)

    val offsetXPx = (clampedX * pageWidthPx).roundToInt()
    val offsetYPx = (clampedY * pageHeightPx).roundToInt()

    val inkColor = Color(
        if (stamp.isBlueInk) SignatureInkColor.BLUE.argb else SignatureInkColor.BLACK.argb,
    )
    val renderedFontSizeSp = (stamp.fontSizeSp * ptToDpScale).coerceIn(9f, 28f).sp
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .offset { IntOffset(offsetXPx, offsetYPx) }
            .onSizeChanged { itemSizePx = it }
            .pointerInput(stamp.id, pageWidthPx, pageHeightPx) {
                var dragX = 0f
                var dragY = 0f
                detectDragGestures(
                    onDragStart = {
                        if (latestIsBusy) return@detectDragGestures
                        latestOnSelect()
                        dragX = latestX
                        dragY = latestY
                    },
                    onDrag = { change, dragAmount ->
                        if (latestIsBusy) return@detectDragGestures
                        change.consume()
                        dragX = (dragX + dragAmount.x / pageWidthPx).coerceIn(0f, latestMaxX)
                        dragY = (dragY + dragAmount.y / pageHeightPx).coerceIn(0f, latestMaxY)
                        latestOnMove(dragX, dragY)
                    },
                )
            }
            .clickable(enabled = !isBusy) {
                if (isSelected && onEdit != null) {
                    onEdit()
                } else {
                    onSelect()
                }
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(
                    if (isSelected) primaryColor.copy(alpha = 0.12f) else primaryColor.copy(alpha = 0.05f),
                )
                .border(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) primaryColor else primaryColor.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(4.dp),
                )
                .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Text(
                text = stamp.text,
                color = inkColor,
                fontSize = renderedFontSizeSp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )

            if (isSelected) {
                Surface(
                    onClick = onRemove,
                    enabled = !isBusy,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.size(24.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = removeContentDescription,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickInsertChip(
    label: String,
    icon: ImageVector?,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    contentDescriptionOverride: String? = null,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else lokaColors.raised,
        contentColor = if (highlighted) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                lokaColors.hairline
            },
        ),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .then(
                if (contentDescriptionOverride != null) {
                    Modifier.semantics { contentDescription = contentDescriptionOverride }
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun InkOptionButton(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lokaColors = LokaTheme.colors

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else lokaColors.raised,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else lokaColors.hairline,
        ),
        modifier = modifier
            .heightIn(min = 44.dp)
            .semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
            )
            if (selected) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
