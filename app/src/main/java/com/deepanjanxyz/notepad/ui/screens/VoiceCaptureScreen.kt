package com.deepanjanxyz.notepad.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.elitememoapi.EliteMemoApiViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Recording happens on this screen: the companion only holds the microphone and the recorder,
 * so nothing invisible ever covers the app while a note is being made.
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
    var seconds by remember { mutableStateOf(0) }
    var audioRef by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(recording) {
        while (recording) {
            delay(1_000)
            seconds += 1
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Voice note") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                minLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    scope.launch {
                        if (!recording) {
                            message = null
                            val problem = viewModel.startAudio()
                            if (problem == null) {
                                seconds = 0
                                recording = true
                            } else {
                                message = if (problem == "permission") {
                                    "Elite Memo Pro API needs the microphone permission."
                                } else {
                                    problem
                                }
                            }
                        } else {
                            recording = false
                            val stored = viewModel.stopAudio()
                            if (stored == null) {
                                message = "The recording could not be saved."
                            } else {
                                audioRef = stored
                                message = "Recorded ${seconds}s."
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null)
                Spacer(modifier = Modifier.height(0.dp))
                Text(if (recording) "  Stop (${seconds}s)" else "  Start recording")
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
