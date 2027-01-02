package com.deepanjanxyz.notepad.desktop.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.desktop.theme.noteCardBackground
import com.deepanjanxyz.notepad.domain.model.Folder
import com.deepanjanxyz.notepad.domain.model.FolderTree

@Composable
fun FolderCreateEditDialog(
    folders: List<Folder>,
    editing: Folder?,
    defaultParentId: Long?,
    onSave: (name: String, parentFolderId: Long?, colorIndex: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var parentId by remember(editing, defaultParentId) { mutableStateOf(editing?.parentFolderId ?: defaultParentId) }
    var colorIndex by remember(editing) { mutableIntStateOf(editing?.colorIndex ?: 0) }
    var parentExpanded by remember { mutableStateOf(false) }

    val availableParents = remember(folders, editing) {
        FolderTree.flattenedTree(folders).filter { (candidate, _) ->
            editing == null || FolderTree.canMoveInto(folders, editing.id, candidate.id)
        }
    }
    val parentLabel = folders.firstOrNull { it.id == parentId }?.name ?: "Root (No parent)"

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(if (editing == null) "New folder" else "Edit folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Box {
                    OutlinedButton(
                        onClick = { parentExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Inside: $parentLabel")
                    }
                    DropdownMenu(
                        expanded = parentExpanded,
                        onDismissRequest = { parentExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Root (No parent)") },
                            onClick = {
                                parentId = null
                                parentExpanded = false
                            }
                        )
                        availableParents.forEach { (folder, depth) ->
                            DropdownMenuItem(
                                text = { Text("  ".repeat(depth) + folder.name) },
                                onClick = {
                                    parentId = folder.id
                                    parentExpanded = false
                                }
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Color:", style = MaterialTheme.typography.labelMedium)
                    (0..6).forEach { idx ->
                        val selected = colorIndex == idx
                        val swatch = if (idx == 0) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            noteCardBackground(idx, MaterialTheme.colorScheme.surfaceVariant)
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    shape = CircleShape
                                )
                                .clickable { colorIndex = idx }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    onSave(name.trim(), parentId, colorIndex)
                    onDismiss()
                }
            ) {
                Text(if (editing == null) "Create" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun WallpaperPickerDialog(
    currentColorIndex: Int,
    currentImagePath: String,
    onSave: (colorIndex: Int, imagePath: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedColor by remember(currentColorIndex) { mutableIntStateOf(currentColorIndex) }
    var imagePath by remember(currentImagePath) { mutableStateOf(currentImagePath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Background wallpaper") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pick a tinted backdrop or paste a local PNG/JPG image path.", style = MaterialTheme.typography.bodySmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (0..6).forEach { idx ->
                        val selected = selectedColor == idx
                        val swatch = if (idx == 0) {
                            MaterialTheme.colorScheme.background
                        } else {
                            noteCardBackground(idx, MaterialTheme.colorScheme.surfaceVariant)
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedColor = idx }
                        )
                    }
                }
                OutlinedTextField(
                    value = imagePath,
                    onValueChange = { imagePath = it },
                    label = { Text("Custom image path (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(selectedColor, imagePath.trim())
                    onDismiss()
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                if (currentImagePath.isNotBlank() || currentColorIndex != 0) {
                    TextButton(onClick = {
                        onSave(0, "")
                        onDismiss()
                    }) {
                        Text("Reset")
                    }
                    Spacer(Modifier.width(4.dp))
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
