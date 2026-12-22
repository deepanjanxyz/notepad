package com.deepanjanxyz.notepad.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * The audio strip inside a note: elapsed time, a moving waveform, play/pause, and a delete that
 * can be undone for five seconds before the recording is actually dropped.
 */
private const val SLIDE_DIVISOR = 3

@Composable
fun AudioNoteBlock(
    recording: Boolean,
    playing: Boolean,
    seconds: Int,
    onPlayPause: () -> Unit,
    onDeleteConfirmed: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf(false) }

    LaunchedEffect(pendingDelete) {
        if (!pendingDelete) return@LaunchedEffect
        delay(UNDO_WINDOW_MS)
        if (pendingDelete) {
            pendingDelete = false
            onDeleteConfirmed()
        }
    }

    val active = recording || playing
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    if (pendingDelete) {
        UndoBar(
            onUndo = { pendingDelete = false },
            modifier = modifier
        )
        return
    }

    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically { it / SLIDE_DIVISOR },
        exit = fadeOut() + slideOutVertically { it / SLIDE_DIVISOR }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onPlayPause) {
                    Icon(
                        imageVector = if (playing || recording) {
                            Icons.Default.Stop
                        } else {
                            Icons.Default.PlayArrow
                        },
                        contentDescription = if (playing || recording) "Pause" else "Play"
                    )
                }
                Waveform(
                    phase = if (active) phase else 0f,
                    active = active,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = formatSeconds(seconds),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(onClick = { pendingDelete = true }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Delete recording"
                    )
                }
            }
        }
    }
}

@Composable
private fun UndoBar(onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp)
        ) {
            Text(
                text = "Recording deleted",
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onUndo) {
                Text("Undo", color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}

@Composable
private fun Waveform(
    phase: Float,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bars = 28
        val gap = size.width / bars
        val centre = size.height / 2f
        for (index in 0 until bars) {
            val swing = sin(phase + index * 0.55f)
            val scale = if (active) 0.25f + abs(swing) * 0.75f else 0.3f
            val barHeight = size.height * scale
            drawLine(
                color = color.copy(alpha = if (active) 0.9f else 0.45f),
                start = Offset(index * gap + gap / 2f, centre - barHeight / 2f),
                end = Offset(index * gap + gap / 2f, centre + barHeight / 2f),
                strokeWidth = gap * 0.45f
            )
        }
    }
}

private fun formatSeconds(seconds: Int): String {
    val minutes = seconds / 60
    val rest = seconds % 60
    return "%d:%02d".format(minutes, rest)
}

private const val UNDO_WINDOW_MS = 5_000L
