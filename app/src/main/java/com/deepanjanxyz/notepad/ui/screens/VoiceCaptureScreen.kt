package com.deepanjanxyz.notepad.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.elitememoapi.EliteMemoApiViewModel
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The recording screen: it shows that the microphone is live, lets the recording be paused and
 * stopped, and saves the result into a note together with its title and text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCaptureScreen(
    onClose: () -> Unit,
    viewModel: EliteMemoApiViewModel
) {
    var title by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var seconds by remember { mutableStateOf(0) }
    var level by remember { mutableStateOf(0f) }
    var audioRef by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // The companion owns the microphone, so its runtime permission can only be shown from one of
    // its own visible activities. When it reports the missing permission we open that screen and
    // start recording again once the grant comes back.
    fun beginRecording(onPermissionNeeded: () -> Unit) {
        scope.launch {
            val problem = viewModel.startAudio()
            if (problem == null) {
                seconds = 0
                paused = false
                recording = true
                message = null
            } else if (problem == "permission") {
                onPermissionNeeded()
            } else {
                message = problem
            }
        }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val payload = result.data?.getStringExtra("payload")
        if (result.resultCode == Activity.RESULT_OK && viewModel.permissionGranted(payload)) {
            beginRecording { }
        } else {
            message = "The microphone permission is needed to record."
        }
    }

    LaunchedEffect(recording, paused) {
        while (recording && !paused) {
            delay(1_000)
            seconds += 1
        }
    }

    LaunchedEffect(recording, paused) {
        while (recording && !paused) {
            val peak = viewModel.audioLevel()
            level = (peak / 32_000f).coerceIn(0f, 1f)
            delay(120)
        }
        if (!recording) level = 0f
    }

    val pulse = rememberInfiniteTransition(label = "pulse")
    val ring by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (recording) "Recording" else "Voice note") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (recording) {
                LiveWave(level = level, paused = paused, modifier = Modifier.fillMaxWidth().height(96.dp))
                Text(
                    text = "%d:%02d".format(seconds / 60, seconds % 60),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Text(
                    text = if (paused) "Paused" else "Recording through Elite Memo Pro API",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .height(72.dp)
                )
                Text(
                    text = "Tap record, then allow the microphone when Elite Memo Pro API asks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!recording) {
                    Button(
                        onClick = {
                            beginRecording {
                                message = "Waiting for the microphone permission…"
                                microphonePermission.launch(
                                    viewModel.microphonePermissionIntent()
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Record")
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val ok = if (paused) viewModel.resumeAudio() else viewModel.pauseAudio()
                                if (ok) paused = !paused
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = null
                        )
                        Text(if (paused) "  Resume" else "  Pause")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                recording = false
                                val stored = viewModel.stopAudio()
                                if (stored == null) {
                                    message = "The recording could not be saved."
                                } else {
                                    audioRef = stored
                                    message = "Saved ${seconds}s of audio."
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Text("  Stop")
                    }
                }
            }

            Button(
                onClick = {
                    val stored = audioRef ?: return@Button
                    viewModel.saveVoiceNote(title, notes, stored)
                    onClose()
                },
                enabled = audioRef != null && !recording,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save note")
            }

            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Bars driven by the real peak amplitude coming back from the companion. */
@Composable
private fun LiveWave(level: Float, paused: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val bars = 32
        val gap = size.width / bars
        val centre = size.height / 2f
        val colour = if (paused) Color.Gray else Color(0xFF8C4A2F)
        for (index in 0 until bars) {
            val wobble = 0.35f + 0.65f * abs(sin(index * 0.7f))
            val height = size.height * (0.08f + level * wobble)
            drawLine(
                color = colour,
                start = Offset(index * gap + gap / 2f, centre - height / 2f),
                end = Offset(index * gap + gap / 2f, centre + height / 2f),
                strokeWidth = gap * 0.5f
            )
        }
    }
}
