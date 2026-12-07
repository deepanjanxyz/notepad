package com.deepanjanxyz.notepad.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.deepanjanxyz.notepad.R
import com.deepanjanxyz.notepad.domain.model.Label
import kotlinx.coroutines.delay

private const val MAX_LABEL_NAME_LENGTH = 30
private const val MAX_LABEL_DESCRIPTION_LENGTH = Label.MAX_DESCRIPTION_LENGTH
private const val DESCRIPTION_LIMIT_FLASH_MS = 1_000L
private const val LABEL_FORM_FADE_IN_MS = 180
private const val LABEL_FORM_FADE_OUT_MS = 150
private const val LABEL_MANAGER_NAME_MAX_LINES = 2
private val LABEL_MANAGER_DIALOG_HEIGHT = 560.dp

/** One place to create and edit labels, including their optional appearance and description. */
@Composable
@Suppress("LongMethod") // Keep label list state and dialog actions in one place.
fun LabelManagerDialog(
    labels: List<Label>,
    onAddLabel: (String, Long?, String?) -> Unit,
    onUpdateLabel: (String, String, Long?, String?) -> Unit,
    onDeleteLabel: (String) -> Unit,
    onDismiss: () -> Unit,
    showAppearance: Boolean = true,
    modifier: Modifier = Modifier
) {
    var editingLabel by remember { mutableStateOf<Label?>(null) }
    var creatingLabel by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = modifier
                    .fillMaxWidth()
                    .height(maxHeight.coerceAtMost(LABEL_MANAGER_DIALOG_HEIGHT))
                    .padding(vertical = 12.dp)
                    .testTag("edit_labels_dialog")
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.labels_edit_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { creatingLabel = !creatingLabel },
                            modifier = Modifier.testTag("add_label_button")
                        ) {
                            Icon(
                                imageVector = if (creatingLabel) Icons.Default.Close else Icons.Default.Add,
                                contentDescription = stringResource(
                                    if (creatingLabel) R.string.labels_cancel else R.string.labels_add
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    AnimatedVisibility(
                        visible = creatingLabel,
                        enter = fadeIn(tween(LABEL_FORM_FADE_IN_MS, easing = FastOutSlowInEasing)) +
                            expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                expandFrom = Alignment.Top,
                                clip = true
                            ),
                        exit = fadeOut(tween(LABEL_FORM_FADE_OUT_MS, easing = FastOutSlowInEasing)) +
                            shrinkVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                shrinkTowards = Alignment.Top,
                                clip = true
                            )
                    ) {
                        InlineLabelCreationForm(
                            labels = labels,
                            showAppearance = showAppearance,
                            onCancel = { creatingLabel = false },
                            onSave = { name, color, description ->
                                onAddLabel(name, color, description)
                                creatingLabel = false
                            }
                        )
                    }
                    if (labels.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                stringResource(R.string.labels_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f).heightIn(max = 430.dp)
                        ) {
                            items(labels, key = { it.name.lowercase() }) { label ->
                                LabelManagerRow(
                                    label = label,
                                    showAppearance = showAppearance,
                                    onEdit = { editingLabel = label },
                                    onDelete = { onDeleteLabel(label.name) }
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss, modifier = Modifier.testTag("done_edit_labels_button")) {
                            Text(stringResource(R.string.labels_done))
                        }
                    }
                }
            }
        }
    }

    if (editingLabel != null) {
        LabelEditorDialog(
            label = editingLabel,
            labels = labels,
            showAppearance = showAppearance,
            onDismiss = { editingLabel = null },
            onSave = { name, color, description ->
                val oldName = editingLabel?.name
                if (oldName == null) onAddLabel(name, color, description)
                else onUpdateLabel(oldName, name, color, description)
                editingLabel = null
            }
        )
    }
}

