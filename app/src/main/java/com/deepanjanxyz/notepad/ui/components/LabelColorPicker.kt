package com.deepanjanxyz.notepad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.R
import kotlin.math.abs
import kotlin.math.roundToInt

private const val FULL_ALPHA_MASK = 0xFF000000L
private const val RGB_MASK = 0x00FFFFFFL
private const val HEX_LENGTH = 6
private const val HEX_RADIX = 16
private const val HUE_MAX = 360f
private const val HUE_SECTORS = 60f
private const val HUE_RED_YELLOW_BOUNDARY = 60f
private const val HUE_YELLOW_GREEN_BOUNDARY = 120f
private const val HUE_GREEN_CYAN_BOUNDARY = 180f
private const val HUE_CYAN_BLUE_BOUNDARY = 240f
private const val HUE_BLUE_MAGENTA_BOUNDARY = 300f
private const val HUE_SECTOR_MIRROR = 2f
private const val HUE_SECTOR_QUADRANT = 4f
private const val HUE_SECTOR_WRAP = 6f
private const val RED_CHANNEL_SHIFT = 16
private const val GREEN_CHANNEL_SHIFT = 8
private const val COLOR_CHANNEL_MAX = 255
private const val DEFAULT_HUE = 210f
private const val DEFAULT_SATURATION = 0.72f
private const val DEFAULT_VALUE = 0.88f

private val SV_PANEL_HEIGHT = 136.dp
private val HUE_BAR_HEIGHT = 24.dp
private val PRESET_DOT_SIZE = 28.dp
private val THUMB_OUTER_RADIUS = 8.dp
private val THUMB_INNER_RADIUS = 6.dp

/** Curated preset ARGB colours offered alongside the interactive colour picker. */
val LABEL_PRESET_COLORS = listOf(
    0xFFE53935L, // Crimson
    0xFFFB8C00L, // Amber
    0xFFFDD835L, // Gold
    0xFF43A047L, // Emerald
    0xFF00897BL, // Teal
    0xFF1E88E5L, // Cobalt
    0xFF5E35B1L, // Violet
    0xFFD81B60L, // Rose
    0xFF6D4C41L, // Cocoa
    0xFF546E7AL  // Slate
)

private val HUE_SPECTRUM_STOPS = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000)
)

/** Parses a `#RRGGBB` or `RRGGBB` hex string into an opaque ARGB `Long`, or `null` if invalid. */
fun parseLabelHexColor(raw: String): Long? {
    val clean = raw.trim().removePrefix("#")
    return clean.takeIf { it.length == HEX_LENGTH }
        ?.toLongOrNull(HEX_RADIX)
        ?.let { FULL_ALPHA_MASK or (it and RGB_MASK) }
}

/** Formats an ARGB `Long` as an uppercase `#RRGGBB` string. */
fun formatLabelHexColor(argb: Long): String {
    val rgb = (argb and RGB_MASK).toInt()
    return "#%06X".format(rgb)
}

/** Converts HSV (`hue` in 0..360, `sat` and `value` in 0..1) into an opaque ARGB `Long`. */
fun hsvToArgbLong(hue: Float, sat: Float, value: Float): Long {
    val h = ((hue % HUE_MAX) + HUE_MAX) % HUE_MAX
    val s = sat.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / HUE_SECTORS) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < HUE_RED_YELLOW_BOUNDARY -> Triple(c, x, 0f)
        h < HUE_YELLOW_GREEN_BOUNDARY -> Triple(x, c, 0f)
        h < HUE_GREEN_CYAN_BOUNDARY -> Triple(0f, c, x)
        h < HUE_CYAN_BLUE_BOUNDARY -> Triple(0f, x, c)
        h < HUE_BLUE_MAGENTA_BOUNDARY -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val r = ((r1 + m) * COLOR_CHANNEL_MAX).roundToInt().coerceIn(0, COLOR_CHANNEL_MAX)
    val g = ((g1 + m) * COLOR_CHANNEL_MAX).roundToInt().coerceIn(0, COLOR_CHANNEL_MAX)
    val b = ((b1 + m) * COLOR_CHANNEL_MAX).roundToInt().coerceIn(0, COLOR_CHANNEL_MAX)
    return FULL_ALPHA_MASK or
        (r.toLong() shl RED_CHANNEL_SHIFT) or
        (g.toLong() shl GREEN_CHANNEL_SHIFT) or
        b.toLong()
}

