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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.desktop.i18n.SharedStringTable
import com.deepanjanxyz.notepad.desktop.theme.DangerRed
import com.deepanjanxyz.notepad.domain.model.Label

private val LabelColorPalette = listOf(
    null,
    0xFF1F4C68L,
    0xFF2C5535L,
    0xFF4B2354L,
    0xFF6B3E26L,
    0xFF254E70L,
    0xFF5E2B3AL
)

@Composable
fun LabelManagementDialog(
    labels: List<Label>,
    languageTag: String,
    onCreateLabel: (name: String, color: Long?, description: String?) -> Unit,
    onUpdateLabel: (oldName: String, newName: String, color: Long?, description: String?) -> Unit,
    onDeleteLabel: (name: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf<Long?>(null) }
    var editingLabel by remember { mutableStateOf<Label?>(null) }
    var errorMsg by remember { mutableStateOf("") }
    var pendingDeleteLabel by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Label,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = SharedStringTable.get(languageTag, "labels_edit_title", "Edit labels"),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = {
                        newName = it
                        errorMsg = ""
                    },
                    label = {
                        Text(
                            if (editingLabel != null) {
                                SharedStringTable.get(languageTag, "labels_rename", "Rename label")
                            } else {
                                SharedStringTable.get(languageTag, "labels_create_hint", "Create new label")
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newDesc,
                    onValueChange = { newDesc = it },
                    label = {
                        Text(SharedStringTable.get(languageTag, "labels_description_optional", "Description (optional)"))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = SharedStringTable.get(languageTag, "labels_color", "Color"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LabelColorPalette.forEach { swatch ->
                        val selected = swatch == newColor
                        val color = swatch?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.surfaceVariant
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .clickable { newColor = swatch },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (swatch == null) MaterialTheme.colorScheme.onSurface else Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
                if (errorMsg.isNotBlank()) {
                    Text(errorMsg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val clean = Label.sanitizeName(newName)
                            if (clean.isBlank()) {
                                errorMsg = "Enter a label name"
                                return@Button
                            }
                            val current = editingLabel
                            if (current != null) {
                                onUpdateLabel(current.name, clean, newColor, newDesc.ifBlank { null })
                                editingLabel = null
                            } else {
                                if (labels.any { it.name.equals(clean, ignoreCase = true) }) {
                                    errorMsg = SharedStringTable.get(languageTag, "labels_duplicate", "Label already exists")
                                    return@Button
                                }
                                onCreateLabel(clean, newColor, newDesc.ifBlank { null })
                            }
                            newName = ""
                            newDesc = ""
                            newColor = null
                        },
                        enabled = newName.isNotBlank()
                    ) {
                        Icon(if (editingLabel != null) Icons.Rounded.Check else Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (editingLabel != null) "Update" else SharedStringTable.get(languageTag, "labels_add", "Add label"))
                    }
                    if (editingLabel != null) {
                        TextButton(onClick = {
                            editingLabel = null
                            newName = ""
                            newDesc = ""
                            newColor = null
                        }) {
                            Text(SharedStringTable.get(languageTag, "labels_cancel", "Cancel"))
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                if (labels.isEmpty()) {
                    Text(
                        text = SharedStringTable.get(languageTag, "labels_empty", "No labels yet. Create one above!"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    labels.forEach { label ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(label.color?.let { Color(it.toInt()) } ?: MaterialTheme.colorScheme.primary)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    label.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        editingLabel = label
                                        newName = label.name
                                        newDesc = label.description.orEmpty()
                                        newColor = label.color
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit label", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { pendingDeleteLabel = label.name },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete label", tint = DangerRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(SharedStringTable.get(languageTag, "labels_done", "Done"))
            }
        }
    )

    pendingDeleteLabel?.let { labelName ->
        AlertDialog(
            onDismissRequest = { pendingDeleteLabel = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = DangerRed
                )
            },
            title = { Text("Delete label?") },
            text = { Text("Delete \"$labelName\"? This will remove the label from all notes.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLabel(labelName)
                        pendingDeleteLabel = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteLabel = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun LanguagePickerDialog(
    selectedTag: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = SharedStringTable.get(selectedTag, "choose_language", "Choose language"),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SharedStringTable.supportedLanguages.forEach { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelect(lang.tag)
                                onDismiss()
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = lang.tag == selectedTag,
                            onClick = {
                                onSelect(lang.tag)
                                onDismiss()
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(lang.displayName, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(SharedStringTable.get(selectedTag, "language_close", "Close"))
            }
        }
    )
}
