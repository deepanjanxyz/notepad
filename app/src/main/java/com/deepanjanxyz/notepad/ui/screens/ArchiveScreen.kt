package com.deepanjanxyz.notepad.ui.screens

import com.deepanjanxyz.notepad.R
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.deepanjanxyz.notepad.backup.DownloadsBackup
import com.deepanjanxyz.notepad.backup.MarkdownExport
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.ui.components.ActionTooltip
import com.deepanjanxyz.notepad.ui.components.BulkColorPickerSheet
import com.deepanjanxyz.notepad.ui.components.BulkLabelsSheet
import com.deepanjanxyz.notepad.ui.components.MarkdownExportSheet
import com.deepanjanxyz.notepad.ui.components.NewFeatureBadge
import com.deepanjanxyz.notepad.ui.components.NoteCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod") // Archive selection and export share screen state.
fun ArchiveScreen(
    notes: List<Note>,
    isGridLayout: Boolean,
    allTags: List<String> = emptyList(),
    labelDetails: List<Label> = emptyList(),
    onOpenDrawer: () -> Unit,
    isDrawerOpen: () -> Boolean,
    onNavigateBack: () -> Unit,
    onRestoreNote: (Long) -> Unit,
    onRestoreSelected: (List<Long>) -> Unit,
    onMoveSelectedToTrash: (List<Long>) -> Unit,
    onUndoMoveToTrash: (List<Long>) -> Unit,
    onSetSelectedColor: (List<Long>, Int) -> Unit = { _, _ -> },
    onSetSelectedLabel: (List<Long>, String, Boolean) -> Unit = { _, _, _ -> },
    onCreateAndApplyLabel: (List<Long>, String) -> Unit = { _, _ -> },
    onNoteClick: (Note) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }
) {
    val undoLabel = stringResource(R.string.undo)
    var selectedNoteIds by remember { mutableStateOf(setOf<Long>()) }
    var showBulkColorSheet by remember { mutableStateOf(false) }
    var showBulkLabelsSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<(() -> Unit)?>(null) }
    val isSelectionMode = selectedNoteIds.isNotEmpty()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val trashMessage = if (selectedNoteIds.size == 1) {
        stringResource(R.string.archive_note_trashed)
    } else {
        stringResource(R.string.archive_note_trashed_count, selectedNoteIds.size)
    }

    val storagePermissionMessage = stringResource(R.string.storage_permission_export)

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingExport
        pendingExport = null
        if (granted && pending != null) {
            pending()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(storagePermissionMessage)
            }
        }
    }

    fun exportSelected(selected: List<Note>, separateFiles: Boolean) {
        if (selected.isEmpty()) return
        val needsPermission = DownloadsBackup.needsLegacyPermission &&
            !DownloadsBackup.hasFolderAccess(context) &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingExport = { exportSelected(selected, separateFiles) }
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        scope.launch {
            val exportedNoteIds = selected.map { it.id }.toSet()
            val outcome = withContext(Dispatchers.IO) {
                when {
                    selected.size == 1 -> MarkdownExport.exportOne(context, selected.first())
                    separateFiles -> MarkdownExport.exportZip(context, selected)
                    else -> MarkdownExport.exportCombined(context, selected)
                }
            }
            if (!outcome.error && selectedNoteIds == exportedNoteIds) selectedNoteIds = emptySet()
            snackbarHostState.showSnackbar(outcome.message)
        }
    }

    LaunchedEffect(isSelectionMode) {
        if (!isSelectionMode) {
            showBulkColorSheet = false
            showBulkLabelsSheet = false
            showExportSheet = false
        }
    }

    fun toggleSelection(id: Long) {
        selectedNoteIds = if (id in selectedNoteIds) selectedNoteIds - id else selectedNoteIds + id
    }

    // The drawer takes the press while it is open, so a selection clears first and
    // only then does back leave the screen.
    BackHandler(enabled = !isDrawerOpen()) {
        if (isSelectionMode) {
            selectedNoteIds = emptySet()
        } else {
            onNavigateBack()
        }
    }

    ArchiveContent(
        notes = notes,
        isGridLayout = isGridLayout,
        labelDetails = labelDetails,
        isSelectionMode = isSelectionMode,
        selectedNoteIds = selectedNoteIds,
        snackbarHostState = snackbarHostState,
        onOpenDrawer = onOpenDrawer,
        onRestoreNote = onRestoreNote,
        onUnarchiveSelected = {
            onRestoreSelected(selectedNoteIds.toList())
            selectedNoteIds = emptySet()
        },
        onMoveSelectedToTrash = {
            val idsToMoveToTrash = selectedNoteIds.toList()
            onMoveSelectedToTrash(idsToMoveToTrash)
            selectedNoteIds = emptySet()
            showMovedToTrashSnackbar(
                scope,
                snackbarHostState,
                trashMessage,
                undoLabel,
                onUndo = { onUndoMoveToTrash(idsToMoveToTrash) }
            )
        },
        onOpenBulkColorSheet = { showBulkColorSheet = true },
        onOpenBulkLabelsSheet = { showBulkLabelsSheet = true },
        onExportSelected = {
            val chosen = notes.filter { it.id in selectedNoteIds }
            if (chosen.size == 1) {
                exportSelected(chosen, separateFiles = false)
            } else if (chosen.isNotEmpty()) {
                showExportSheet = true
            }
        },
        onNoteClick = onNoteClick,
        onClearSelection = { selectedNoteIds = emptySet() },
        onSelectAll = { selectedNoteIds = notes.map { it.id }.toSet() },
        onToggleSelection = ::toggleSelection,
        modifier = modifier
    )

    if (showBulkColorSheet && selectedNoteIds.isNotEmpty()) {
        val selectedNotes = notes.filter { it.id in selectedNoteIds }
        BulkColorPickerSheet(
            selectedNotes = selectedNotes,
            onColorSelected = { colorIndex ->
                onSetSelectedColor(selectedNoteIds.toList(), colorIndex)
            },
            onDismiss = { showBulkColorSheet = false }
        )
    }

    if (showBulkLabelsSheet && selectedNoteIds.isNotEmpty()) {
        val selectedNotes = notes.filter { it.id in selectedNoteIds }
        BulkLabelsSheet(
            selectedNotes = selectedNotes,
            allUniqueLabels = allTags,
            onSetLabelForSelected = { label, enabled ->
                onSetSelectedLabel(selectedNoteIds.toList(), label, enabled)
            },
            onCreateAndApplyLabel = { newLabel ->
                onCreateAndApplyLabel(selectedNoteIds.toList(), newLabel)
            },
            onDismiss = { showBulkLabelsSheet = false }
        )
    }

    if (showExportSheet && selectedNoteIds.isNotEmpty()) {
        val selectedForExport = notes.filter { it.id in selectedNoteIds }
        MarkdownExportSheet(
            selectedCount = selectedForExport.size,
            onDismiss = { showExportSheet = false },
            onSeparateFiles = {
                showExportSheet = false
                exportSelected(selectedForExport, separateFiles = true)
            },
            onSingleFile = {
                showExportSheet = false
                exportSelected(selectedForExport, separateFiles = false)
            }
        )
    }
}