/** Extracts `[hue, sat, value]` from an ARGB `Long`. */
fun argbLongToHsv(argb: Long): Triple<Float, Float, Float> {
    val r = ((argb shr 16) and 0xFFL) / COLOR_CHANNEL_MAX.toFloat()
    val g = ((argb shr 8) and 0xFFL) / COLOR_CHANNEL_MAX.toFloat()
    val b = (argb and 0xFFL) / COLOR_CHANNEL_MAX.toFloat()
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == r -> HUE_SECTORS * (((g - b) / delta) % HUE_SECTOR_WRAP)
        max == g -> HUE_SECTORS * (((b - r) / delta) + HUE_SECTOR_MIRROR)
        else -> HUE_SECTORS * (((r - g) / delta) + HUE_SECTOR_QUADRANT)
    }.let { if (it < 0f) it + HUE_MAX else it }
    val sat = if (max == 0f) 0f else delta / max
    return Triple(hue, sat, max)
}

/**
 * Interactive label colour picker with quick presets, a 2D saturation/brightness pad,
 * a smooth hue bar, and a bidirectional `#RRGGBB` hex field.
 */
@Composable
@Suppress("LongMethod") // The picker coordinates a single, tightly coupled color-selection state.
fun LabelColorPicker(
    selectedColor: Long?,
    onColorSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val dismissKeyboard = { focusManager.clearFocus() }
    val initialHsv = remember(selectedColor) {
        selectedColor?.let(::argbLongToHsv)
            ?: Triple(DEFAULT_HUE, DEFAULT_SATURATION, DEFAULT_VALUE)
    }
    var hue by remember { mutableFloatStateOf(initialHsv.first) }
    var sat by remember { mutableFloatStateOf(initialHsv.second) }
    var value by remember { mutableFloatStateOf(initialHsv.third) }
    var hexInput by remember { mutableStateOf(selectedColor?.let(::formatLabelHexColor).orEmpty()) }
    var hexError by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PresetSwatchRow(
            selectedColor = selectedColor,
            onInteractionStart = dismissKeyboard,
            onSelectNone = {
                hexInput = ""
                hexError = false
                onColorSelected(null)
            },
            onSelectPreset = { preset ->
                val (h, s, v) = argbLongToHsv(preset)
                hue = h
                sat = s
                value = v
                hexInput = formatLabelHexColor(preset)
                hexError = false
                onColorSelected(preset)
            }
        )

        SaturationValuePanel(
            hue = hue,
            sat = sat,
            value = value,
            hasSelection = selectedColor != null,
            onInteractionStart = dismissKeyboard,
            onPick = { newSat, newVal ->
                sat = newSat
                value = newVal
                val picked = hsvToArgbLong(hue, newSat, newVal)
                hexInput = formatLabelHexColor(picked)
                hexError = false
                onColorSelected(picked)
            }
        )

        HueSliderBar(
            hue = hue,
            onInteractionStart = dismissKeyboard,
            onHueChange = { newHue ->
                hue = newHue
                val picked = hsvToArgbLong(newHue, sat, value)
                hexInput = formatLabelHexColor(picked)
                hexError = false
                onColorSelected(picked)
            }
        )

        val commitHexInput: () -> Unit = {
            parseLabelHexColor(hexInput)?.let { parsed ->
                val (h, s, v) = argbLongToHsv(parsed)
                hue = h
                sat = s
                value = v
                hexError = false
                onColorSelected(parsed)
            }
        }

        HexColorInputRow(
            selectedColor = selectedColor,
            hexInput = hexInput,
            hexError = hexError,
            onCommit = commitHexInput,
            onHexChange = { raw ->
                val cleaned = raw.uppercase().filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }
                val normalized = if (cleaned.startsWith("#")) {
                    cleaned.take(HEX_LENGTH + 1)
                } else {
                    cleaned.take(HEX_LENGTH)
                }
                hexInput = normalized
                val body = normalized.removePrefix("#")
                when {
                    body.isEmpty() -> {
                        hexError = false
                    }
                    body.length == HEX_LENGTH -> {
                        val parsed = parseLabelHexColor(normalized)
                        if (parsed != null) {
                            hexError = false
                            onColorSelected(parsed)
                        } else {
                            hexError = true
                        }
                    }
                    else -> hexError = false
                }
            }
        )
    }
}

