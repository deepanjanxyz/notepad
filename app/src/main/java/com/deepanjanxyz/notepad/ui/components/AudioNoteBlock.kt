package com.deepanjanxyz.notepad.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.R
import kotlinx.coroutines.delay

/**
 * Interactive inline voice note block with real audio waveform visualization, touch seeking,
 * play/pause/resume controls, optional long-press drag reordering, and 5-second undo delete.
 */
private const val SLIDE_DIVISOR = 3
private const val DEFAULT_BAR_COUNT = 36
private const val UNDO_WINDOW_MS = 5_000L

@Composable
fun AudioNoteBlock(
    recording: Boolean,
    playing: Boolean,
    seconds: Int,
    onPlayPause: () -> Unit,
    onDeleteConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    waveformSamples: List<Float> = emptyList(),
    playbackProgress: Float = 0f,
    onSeek: ((Float) -> Unit)? = null,
    onLongPressDragStart: (() -> Unit)? = null,
    onLongPressDrag: ((Float) -> Unit)? = null,
    onLongPressDragEnd: (() -> Unit)? = null,
    onTrim: (() -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    var pendingDelete by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    LaunchedEffect(pendingDelete) {
        if (!pendingDelete) return@LaunchedEffect
        delay(UNDO_WINDOW_MS)
        if (pendingDelete) {
            pendingDelete = false
            onDeleteConfirmed()
        }
    }

    if (pendingDelete) {
        UndoBar(
            onUndo = { pendingDelete = false },
            modifier = modifier
        )
        return
    }

    val bars = remember(waveformSamples) {
        when {
            waveformSamples.isEmpty() -> List(DEFAULT_BAR_COUNT) { 0.14f }
            waveformSamples.size == DEFAULT_BAR_COUNT -> waveformSamples.map { it.coerceIn(0.08f, 1f) }
            else -> AudioWaveformExtractor.resample(waveformSamples, DEFAULT_BAR_COUNT)
        }
    }

    val dragModifier = if (onLongPressDrag != null) {
        Modifier.pointerInput(Unit) {
            detectDragGesturesAfterLongPress(
                onDragStart = { onLongPressDragStart?.invoke() },
                onDrag = { change, dragAmount ->
                    change.consume()
                    onLongPressDrag(dragAmount.y)
                },
                onDragEnd = { onLongPressDragEnd?.invoke() },
                onDragCancel = { onLongPressDragEnd?.invoke() }
            )
        }
    } else {
        Modifier
    }

    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically { it / SLIDE_DIVISOR },
        exit = fadeOut() + slideOutVertically { it / SLIDE_DIVISOR }
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .then(
                    if (!recording && (onSave != null || onTrim != null || onMoveUp != null || onMoveDown != null)) {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures(onLongPress = { showMenu = true })
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                if (onLongPressDrag != null) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = stringResource(R.string.audio_reorder_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = dragModifier
                            .size(28.dp)
                            .padding(4.dp)
                    )
                }
                IconButton(onClick = onPlayPause) {
                    Icon(
                        imageVector = when {
                            recording -> Icons.Default.Stop
                            playing -> Icons.Default.Pause
                            else -> Icons.Default.PlayArrow
                        },
                        contentDescription = when {
                            recording -> "Stop recording"
                            playing -> "Pause"
                            else -> "Play"
                        }
                    )
                }
                RealWaveform(
                    bars = bars,
                    progress = if (recording) 1f else playbackProgress.coerceIn(0f, 1f),
                    active = recording || playing,
                    playedColor = MaterialTheme.colorScheme.primary,
                    unplayedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    onSeek = if (!recording) onSeek else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatSeconds(seconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!recording && (onSave != null || onTrim != null || onMoveUp != null || onMoveDown != null)) {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.audio_options)
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            if (onSave != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.audio_save)) },
                                    leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onSave()
                                    }
                                )
                            }
                            if (onTrim != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.audio_trim)) },
                                    leadingIcon = { Icon(Icons.Default.ContentCut, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onTrim()
                                    }
                                )
                            }
                            if (onMoveUp != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.audio_move_up)) },
                                    leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onMoveUp()
                                    }
                                )
                            }
                            if (onMoveDown != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.audio_move_down)) },
                                    leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                                    onClick = {
                                        showMenu = false
                                        onMoveDown()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.editor_delete)) },
                                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    pendingDelete = true
                                }
                            )
                        }
                    }
                } else {
                    IconButton(onClick = { pendingDelete = true }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.audio_delete_recording)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UndoBar(onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.audio_recording_deleted),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onUndo) {
                Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

@Composable
private fun RealWaveform(
    bars: List<Float>,
    progress: Float,
    active: Boolean,
    playedColor: Color,
    unplayedColor: Color,
    onSeek: ((Float) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val seekModifier = if (onSeek != null) {
        modifier
            .pointerInput(onSeek) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
            .pointerInput(onSeek) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val fraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
    } else {
        modifier
    }

    Canvas(modifier = seekModifier) {
        if (bars.isEmpty()) return@Canvas
        val gap = size.width / bars.size
        val centre = size.height / 2f
        val progressX = size.width * progress.coerceIn(0f, 1f)
        val strokeWidth = (gap * 0.48f).coerceAtLeast(2f)

        bars.forEachIndexed { index, amplitude ->
            val x = index * gap + gap / 2f
            val barHeight = (size.height * amplitude.coerceIn(0.08f, 1f)).coerceAtLeast(3f)
            val isPlayed = x <= progressX
            drawLine(
                color = if (isPlayed) {
                    playedColor.copy(alpha = if (active) 1f else 0.85f)
                } else {
                    unplayedColor
                },
                start = Offset(x, centre - barHeight / 2f),
                end = Offset(x, centre + barHeight / 2f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun formatSeconds(seconds: Int): String {
    val minutes = seconds / 60
    val rest = seconds % 60
    return "%d:%02d".format(minutes, rest)
}