/** The same Undo the home screen offers, so trashing a batch here is as reversible. */
private fun showMovedToTrashSnackbar(
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    message: String,
    undoLabel: String,
    onUndo: () -> Unit
) {
    scope.launch {
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            onUndo()
        }
    }
}

/** The archive screen's bar, list and empty state. */
@Composable
private fun ArchiveContent(
    notes: List<Note>,
    isGridLayout: Boolean,
    labelDetails: List<Label>,
    isSelectionMode: Boolean,
    selectedNoteIds: Set<Long>,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onRestoreNote: (Long) -> Unit,
    onUnarchiveSelected: () -> Unit,
    onMoveSelectedToTrash: () -> Unit,
    onOpenBulkColorSheet: () -> Unit,
    onOpenBulkLabelsSheet: () -> Unit,
    onExportSelected: () -> Unit,
    onNoteClick: (Note) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onToggleSelection: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding()) },
        topBar = {
            ArchiveTopBar(
                isSelectionMode = isSelectionMode,
                selectedCount = selectedNoteIds.size,
                archiveCount = notes.size,
                onClearSelection = onClearSelection,
                onSelectAll = onSelectAll,
                onUnarchiveSelected = onUnarchiveSelected,
                onMoveSelectedToTrash = onMoveSelectedToTrash,
                onOpenBulkColorSheet = onOpenBulkColorSheet,
                onOpenBulkLabelsSheet = onOpenBulkLabelsSheet,
                onExportSelected = onExportSelected,
                onOpenDrawer = onOpenDrawer
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (notes.isEmpty()) {
                EmptyArchiveState()
            } else {
                ArchiveGrid(
                    notes = notes,
                    isGridLayout = isGridLayout,
                    labelDetails = labelDetails,
                    isSelectionMode = isSelectionMode,
                    selectedNoteIds = selectedNoteIds,
                    onToggleSelection = onToggleSelection,
                    onNoteClick = onNoteClick,
                    onRestoreNote = onRestoreNote
                )
            }
        }
    }
}