@Composable
@Suppress("LongMethod") // The compact swatch row keeps its selected-state visuals together.
private fun PresetSwatchRow(
    selectedColor: Long?,
    onInteractionStart: () -> Unit,
    onSelectNone: () -> Unit,
    onSelectPreset: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isNone = selectedColor == null
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(PRESET_DOT_SIZE)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    width = if (isNone) 2.dp else 1.dp,
                    color = if (isNone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                )
                .clickable {
                    onInteractionStart()
                    onSelectNone()
                }
                .testTag("label_color_none")
        ) {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = stringResource(R.string.labels_color_none),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }

        val hexCodeLabel = stringResource(R.string.labels_hex_code)
        LABEL_PRESET_COLORS.forEach { preset ->
            val isSelected = selectedColor == preset
            val swatchColor = Color(preset)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(PRESET_DOT_SIZE)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            Color.White.copy(alpha = 0.25f)
                        },
                        shape = CircleShape
                    )
                    .semantics {
                        contentDescription = "$hexCodeLabel ${formatLabelHexColor(preset)}"
                    }
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = {
                            onInteractionStart()
                            onSelectPreset(preset)
                        }
                    )
                    .testTag("label_color_preset_${formatLabelHexColor(preset)}")
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = if (contrastColorFor(swatchColor) == Color.White) Color.White else Color.Black,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
@Suppress("LoopWithTooManyJumpStatements") // Pointer cancellation and release both end this drag gesture.
private fun SaturationValuePanel(
    hue: Float,
    sat: Float,
    value: Float,
    hasSelection: Boolean,
    onInteractionStart: () -> Unit,
    onPick: (Float, Float) -> Unit
) {
    val huePureColor = Color(hsvToArgbLong(hue, 1f, 1f))
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SV_PANEL_HEIGHT)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onInteractionStart()
                    fun report(pos: Offset) {
                        val s = (pos.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val v = (1f - pos.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        onPick(s, v)
                    }
                    down.consume()
                    report(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        report(change.position)
                    }
                }
            }
            .testTag("label_color_sv_panel")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, huePureColor)))
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

            val cx = sat.coerceIn(0f, 1f) * size.width
            val cy = (1f - value.coerceIn(0f, 1f)) * size.height
            val center = Offset(cx, cy)
            drawCircle(
                color = Color.Black.copy(alpha = if (hasSelection) 0.55f else 0.3f),
                radius = THUMB_OUTER_RADIUS.toPx(),
                center = center,
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = THUMB_INNER_RADIUS.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
@Suppress("LoopWithTooManyJumpStatements") // Pointer cancellation and release both end this drag gesture.
private fun HueSliderBar(
    hue: Float,
    onInteractionStart: () -> Unit,
    onHueChange: (Float) -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(HUE_BAR_HEIGHT)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onInteractionStart()
                    fun report(pos: Offset) {
                        val nextHue =
                            ((pos.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)) * HUE_MAX
                        onHueChange(nextHue)
                    }
                    down.consume()
                    report(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        report(change.position)
                    }
                }
            }
            .testTag("label_color_hue_bar")
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRect(brush = Brush.horizontalGradient(HUE_SPECTRUM_STOPS))
            val cx = (hue.coerceIn(0f, HUE_MAX) / HUE_MAX) * size.width
            val cy = size.height / 2f
            val radius = (size.height * 0.42f).coerceAtMost(10.dp.toPx())
            drawCircle(
                color = Color.Black.copy(alpha = 0.5f),
                radius = radius + 1.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
private fun HexColorInputRow(
    selectedColor: Long?,
    hexInput: String,
    hexError: Boolean,
    onCommit: () -> Unit,
    onHexChange: (String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val inputColor = parseLabelHexColor(hexInput) ?: selectedColor
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    inputColor?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                )
        )
        OutlinedTextField(
            value = hexInput,
            onValueChange = onHexChange,
            label = { Text(stringResource(R.string.labels_hex_code)) },
            placeholder = { Text(stringResource(R.string.labels_hex_hint)) },
            isError = hexError,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    onCommit()
                    focusManager.clearFocus()
                }
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { if (!it.isFocused) onCommit() }
                .testTag("label_color_hex_input")
        )
        Spacer(modifier = Modifier.width(2.dp))
    }
}
