package com.deepanjanxyz.notepad.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

private const val LUMINANCE_THRESHOLD = 0.42f
private const val TINTED_BORDER_ALPHA = 0.55f
private const val COLORED_NOTE_CHIP_BG_ALPHA = 0.88f

private val POPUP_MAX_WIDTH = 260.dp

/** Contrast-safe foreground colour (white or dark ink) for a given solid [background]. */
fun contrastColorFor(background: Color): Color =
    if (background.luminance() > LUMINANCE_THRESHOLD) {
        Color(0xFF14161A)
    } else {
        Color.White
    }

/** Resolved container, border, and content colours for a label chip. */
data class LabelChipColors(
    val container: Color,
    val border: Color,
    val content: Color,
    val dot: Color?
)

/** Computes chip colours from an optional [labelColor], falling back to defaults when unset. */
fun resolveLabelChipColors(
    labelColor: Long?,
    onColoredNote: Boolean,
    defaultContainer: Color,
    defaultBorder: Color,
    defaultContent: Color
): LabelChipColors {
    if (labelColor == null) {
        return LabelChipColors(
            container = defaultContainer,
            border = defaultBorder,
            content = defaultContent,
            dot = null
        )
    }
    val base = Color(labelColor.toInt())
    val container = if (onColoredNote) base.copy(alpha = COLORED_NOTE_CHIP_BG_ALPHA) else base
    val content = contrastColorFor(base)
    val border = if (onColoredNote) {
        Color.White.copy(alpha = TINTED_BORDER_ALPHA)
    } else {
        content.copy(alpha = 0.22f)
    }
    return LabelChipColors(
        container = container,
        border = border,
        content = content,
        dot = base
    )
}

/**
 * Reusable label chip that applies an optional colour tint and displays the label's
 * optional description in a clean popup when long-pressed (nothing extra pops up
 * when [description] is null or blank).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LabelChip(
    name: String,
    color: Long?,
    description: String?,
    defaultContainer: Color,
    defaultBorder: Color,
    defaultContent: Color,
    onColoredNote: Boolean = false,
    cornerRadius: Dp = 10.dp,
    horizontalPadding: Dp = 10.dp,
    verticalPadding: Dp = 4.dp,
    fontSize: TextUnit = 12.sp,
    chipHeight: Dp? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cleanDesc = remember(description) { description?.trim()?.takeIf { it.isNotEmpty() } }
    var showDescription by remember(name, cleanDesc) { mutableStateOf(false) }
    val view = LocalView.current
    val chipColors = resolveLabelChipColors(
        labelColor = color,
        onColoredNote = onColoredNote,
        defaultContainer = defaultContainer,
        defaultBorder = defaultBorder,
        defaultContent = defaultContent
    )

    val shape = RoundedCornerShape(cornerRadius)
    val interactiveModifier = when {
        cleanDesc != null && onClick != null -> Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showDescription = true
            }
        )
        cleanDesc != null -> Modifier.combinedClickable(
            onClick = {},
            onLongClick = {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showDescription = true
            }
        )
        onClick != null -> Modifier.combinedClickable(onClick = onClick)
        else -> Modifier
    }

    Box(modifier = modifier) {
        Surface(
            shape = shape,
            color = chipColors.container,
            border = BorderStroke(1.dp, chipColors.border),
            modifier = (if (chipHeight != null) Modifier.height(chipHeight) else Modifier)
                .clip(shape)
                .then(interactiveModifier)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding)
            ) {
                if (chipColors.dot != null) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(chipColors.content.copy(alpha = 0.85f))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = name,
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = chipColors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showDescription && cleanDesc != null) {
            LabelDescriptionPopup(
                name = name,
                color = color,
                description = cleanDesc,
                onDismiss = { showDescription = false }
            )
        }
    }
}

@Composable
private fun LabelDescriptionPopup(
    name: String,
    color: Long?,
    description: String,
    onDismiss: () -> Unit
) {
    Popup(
        alignment = Alignment.TopStart,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .padding(top = 4.dp)
                .widthIn(min = 140.dp, max = POPUP_MAX_WIDTH)
                .testTag("label_description_popup_$name")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (color != null) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(color.toInt()))
                        )
                    }
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