/** Cross-fades between the default bar and the contextual selection bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveTopBar(
    isSelectionMode: Boolean,
    selectedCount: Int,
    archiveCount: Int,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onUnarchiveSelected: () -> Unit,
    onMoveSelectedToTrash: () -> Unit,
    onOpenBulkColorSheet: () -> Unit,
    onOpenBulkLabelsSheet: () -> Unit,
    onExportSelected: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    AnimatedContent(
        targetState = isSelectionMode,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "archive_top_bar"
    ) { selecting ->
        if (selecting) {
            ArchiveSelectionTopBar(
                selectedCount = selectedCount,
                onClearSelection = onClearSelection,
                onSelectAll = onSelectAll,
                onUnarchiveSelected = onUnarchiveSelected,
                onMoveSelectedToTrash = onMoveSelectedToTrash,
                onOpenBulkColorSheet = onOpenBulkColorSheet,
                onOpenBulkLabelsSheet = onOpenBulkLabelsSheet,
                onExportSelected = onExportSelected
            )
        } else {
            ArchiveDefaultTopBar(archiveCount = archiveCount, onOpenDrawer = onOpenDrawer)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveSelectionTopBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onUnarchiveSelected: () -> Unit,
    onMoveSelectedToTrash: () -> Unit,
    onOpenBulkColorSheet: () -> Unit,
    onOpenBulkLabelsSheet: () -> Unit,
    onExportSelected: () -> Unit
) {
    TopAppBar(
        title = {
            Text(stringResource(R.string.selection_count, selectedCount))
        },
        navigationIcon = {
            ActionTooltip(stringResource(R.string.trash_clear_selection)) {
                IconButton(onClick = onClearSelection) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.trash_clear_selection))
                }
            }
        },
        actions = {
            ActionTooltip(stringResource(R.string.trash_select_all)) {
                IconButton(onClick = onSelectAll) {
                    Icon(Icons.Default.SelectAll, contentDescription = stringResource(R.string.trash_select_all))
                }
            }
            ActionTooltip(stringResource(R.string.archive_unarchive_selected)) {
                IconButton(
                    onClick = onUnarchiveSelected,
                    modifier = Modifier.testTag("unarchive_selected_button")
                ) {
                    Icon(
                        Icons.Default.Unarchive,
                        contentDescription = stringResource(R.string.archive_unarchive_selected),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            ActionTooltip(stringResource(R.string.archive_move_trash)) {
                IconButton(
                    onClick = onMoveSelectedToTrash,
                    modifier = Modifier.testTag("delete_selected_archive_button")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.archive_move_trash),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            var showMoreMenu by remember { mutableStateOf(false) }
            Box {
                ActionTooltip(stringResource(R.string.editor_more)) {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.testTag("archive_selection_more_button")
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.editor_more)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.bulk_color_action)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = { NewFeatureBadge() },
                        onClick = {
                            showMoreMenu = false
                            onOpenBulkColorSheet()
                        },
                        modifier = Modifier.testTag("archive_color_selected_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.bulk_labels_action)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Label,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = { NewFeatureBadge() },
                        onClick = {
                            showMoreMenu = false
                            onOpenBulkLabelsSheet()
                        },
                        modifier = Modifier.testTag("archive_label_selected_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_export_markdown)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        onClick = {
                            showMoreMenu = false
                            onExportSelected()
                        },
                        modifier = Modifier.testTag("archive_export_selected_button")
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArchiveDefaultTopBar(archiveCount: Int, onOpenDrawer: () -> Unit) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Archive",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.size(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "$archiveCount",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        },
        navigationIcon = {
            ActionTooltip(stringResource(R.string.archive_open_drawer)) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.testTag("archive_drawer_menu_button")
                ) {
                    Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.archive_open_drawer))
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}

/** Shown when nothing has been archived yet. */
@Composable
private fun EmptyArchiveState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(88.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Archive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.archive_empty_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.archive_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** The archived notes, one or two to a row. */
@Composable
private fun ArchiveGrid(
    notes: List<Note>,
    isGridLayout: Boolean,
    labelDetails: List<Label>,
    isSelectionMode: Boolean,
    selectedNoteIds: Set<Long>,
    onToggleSelection: (Long) -> Unit,
    onNoteClick: (Note) -> Unit,
    onRestoreNote: (Long) -> Unit
) {
    LazyVerticalStaggeredGrid(
        columns = if (isGridLayout) StaggeredGridCells.Fixed(2) else StaggeredGridCells.Fixed(1),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 12.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        items(notes, key = { it.id }) { note ->
            NoteCard(
                note = note,
                labelDetails = labelDetails,
                isSelected = selectedNoteIds.contains(note.id),
                isSelectionMode = isSelectionMode,
                isInArchive = true,
                onUnarchive = { onRestoreNote(note.id) },
                searchQuery = "",
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelection(note.id)
                    } else {
                        onNoteClick(note)
                    }
                },
                onLongClick = { onToggleSelection(note.id) },
                modifier = Modifier.animateItem()
            )
        }
    }
}