@Composable
@Suppress("LongMethod") // Keep creation validation and focus handling together.
private fun InlineLabelCreationForm(
    labels: List<Label>,
    showAppearance: Boolean,
    onCancel: () -> Unit,
    onSave: (String, Long?, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var color by remember { mutableStateOf<Long?>(null) }
    var nameLimitFlash by remember { mutableStateOf(false) }
    var descriptionLimitFlash by remember { mutableStateOf(false) }
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val cleanName = Label.sanitizeName(name)
    val duplicate = cleanName.isNotBlank() && labels.any { it.name.equals(cleanName, ignoreCase = true) }
    val editorFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
    )

    LaunchedEffect(nameLimitFlash) {
        if (nameLimitFlash) {
            delay(DESCRIPTION_LIMIT_FLASH_MS)
            nameLimitFlash = false
        }
    }

    LaunchedEffect(descriptionLimitFlash) {
        if (descriptionLimitFlash) {
            delay(DESCRIPTION_LIMIT_FLASH_MS)
            descriptionLimitFlash = false
        }
    }

    val save = {
        if (cleanName.isNotBlank() && !duplicate) {
            focusManager.clearFocus(force = true)
            onSave(cleanName, color, description)
        }
    }

    Column(
        modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { input ->
                if (input.length > MAX_LABEL_NAME_LENGTH) {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    nameLimitFlash = true
                }
                name = input.take(MAX_LABEL_NAME_LENGTH)
            },
            label = { Text(stringResource(R.string.labels_name)) },
            isError = duplicate || nameLimitFlash,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            supportingText = {
                if (duplicate) Text(stringResource(R.string.labels_duplicate))
                else Text("${name.length}/$MAX_LABEL_NAME_LENGTH")
            },
            modifier = Modifier.fillMaxWidth().testTag("label_editor_name"),
            shape = RoundedCornerShape(12.dp),
            colors = editorFieldColors
        )
        if (showAppearance) {
            OutlinedTextField(
                value = description,
                onValueChange = { input ->
                    if (input.length > MAX_LABEL_DESCRIPTION_LENGTH) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        descriptionLimitFlash = true
                    }
                    description = input.take(MAX_LABEL_DESCRIPTION_LENGTH)
                },
                label = { Text(stringResource(R.string.labels_description_optional)) },
                isError = descriptionLimitFlash,
                supportingText = { Text("${description.length}/$MAX_LABEL_DESCRIPTION_LENGTH") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("label_editor_description"),
                shape = RoundedCornerShape(12.dp),
                colors = editorFieldColors
            )
            Text(stringResource(R.string.labels_color), style = MaterialTheme.typography.labelLarge)
            LabelColorPicker(selectedColor = color, onColorSelected = { color = it })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.labels_cancel)) }
            TextButton(
                onClick = { save() },
                enabled = cleanName.isNotBlank() && !duplicate,
                modifier = Modifier.testTag("save_label_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    }
}

@Composable
private fun LabelManagerRow(
    label: Label,
    showAppearance: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember(label.name) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag("label_row_${label.name}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
            LabelChip(
                name = label.name,
                color = label.color.takeIf { showAppearance },
                description = label.description.takeIf { showAppearance },
                defaultContainer = MaterialTheme.colorScheme.surfaceContainerHigh,
                defaultBorder = MaterialTheme.colorScheme.outlineVariant,
                defaultContent = MaterialTheme.colorScheme.onSurface,
                maxLines = LABEL_MANAGER_NAME_MAX_LINES,
                modifier = Modifier.weight(1f)
            )
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(40.dp).testTag("label_overflow_menu_${label.name}")
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.labels_options))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.labels_edit_action)) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = { menuExpanded = false; onEdit() },
                        modifier = Modifier.testTag("rename_menu_item_${label.name}")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.labels_delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
@Suppress("LongMethod") // The editor's validation and form state are intentionally local.
private fun LabelEditorDialog(
    label: Label?,
    labels: List<Label>,
    showAppearance: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Long?, String?) -> Unit
) {
    val originalName = label?.name
    var name by remember(originalName) { mutableStateOf(label?.name.orEmpty()) }
    var description by remember(originalName) { mutableStateOf(label?.description.orEmpty()) }
    var nameLimitFlash by remember(originalName) { mutableStateOf(false) }
    var descriptionLimitFlash by remember(originalName) { mutableStateOf(false) }
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    var color by remember(originalName) { mutableStateOf(label?.color) }
    val cleanName = if (name == originalName) originalName.orEmpty() else Label.sanitizeName(name)
    val duplicate = cleanName.isNotBlank() && labels.any {
        it.name.equals(cleanName, ignoreCase = true) && !it.name.equals(originalName, ignoreCase = true)
    }
    val editorFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
    )

    LaunchedEffect(nameLimitFlash) {
        if (nameLimitFlash) {
            delay(DESCRIPTION_LIMIT_FLASH_MS)
            nameLimitFlash = false
        }
    }

    LaunchedEffect(descriptionLimitFlash) {
        if (descriptionLimitFlash) {
            delay(DESCRIPTION_LIMIT_FLASH_MS)
            descriptionLimitFlash = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (label == null) R.string.labels_new_title else R.string.labels_edit_action)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { input ->
                        if (input.length > MAX_LABEL_NAME_LENGTH) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            nameLimitFlash = true
                        }
                        name = input.take(MAX_LABEL_NAME_LENGTH)
                    },
                    label = { Text(stringResource(R.string.labels_name)) },
                    isError = duplicate || nameLimitFlash,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    supportingText = {
                        if (duplicate) {
                            Text(stringResource(R.string.labels_duplicate))
                        } else {
                            Text("${name.length}/$MAX_LABEL_NAME_LENGTH")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("label_editor_name"),
                    shape = RoundedCornerShape(12.dp),
                    colors = editorFieldColors
                )
                if (showAppearance) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { input ->
                            if (input.length > MAX_LABEL_DESCRIPTION_LENGTH) {
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                descriptionLimitFlash = true
                            }
                            description = input.take(MAX_LABEL_DESCRIPTION_LENGTH)
                        },
                        label = { Text(stringResource(R.string.labels_description_optional)) },
                        isError = descriptionLimitFlash,
                        supportingText = { Text("${description.length}/$MAX_LABEL_DESCRIPTION_LENGTH") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("label_editor_description"),
                        shape = RoundedCornerShape(12.dp),
                        colors = editorFieldColors
                    )
                    Text(stringResource(R.string.labels_color), style = MaterialTheme.typography.labelLarge)
                    LabelColorPicker(
                        selectedColor = color,
                        onColorSelected = { color = it }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    focusManager.clearFocus(force = true)
                    onSave(cleanName, color, description)
                },
                enabled = cleanName.isNotBlank() && !duplicate,
                modifier = Modifier.testTag("save_label_button")
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.labels_cancel)) }
        }
    )
}
