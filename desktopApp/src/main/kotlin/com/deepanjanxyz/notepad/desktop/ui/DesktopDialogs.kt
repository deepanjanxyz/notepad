package com.deepanjanxyz.notepad.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.desktop.sync.DiscoveredPeer
import com.deepanjanxyz.notepad.desktop.sync.NoteSyncConflict
import com.deepanjanxyz.notepad.desktop.theme.NoteColorNames
import com.deepanjanxyz.notepad.desktop.theme.NoteColorOptions
import com.deepanjanxyz.notepad.domain.security.CompanionConnectionMode
import com.deepanjanxyz.notepad.domain.security.CompanionSyncConfig
import com.deepanjanxyz.notepad.domain.security.SharedEncryptedBackup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NoteColorPickerDialog(
    selectedColorIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Note color", style = MaterialTheme.typography.titleLarge) },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().height(190.dp)
            ) {
                itemsIndexed(NoteColorOptions) { index, color ->
                    val isSelected = index == selectedColorIndex
                    val displayColor = if (index == 0) MaterialTheme.colorScheme.surfaceVariant else color
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { onSelect(index) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(displayColor)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = if (index == 0) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = NoteColorNames.getOrElse(index) { "" },
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun CompanionSyncDialog(
    config: CompanionSyncConfig,
    passwordInput: String,
    token: String,
    isSyncing: Boolean,
    discoveredPeers: List<DiscoveredPeer>,
    isDiscovering: Boolean,
    statusMessage: String,
    onConfigChange: (CompanionSyncConfig) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onDiscoverPeers: () -> Unit,
    onConnectDiscoveredPeer: (DiscoveredPeer) -> Unit,
    onRemoveSavedPeer: (String) -> Unit,
    onSaveSettings: () -> Unit,
    onSkipPassword: () -> Unit,
    onStartSync: () -> Unit,
    onDismiss: () -> Unit
) {
    val canSave = config.canSave(passwordInput)
    val needsPasswordWarning = config.connectionMode == CompanionConnectionMode.SAVED && !canSave

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Sync,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Companion Sync & Lock", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Synced data stays encrypted (EMPENC01 AES-256-GCM) so other devices on the network cannot read your notes without your pairing password.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable companion sync", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = { onConfigChange(config.copy(enabled = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-sync when password matches", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (config.autoSync) "Automatic" else "Manual (Sync Now button)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.autoSync,
                        onCheckedChange = { onConfigChange(config.copy(autoSync = it)) }
                    )
                }

                Text("Connection mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = config.connectionMode == CompanionConnectionMode.SAVED,
                        onClick = { onConfigChange(config.copy(connectionMode = CompanionConnectionMode.SAVED)) },
                        label = { Text("Saved (Password required)") }
                    )
                    FilterChip(
                        selected = config.connectionMode == CompanionConnectionMode.UNSAVED,
                        onClick = { onConfigChange(config.copy(connectionMode = CompanionConnectionMode.UNSAVED)) },
                        label = { Text("Unsaved (Ask before overwrite)") }
                    )
                }

                OutlinedTextField(
                    value = config.endpoint,
                    onValueChange = { onConfigChange(config.copy(endpoint = it)) },
                    label = { Text("Companion LAN URL") },
                    placeholder = { Text("https://192.168.1.25:8443") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = onPasswordChange,
                    label = {
                        Text(
                            if (config.hasSavedPassword) "Sync password (saved — enter to unlock/change)"
                            else if (config.connectionMode == CompanionConnectionMode.SAVED) "Sync password (required)"
                            else "Sync password (optional / skippable)"
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = needsPasswordWarning,
                    supportingText = if (needsPasswordWarning) {
                        { Text("Minimum ${SharedEncryptedBackup.MIN_PASSWORD_LENGTH} characters required for Saved connections") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = token,
                    onValueChange = onTokenChange,
                    label = { Text("Access token (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Discovered & saved devices",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onDiscoverPeers, enabled = !isDiscovering) {
                        Text(if (isDiscovering) "Scanning..." else "Scan LAN")
                    }
                }

                discoveredPeers.forEach { peer ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                Text(peer.endpoint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onConnectDiscoveredPeer(peer) }) { Text("Connect") }
                        }
                    }
                }

                config.savedPeers.forEach { saved ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${saved.name} (Password saved)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                Text(saved.endpoint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onRemoveSavedPeer(saved.id) }) { Text("Remove") }
                        }
                    }
                }

                if (statusMessage.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (config.connectionMode == CompanionConnectionMode.UNSAVED) {
                    TextButton(onClick = onSkipPassword) { Text("Skip Password") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onSaveSettings,
                    enabled = canSave
                ) {
                    Text("Save")
                }
                Button(
                    onClick = onStartSync,
                    enabled = !isSyncing && canSave
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isSyncing) "Syncing..." else "Sync Now")
                }
            }
        }
    )
}

@Composable
fun BackupRestoreDialog(
    defaultBackupDirPath: String,
    statusMessage: String,
    onExportPlainJson: () -> Unit,
    onExportEncrypted: (password: String) -> Unit,
    onImportBackup: (filePath: String, password: String) -> Unit,
    onDismiss: () -> Unit
) {
    var encryptPassword by remember { mutableStateOf("") }
    var importPath by remember { mutableStateOf("$defaultBackupDirPath/${SharedEncryptedBackup.PLAIN_BACKUP_FILE_NAME}") }
    var importPassword by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Backup & Restore", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Export plain JSON (${SharedEncryptedBackup.PLAIN_BACKUP_FILE_NAME}) or Android-compatible encrypted ${SharedEncryptedBackup.FILE_SUFFIX} backups.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onExportPlainJson,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Plain JSON Backup")
                }

                OutlinedTextField(
                    value = encryptPassword,
                    onValueChange = { encryptPassword = it },
                    label = { Text("Encryption password (min ${SharedEncryptedBackup.MIN_PASSWORD_LENGTH} chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { onExportEncrypted(encryptPassword) },
                    enabled = encryptPassword.length >= SharedEncryptedBackup.MIN_PASSWORD_LENGTH,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Encrypted .empbackup")
                }

                Text("Restore from backup file", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = importPath,
                    onValueChange = { importPath = it },
                    label = { Text("Backup file path (.json or .empbackup)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = importPassword,
                    onValueChange = { importPassword = it },
                    label = { Text("Password (if encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onImportBackup(importPath.trim(), importPassword) },
                    enabled = importPath.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import / Restore Notes")
                }

                if (statusMessage.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun SyncConflictPopupDialog(
    conflict: NoteSyncConflict,
    onKeepDesktopOverwriteCompanion: () -> Unit,
    onAcceptCompanionVersion: () -> Unit,
    onKeepBoth: () -> Unit,
    onLater: () -> Unit
) {
    val formatter = SimpleDateFormat("MMM d, yyyy HH:mm:ss", Locale.getDefault())
    val localTime = if (conflict.localNote.updatedAt > 0L) {
        formatter.format(Date(conflict.localNote.updatedAt))
    } else {
        "Unknown"
    }
    val remoteTime = if (conflict.remoteNote.updatedAt > 0L) {
        formatter.format(Date(conflict.remoteNote.updatedAt))
    } else {
        "Unknown"
    }

    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Newer version on Desktop",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "\"${conflict.localNote.title.ifBlank { "Untitled" }}\" has conflicting changes. Choose whether to overwrite with one version or keep both.",
                    style = MaterialTheme.typography.bodyMedium
                )
                ConflictVersionCard(
                    heading = "This Desktop (Newer)",
                    timestamp = localTime,
                    preview = conflict.localNote.content,
                    highlighted = true
                )
                ConflictVersionCard(
                    heading = "Companion Device (Older)",
                    timestamp = remoteTime,
                    preview = conflict.remoteNote.content,
                    highlighted = false
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onLater) { Text("Later") }
                OutlinedButton(onClick = onAcceptCompanionVersion) { Text("Use Other") }
                OutlinedButton(onClick = onKeepBoth) { Text("Keep Both") }
            }
        },
        confirmButton = {
            Button(
                onClick = onKeepDesktopOverwriteCompanion,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Keep Desktop")
            }
        }
    )
}

@Composable
private fun ConflictVersionCard(
    heading: String,
    timestamp: String,
    preview: String,
    highlighted: Boolean
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(heading, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Text(timestamp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = preview.ifBlank { "(Empty note)" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
