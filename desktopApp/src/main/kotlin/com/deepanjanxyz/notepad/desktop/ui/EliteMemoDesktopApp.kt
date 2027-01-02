package com.deepanjanxyz.notepad.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepanjanxyz.notepad.desktop.AppVersion
import com.deepanjanxyz.notepad.desktop.data.DesktopBackupManager
import com.deepanjanxyz.notepad.desktop.data.DesktopNoteStore
import com.deepanjanxyz.notepad.desktop.i18n.SharedStringTable
import com.deepanjanxyz.notepad.desktop.sync.CompanionSyncEngine
import com.deepanjanxyz.notepad.desktop.sync.CompanionSyncResult
import com.deepanjanxyz.notepad.desktop.sync.DiscoveredPeer
import com.deepanjanxyz.notepad.desktop.sync.NoteSyncConflict
import com.deepanjanxyz.notepad.desktop.theme.DangerRed
import com.deepanjanxyz.notepad.desktop.theme.EliteMemoDesktopTheme
import com.deepanjanxyz.notepad.desktop.theme.noteCardBackground
import com.deepanjanxyz.notepad.desktop.theme.noteCardForeground
import com.deepanjanxyz.notepad.desktop.theme.noteCardMutedForeground
import com.deepanjanxyz.notepad.domain.model.AppSettings
import com.deepanjanxyz.notepad.domain.model.Folder
import com.deepanjanxyz.notepad.domain.model.FolderTree
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.model.ThemeMode
import com.deepanjanxyz.notepad.domain.security.CompanionConnectionMode
import com.deepanjanxyz.notepad.domain.security.SavedPeerDevice
import com.deepanjanxyz.notepad.domain.security.SharedEncryptedBackup
import com.deepanjanxyz.notepad.domain.util.MarkdownLineParser
import com.deepanjanxyz.notepad.domain.util.NoteFilter
import com.deepanjanxyz.notepad.domain.util.NoteLineBlock
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.launch

enum class DesktopSection(val title: String) {
    NOTES("Notes"),
    ARCHIVE("Archive"),
    TRASH("Trash")
}

@Composable
fun EliteMemoDesktopApp(
    store: DesktopNoteStore,
    forcedThemeMode: String? = null
) {
    val scope = rememberCoroutineScope()
    val settings by store.settings.collectAsState(initial = AppSettings(themeMode = ThemeMode.DARK))
    val activeNotes by store.getAllNotes().collectAsState(initial = emptyList())
    val archiveNotes by store.getArchiveNotes().collectAsState(initial = emptyList())
    val trashNotes by store.getTrashNotes().collectAsState(initial = emptyList())
    val labels by store.getAllLabels().collectAsState(initial = emptyList())
    val labelDetails by store.getLabelDetails().collectAsState(initial = emptyList())
    val storedSyncConfig by store.companionConfig.collectAsState(initial = store.snapshotCompanionConfig())
    val appLockConfig by store.appLockConfig.collectAsState(initial = store.snapshotAppLockConfig())
    val appLanguage by store.appLanguage.collectAsState(initial = store.snapshotAppLanguage())
    val folders by store.folders.collectAsState(initial = emptyList())
    val noteFolders by store.noteFolders.collectAsState(initial = emptyMap())
    val wallpaperColorIndex by store.wallpaperColorIndex.collectAsState(initial = 0)
    val wallpaperPath by store.wallpaperPath.collectAsState(initial = "")
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<Folder?>(null) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showDrawingDialog by remember { mutableStateOf(false) }
    var pendingDeleteFolder by remember { mutableStateOf<Folder?>(null) }

    var isUnlocked by remember { mutableStateOf(!(appLockConfig.enabled && appLockConfig.isConfigured)) }
    var showAppLockDialog by remember { mutableStateOf(false) }
    var showLabelDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var pendingTrashNote by remember { mutableStateOf<Note?>(null) }
    var pendingDeleteForeverNote by remember { mutableStateOf<Note?>(null) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }

    var currentSection by remember { mutableStateOf(DesktopSection.NOTES) }
    var searchQuery by remember { mutableStateOf("") }
    var searchColorFilter by remember { mutableStateOf<Int?>(null) }
    var searchFilterChip by remember { mutableStateOf("ALL") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    val searchFocusRequester = remember { FocusRequester() }
    var selectedNoteId by remember { mutableStateOf<Long?>(null) }
    var editorTitle by remember { mutableStateOf("") }
    var editorContent by remember { mutableStateOf("") }
    var isPreviewMode by remember { mutableStateOf(true) }
    var showColorDialog by remember { mutableStateOf(false) }

    var showSyncDialog by remember { mutableStateOf(false) }
    var draftSyncConfig by remember { mutableStateOf(storedSyncConfig) }
    var syncPasswordInput by remember { mutableStateOf("") }
    var sessionSyncPassword by remember { mutableStateOf("") }
    var companionToken by remember { mutableStateOf("") }
    var isSyncing by remember { mutableStateOf(false) }
    var isDiscovering by remember { mutableStateOf(false) }
    var discoveredPeers by remember { mutableStateOf<List<DiscoveredPeer>>(emptyList()) }
    var syncStatus by remember { mutableStateOf("Locked • Not paired") }
    var pendingConflict by remember { mutableStateOf<NoteSyncConflict?>(null) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf("") }

    LaunchedEffect(storedSyncConfig) {
        draftSyncConfig = storedSyncConfig
        syncStatus = when {
            !storedSyncConfig.enabled -> "Sync disabled"
            storedSyncConfig.connectionMode == CompanionConnectionMode.SAVED && storedSyncConfig.hasSavedPassword ->
                if (storedSyncConfig.autoSync) "Locked • Auto-sync on" else "Locked • Manual sync"
            else -> "Unsaved • Prompts before overwrite"
        }
    }

    LaunchedEffect(storedSyncConfig.enabled) {
        if (storedSyncConfig.enabled && forcedThemeMode == null) {
            val found = CompanionSyncEngine.discoverLocalCompanions(storedSyncConfig.endpoint)
            if (found.isNotEmpty()) {
                discoveredPeers = found
                syncStatus = "${found.size} LAN device(s) found • Ready to pair"
            }
        }
    }

    val baseList = when (currentSection) {
        DesktopSection.NOTES -> activeNotes
        DesktopSection.ARCHIVE -> archiveNotes
        DesktopSection.TRASH -> trashNotes
    }
    val visibleNotes = remember(baseList, searchQuery, searchColorFilter, searchFilterChip, selectedTag, selectedFolderId, folders, noteFolders, settings.sortOption) {
        val folderSet = selectedFolderId?.let { FolderTree.descendantIds(folders, it) + it }
        val filtered = NoteFilter.filterNotes(
            notes = baseList,
            query = searchQuery,
            colorFilter = searchColorFilter,
            tagFilter = selectedTag
        ).filter { note ->
            if (folderSet != null && noteFolders[note.id] !in folderSet) return@filter false
            when (searchFilterChip) {
                "PINNED" -> note.isPinned
                "CHECKLIST" -> MarkdownLineParser.parse(note.content).any { it is NoteLineBlock.Checklist }
                else -> true
            }
        }
        val comparator = when (settings.sortOption) {
            "CREATED" -> compareByDescending<Note> { it.createdAt }
            "TITLE" -> compareBy<Note> { it.title.lowercase() }
            "COLOR" -> compareBy<Note> { it.colorIndex }.thenByDescending { it.updatedAt }
            else -> compareByDescending<Note> { it.updatedAt }
        }
        filtered.sortedWith(compareByDescending<Note> { it.isPinned }.then(comparator))
    }
    val selectedNote = remember(visibleNotes, baseList, selectedNoteId) {
        val targetId = selectedNoteId ?: visibleNotes.firstOrNull()?.id
        baseList.firstOrNull { it.id == targetId } ?: visibleNotes.firstOrNull()
    }

    LaunchedEffect(selectedNote?.id) {
        editorTitle = selectedNote?.title.orEmpty()
        editorContent = selectedNote?.content.orEmpty()
        selectedNoteId = selectedNote?.id
    }

    val effectiveTheme = forcedThemeMode ?: settings.themeMode
    val isDark = effectiveTheme != ThemeMode.LIGHT

    EliteMemoDesktopTheme(themeMode = effectiveTheme) {
        if (appLockConfig.enabled && appLockConfig.isConfigured && !isUnlocked && forcedThemeMode == null) {
            AppLockScreen(
                lockConfig = appLockConfig,
                onUnlocked = { isUnlocked = true }
            )
            return@EliteMemoDesktopTheme
        }

        val createNewNote: () -> Unit = {
            scope.launch {
                val newId = store.insertOrUpdate(Note(title = "", content = ""))
                currentSection = DesktopSection.NOTES
                selectedTag = null
                selectedNoteId = newId
                isPreviewMode = false
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.isCtrlPressed) {
                        when {
                            event.key == Key.N && !event.isShiftPressed -> {
                                createNewNote()
                                true
                            }
                            event.key == Key.F && !event.isShiftPressed -> {
                                try { searchFocusRequester.requestFocus() } catch (_: IllegalStateException) {}
                                true
                            }
                            event.key == Key.E && !event.isShiftPressed -> {
                                isPreviewMode = !isPreviewMode
                                true
                            }
                            event.key == Key.P && !event.isShiftPressed -> {
                                selectedNote?.let { scope.launch { store.togglePin(it.id, !it.isPinned) } }
                                true
                            }
                            event.key == Key.B && event.isShiftPressed -> {
                                backupStatus = ""
                                showBackupDialog = true
                                true
                            }
                            event.key == Key.L && event.isShiftPressed -> {
                                showAppLockDialog = true
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                },
            color = if (wallpaperColorIndex == 0) MaterialTheme.colorScheme.background else noteCardBackground(wallpaperColorIndex, MaterialTheme.colorScheme.background)
        ) {
            val wallpaperBitmap = remember(wallpaperPath) {
                if (wallpaperPath.isBlank()) null
                else runCatching {
                    val file = File(wallpaperPath)
                    if (file.exists()) ImageIO.read(file)?.toComposeImageBitmap() else null
                }.getOrNull()
            }
            Box(modifier = Modifier.fillMaxSize()) {
                if (wallpaperBitmap != null) {
                    Image(
                        bitmap = wallpaperBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.25f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            Row(modifier = Modifier.fillMaxSize()) {
                SidebarRail(
                    currentSection = currentSection,
                    labels = labels,
                    folders = folders,
                    selectedFolderId = selectedFolderId,
                    selectedTag = selectedTag,
                    activeCount = activeNotes.size,
                    archiveCount = archiveNotes.size,
                    trashCount = trashNotes.size,
                    isDark = isDark,
                    appLockEnabled = appLockConfig.enabled && appLockConfig.isConfigured,
                    languageTag = appLanguage,
                    syncStatus = syncStatus,
                    onSelectSection = {
                        currentSection = it
                        selectedTag = null
                    },
                    onSelectTag = { tag ->
                        currentSection = DesktopSection.NOTES
                        selectedTag = if (selectedTag == tag) null else tag
                    },
                    onSelectFolder = { id ->
                        currentSection = DesktopSection.NOTES
                        selectedTag = null
                        selectedFolderId = if (selectedFolderId == id) null else id
                    },
                    onCreateFolder = {
                        editingFolder = null
                        showFolderDialog = true
                    },
                    onDeleteFolder = { folder -> pendingDeleteFolder = folder },
                    onOpenWallpaper = { showWallpaperDialog = true },
                    onManageLabels = { showLabelDialog = true },
                    onOpenLanguage = { showLanguageDialog = true },
                    onOpenSync = {
                        draftSyncConfig = storedSyncConfig
                        showSyncDialog = true
                    },
                    onOpenBackup = {
                        backupStatus = ""
                        showBackupDialog = true
                    },
                    onOpenAppLock = { showAppLockDialog = true },
                    onToggleTheme = {
                        scope.launch {
                            store.setThemeMode(if (isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                        }
                    },
                    onCreateNote = createNewNote
                )

                Column(modifier = Modifier.weight(1.05f).fillMaxHeight().padding(horizontal = 20.dp, vertical = 16.dp)) {
                    val localizedSectionTitle = selectedTag?.let { "#$it" } ?: when (currentSection) {
                        DesktopSection.NOTES -> SharedStringTable.get(appLanguage, "drawer_notes", "Notes")
                        DesktopSection.ARCHIVE -> SharedStringTable.get(appLanguage, "drawer_archive", "Archive")
                        DesktopSection.TRASH -> SharedStringTable.get(appLanguage, "drawer_trash", "Trash")
                    }
                    TopSearchBar(
                        query = searchQuery,
                        isGridLayout = settings.isGridLayout,
                        sectionTitle = localizedSectionTitle,
                        languageTag = appLanguage,
                        colorFilter = searchColorFilter,
                        filterChip = searchFilterChip,
                        sortOption = settings.sortOption,
                        searchFocusRequester = searchFocusRequester,
                        onQueryChange = { searchQuery = it },
                        onColorFilterChange = { searchColorFilter = it },
                        onFilterChipChange = { searchFilterChip = it },
                        onSortOptionChange = { opt -> scope.launch { store.setSortOption(opt) } },
                        onToggleLayout = { scope.launch { store.setGridLayout(!settings.isGridLayout) } },
                        onEmptyTrash = if (currentSection == DesktopSection.TRASH && trashNotes.isNotEmpty()) {
                            { showEmptyTrashConfirm = true }
                        } else {
                            null
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    if (visibleNotes.isEmpty()) {
                        EmptyNotesState(section = currentSection, query = searchQuery)
                    } else if (settings.isGridLayout) {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 230.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleNotes, key = { it.id }) { note ->
                                NoteCardItem(
                                    note = note,
                                    isSelected = note.id == selectedNote?.id,
                                    onClick = { selectedNoteId = note.id },
                                    onToggleChecklist = { lineIdx ->
                                        scope.launch {
                                            store.toggleChecklistLine(note.id, lineIdx)
                                            if (note.id == selectedNote?.id) {
                                                editorContent = MarkdownLineParser.toggleChecklistAt(editorContent, lineIdx, moveCheckedToBottom = false)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 20.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(visibleNotes, key = { it.id }) { note ->
                                NoteCardItem(
                                    note = note,
                                    isSelected = note.id == selectedNote?.id,
                                    onClick = { selectedNoteId = note.id },
                                    onToggleChecklist = { lineIdx ->
                                        scope.launch {
                                            store.toggleChecklistLine(note.id, lineIdx)
                                            if (note.id == selectedNote?.id) {
                                                editorContent = MarkdownLineParser.toggleChecklistAt(editorContent, lineIdx, moveCheckedToBottom = false)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                )

                EditorPane(
                    note = selectedNote,
                    title = editorTitle,
                    content = editorContent,
                    isPreviewMode = isPreviewMode,
                    onTogglePreviewMode = { isPreviewMode = !isPreviewMode },
                    onTitleChange = { value ->
                        editorTitle = value
                        selectedNote?.let { current ->
                            scope.launch {
                                store.insertOrUpdate(current.copy(title = value, content = editorContent, updatedAt = System.currentTimeMillis()))
                            }
                        }
                    },
                    onContentChange = { value ->
                        editorContent = value
                        selectedNote?.let { current ->
                            scope.launch {
                                store.insertOrUpdate(current.copy(title = editorTitle, content = value, updatedAt = System.currentTimeMillis()))
                            }
                        }
                    },
                    onToggleChecklist = { lineIdx ->
                        selectedNote?.let { current ->
                            val updated = MarkdownLineParser.toggleChecklistAt(editorContent, lineIdx, moveCheckedToBottom = false)
                            editorContent = updated
                            scope.launch {
                                store.insertOrUpdate(current.copy(title = editorTitle, content = updated, updatedAt = System.currentTimeMillis()))
                            }
                        }
                    },
                    onAddTag = { tag ->
                        selectedNote?.let { current ->
                            scope.launch { store.setTagForNotes(listOf(current.id), tag, enabled = true) }
                        }
                    },
                    onRemoveTag = { tag ->
                        selectedNote?.let { current ->
                            scope.launch { store.setTagForNotes(listOf(current.id), tag, enabled = false) }
                        }
                    },
                    onTogglePin = {
                        selectedNote?.let { scope.launch { store.togglePin(it.id, !it.isPinned) } }
                    },
                    onOpenColors = { showColorDialog = true },
                    onOpenDrawing = { showDrawingDialog = true },
                    onArchiveToggle = {
                        selectedNote?.let {
                            scope.launch {
                                if (it.inArchive) store.restoreFromArchive(it.id) else store.moveToArchive(it.id)
                            }
                        }
                    },
                    onTrashOrRestore = {
                        selectedNote?.let {
                            if (it.inTrash) {
                                scope.launch { store.restoreFromTrash(it.id) }
                            } else {
                                pendingTrashNote = it
                            }
                        }
                    },
                    onDeleteForever = {
                        selectedNote?.let { pendingDeleteForeverNote = it }
                    },
                    modifier = Modifier.weight(1.05f).fillMaxHeight()
                )
            }
            }
        }

        if (showDrawingDialog && selectedNote != null) {
            DesktopDrawingDialog(
                initialContent = editorContent,
                onSave = { combined ->
                    editorContent = combined
                    scope.launch {
                        store.insertOrUpdate(
                            selectedNote.copy(
                                title = editorTitle,
                                content = combined,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    showDrawingDialog = false
                },
                onDismiss = { showDrawingDialog = false }
            )
        }

        if (showFolderDialog) {
            FolderCreateEditDialog(
                folders = folders,
                editing = editingFolder,
                defaultParentId = selectedFolderId,
                onSave = { name, parentId, colorIdx ->
                    val current = editingFolder
                    if (current == null) {
                        store.insertFolder(name, parentId, colorIdx)
                    } else {
                        store.updateFolder(current.id, name, parentId, colorIdx)
                    }
                },
                onDismiss = {
                    showFolderDialog = false
                    editingFolder = null
                }
            )
        }

        pendingDeleteFolder?.let { folderToDelete ->
            AlertDialog(
                onDismissRequest = { pendingDeleteFolder = null },
                icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = DangerRed) },
                title = { Text("Delete folder?") },
                text = { Text("Delete \"${folderToDelete.name}\" and any subfolders inside it? Notes inside will stay safe in Notes.") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        onClick = {
                            store.deleteFolder(folderToDelete.id)
                            if (selectedFolderId == folderToDelete.id) selectedFolderId = null
                            pendingDeleteFolder = null
                        }
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteFolder = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showWallpaperDialog) {
            WallpaperPickerDialog(
                currentColorIndex = wallpaperColorIndex,
                currentImagePath = wallpaperPath,
                onSave = { colorIdx, path -> store.setWallpaper(colorIdx, path) },
                onDismiss = { showWallpaperDialog = false }
            )
        }

        if (showLabelDialog) {
            LabelManagementDialog(
                labels = labelDetails,
                languageTag = appLanguage,
                onCreateLabel = { name, color, desc ->
                    scope.launch { store.insertLabel(name, color, desc) }
                },
                onUpdateLabel = { oldName, newName, color, desc ->
                    scope.launch { store.updateLabel(oldName, newName, color, desc) }
                },
                onDeleteLabel = { name ->
                    scope.launch {
                        store.deleteLabel(name)
                        if (selectedTag == name) selectedTag = null
                    }
                },
                onDismiss = { showLabelDialog = false }
            )
        }

        if (showLanguageDialog) {
            LanguagePickerDialog(
                selectedTag = appLanguage,
                onSelect = { tag -> store.setAppLanguage(tag) },
                onDismiss = { showLanguageDialog = false }
            )
        }

        pendingTrashNote?.let { noteToTrash ->
            val noteTitle = noteToTrash.title.ifBlank { "Untitled note" }
            AlertDialog(
                onDismissRequest = { pendingTrashNote = null },
                icon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = DangerRed) },
                title = { Text("Move note to Trash?") },
                text = { Text("\"$noteTitle\" will be moved to Trash. You can restore it later.") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        onClick = {
                            scope.launch { store.moveToTrash(noteToTrash.id) }
                            pendingTrashNote = null
                        }
                    ) {
                        Text("Move to Trash")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingTrashNote = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        pendingDeleteForeverNote?.let { noteToDelete ->
            val noteTitle = noteToDelete.title.ifBlank { "Untitled note" }
            AlertDialog(
                onDismissRequest = { pendingDeleteForeverNote = null },
                icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = DangerRed) },
                title = { Text("Delete permanently?") },
                text = { Text("\"$noteTitle\" will be permanently deleted. This action cannot be undone.") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        onClick = {
                            scope.launch { store.permanentlyDelete(noteToDelete.id) }
                            pendingDeleteForeverNote = null
                        }
                    ) {
                        Text("Delete forever")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteForeverNote = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showEmptyTrashConfirm) {
            AlertDialog(
                onDismissRequest = { showEmptyTrashConfirm = false },
                icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = DangerRed) },
                title = { Text("Empty Trash?") },
                text = { Text("All ${trashNotes.size} note(s) in Trash will be permanently deleted. This action cannot be undone.") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        onClick = {
                            scope.launch { store.emptyTrash() }
                            showEmptyTrashConfirm = false
                        }
                    ) {
                        Text("Empty Trash")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEmptyTrashConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (showColorDialog && selectedNote != null) {
            NoteColorPickerDialog(
                selectedColorIndex = selectedNote.colorIndex,
                onSelect = { colorIndex ->
                    scope.launch { store.updateNotesColor(listOf(selectedNote.id), colorIndex) }
                    showColorDialog = false
                },
                onDismiss = { showColorDialog = false }
            )
        }

        if (showAppLockDialog) {
            AppLockSettingsDialog(
                current = appLockConfig,
                onSave = { store.updateAppLockConfig(it) },
                onLockNow = {
                    isUnlocked = false
                    showAppLockDialog = false
                },
                onDismiss = { showAppLockDialog = false }
            )
        }

        if (showSyncDialog) {
            CompanionSyncDialog(
                config = draftSyncConfig,
                passwordInput = syncPasswordInput,
                token = companionToken,
                isSyncing = isSyncing,
                discoveredPeers = discoveredPeers,
                isDiscovering = isDiscovering,
                statusMessage = syncStatus,
                onConfigChange = { draftSyncConfig = it },
                onPasswordChange = { syncPasswordInput = it },
                onTokenChange = { companionToken = it },
                onDiscoverPeers = {
                    scope.launch {
                        isDiscovering = true
                        val found = CompanionSyncEngine.discoverLocalCompanions(draftSyncConfig.endpoint)
                        discoveredPeers = found
                        syncStatus = if (found.isEmpty()) {
                            "No LAN companion detected yet. Enter URL or start EliteMemoProAPI."
                        } else {
                            "Found ${found.size} device(s) on LAN. Enter pairing password to connect."
                        }
                        isDiscovering = false
                    }
                },
                onConnectDiscoveredPeer = { peer ->
                    draftSyncConfig = draftSyncConfig.copy(
                        endpoint = peer.endpoint,
                        enabled = true,
                        connectionMode = CompanionConnectionMode.SAVED
                    )
                    syncStatus = "Selected ${peer.name}. Enter password to pair & save."
                },
                onRemoveSavedPeer = { peerId ->
                    val updated = draftSyncConfig.removePeer(peerId)
                    draftSyncConfig = updated
                    store.updateCompanionConfig(updated)
                    syncStatus = "Removed saved peer device"
                },
                onSaveSettings = {
                    val updatedConfig = if (syncPasswordInput.length >= SharedEncryptedBackup.MIN_PASSWORD_LENGTH) {
                        val (saltHex, proofHex) = SharedEncryptedBackup.createPasswordProof(syncPasswordInput)
                        sessionSyncPassword = syncPasswordInput
                        val peer = SavedPeerDevice(
                            id = draftSyncConfig.endpoint.trim().trimEnd('/'),
                            name = draftSyncConfig.deviceName.ifBlank { "Companion Device" },
                            endpoint = draftSyncConfig.endpoint.trim().trimEnd('/'),
                            passwordSaltHex = saltHex,
                            passwordProofHex = proofHex,
                            autoSync = draftSyncConfig.autoSync,
                            lastPairedAt = System.currentTimeMillis()
                        )
                        draftSyncConfig
                            .copy(passwordSaltHex = saltHex, passwordProofHex = proofHex)
                            .upsertPeer(peer)
                    } else {
                        draftSyncConfig
                    }
                    store.updateCompanionConfig(updatedConfig)
                    draftSyncConfig = updatedConfig
                    syncPasswordInput = ""
                    syncStatus = if (updatedConfig.connectionMode == CompanionConnectionMode.SAVED) {
                        "Saved encrypted pairing proof (stored until password changes)"
                    } else {
                        "Saved as unsaved connection (will ask before overwrite)"
                    }
                },
                onSkipPassword = {
                    sessionSyncPassword = ""
                    syncPasswordInput = ""
                    syncStatus = "Password skipped — will ask before overwriting"
                },
                onStartSync = {
                    scope.launch {
                        isSyncing = true
                        val activePassword = syncPasswordInput.ifBlank { sessionSyncPassword }
                        if (draftSyncConfig.connectionMode == CompanionConnectionMode.SAVED &&
                            draftSyncConfig.hasSavedPassword &&
                            activePassword.isNotBlank() &&
                            !CompanionSyncEngine.verifyPairingPassword(activePassword, draftSyncConfig)
                        ) {
                            syncStatus = "Sync password does not match saved pairing proof"
                            isSyncing = false
                            return@launch
                        }
                        if (activePassword.isNotBlank()) sessionSyncPassword = activePassword
                        when (val result = CompanionSyncEngine.fetchAndPlanSync(
                            baseUrl = draftSyncConfig.endpoint,
                            localNotes = store.snapshotNotes(),
                            authToken = companionToken,
                            syncPassword = activePassword
                        )) {
                            is CompanionSyncResult.Connected -> {
                                val plan = result.plan
                                syncStatus = "Connected (${result.remoteCount} remote): ${plan.toImportLocally.size} import, ${plan.toPushToCompanion.size} push, ${plan.conflictsForDesktopPopup.size} desktop conflict(s), ${plan.conflictsDeferredToCompanion.size} deferred to companion."
                                if (plan.conflictsForDesktopPopup.isNotEmpty()) {
                                    pendingConflict = plan.conflictsForDesktopPopup.first()
                                    showSyncDialog = false
                                }
                            }
                            is CompanionSyncResult.Failed -> {
                                syncStatus = "Sync failed: ${result.reason}"
                            }
                        }
                        isSyncing = false
                    }
                },
                onDismiss = { showSyncDialog = false }
            )
        }

        if (showBackupDialog) {
            BackupRestoreDialog(
                defaultBackupDirPath = DesktopBackupManager.defaultBackupDir().absolutePath,
                statusMessage = backupStatus,
                onExportPlainJson = {
                    runCatching { DesktopBackupManager.exportPlainJson(store.snapshotNotes()) }
                        .onSuccess { backupStatus = "Saved plain JSON backup: ${it.absolutePath}" }
                        .onFailure { backupStatus = "Export failed: ${it.message}" }
                },
                onExportEncrypted = { password ->
                    runCatching { DesktopBackupManager.exportEncryptedBackup(store.snapshotNotes(), password) }
                        .onSuccess { backupStatus = "Saved encrypted backup: ${it.absolutePath}" }
                        .onFailure { backupStatus = "Encrypted export failed: ${it.message}" }
                },
                onImportBackup = { filePath, password ->
                    scope.launch {
                        DesktopBackupManager.importBackup(File(filePath), password)
                            .onSuccess { notes ->
                                val count = store.importBackupNotes(notes)
                                backupStatus = "Restored $count note(s) from backup"
                            }
                            .onFailure { backupStatus = "Import failed: ${it.message}" }
                    }
                },
                onDismiss = { showBackupDialog = false }
            )
        }

        pendingConflict?.let { conflict ->
            SyncConflictPopupDialog(
                conflict = conflict,
                onKeepDesktopOverwriteCompanion = {
                    syncStatus = "Kept newer desktop version for \"${conflict.localNote.title}\""
                    pendingConflict = null
                },
                onAcceptCompanionVersion = {
                    scope.launch {
                        store.insertOrUpdate(
                            conflict.localNote.copy(
                                content = conflict.remoteNote.content,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    syncStatus = "Updated \"${conflict.localNote.title}\" from companion"
                    pendingConflict = null
                },
                onKeepBoth = {
                    scope.launch {
                        store.insertOrUpdate(CompanionSyncEngine.buildConflictCopyNote(conflict))
                    }
                    syncStatus = "Kept both versions of \"${conflict.localNote.title}\""
                    pendingConflict = null
                },
                onLater = { pendingConflict = null }
            )
        }
    }
}

@Composable
private fun SidebarRail(
    currentSection: DesktopSection,
    labels: List<String>,
    folders: List<Folder>,
    selectedFolderId: Long?,
    selectedTag: String?,
    activeCount: Int,
    archiveCount: Int,
    trashCount: Int,
    isDark: Boolean,
    appLockEnabled: Boolean,
    languageTag: String,
    syncStatus: String,
    onSelectSection: (DesktopSection) -> Unit,
    onSelectTag: (String) -> Unit,
    onSelectFolder: (Long) -> Unit,
    onCreateFolder: () -> Unit,
    onDeleteFolder: (Folder) -> Unit,
    onOpenWallpaper: () -> Unit,
    onManageLabels: () -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAppLock: () -> Unit,
    onToggleTheme: () -> Unit,
    onCreateNote: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.width(240.dp).fillMaxHeight()
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val appIconBitmap = remember {
                    runCatching {
                        val stream = object {}.javaClass.classLoader.getResourceAsStream("app_icon_128.png")
                        stream?.use { ImageIO.read(it)?.toComposeImageBitmap() }
                    }.getOrNull()
                }
                if (appIconBitmap != null) {
                    Image(
                        bitmap = appIconBitmap,
                        contentDescription = "Elite Memo Pro",
                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Elite Memo Pro", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text("v${AppVersion.VERSION_NAME} • Shared KMP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = onCreateNote,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(SharedStringTable.get(languageTag, "add_note", "New Note"))
            }

            Spacer(Modifier.height(16.dp))

            SidebarNavItem(Icons.Rounded.Description, SharedStringTable.get(languageTag, "drawer_notes", "Notes"), activeCount, currentSection == DesktopSection.NOTES && selectedTag == null) {
                onSelectSection(DesktopSection.NOTES)
            }
            SidebarNavItem(Icons.Rounded.Archive, SharedStringTable.get(languageTag, "drawer_archive", "Archive"), archiveCount, currentSection == DesktopSection.ARCHIVE) {
                onSelectSection(DesktopSection.ARCHIVE)
            }
            SidebarNavItem(Icons.Rounded.Delete, SharedStringTable.get(languageTag, "drawer_trash", "Trash"), trashCount, currentSection == DesktopSection.TRASH) {
                onSelectSection(DesktopSection.TRASH)
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "FOLDERS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(onClick = onCreateFolder, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                }
            }
            FolderTree.flattenedTree(folders).forEach { (folder, depth) ->
                val isSelected = selectedFolderId == folder.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (depth * 12).dp, top = 1.dp, bottom = 1.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onSelectFolder(folder.id) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = if (folder.colorIndex == 0) MaterialTheme.colorScheme.primary else noteCardBackground(folder.colorIndex, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete folder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp).clickable { onDeleteFolder(folder) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = SharedStringTable.get(languageTag, "drawer_labels", "Labels").uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Edit",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onManageLabels).padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            labels.forEach { tag ->
                SidebarNavItem(Icons.AutoMirrored.Rounded.Label, tag, null, selectedTag == tag) { onSelectTag(tag) }
            }

            Spacer(Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSync)
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Companion Sync", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                        Text(syncStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            SidebarActionRow(
                icon = Icons.Rounded.Security,
                label = if (appLockEnabled) "App Lock (On)" else "App Lock",
                onClick = onOpenAppLock
            )
            SidebarActionRow(
                icon = Icons.Rounded.Lock,
                label = SharedStringTable.get(languageTag, "backup_restore", "Backup & Restore"),
                onClick = onOpenBackup
            )
            SidebarActionRow(
                icon = Icons.Rounded.Wallpaper,
                label = "Wallpaper",
                onClick = onOpenWallpaper
            )
            SidebarActionRow(
                icon = Icons.Rounded.Language,
                label = SharedStringTable.supportedLanguages.firstOrNull { it.tag == languageTag }?.displayName
                    ?: SharedStringTable.get(languageTag, "app_language", "App language"),
                onClick = onOpenLanguage
            )
            SidebarActionRow(
                icon = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                label = if (isDark) "Switch to Light" else "Switch to Dark",
                onClick = onToggleTheme
            )
        }
    }
}

@Composable
private fun SidebarActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal), color = fg, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count != null && count > 0) {
            Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.78f))
        }
    }
}

@Composable
private fun TopSearchBar(
    query: String,
    isGridLayout: Boolean,
    sectionTitle: String,
    languageTag: String,
    colorFilter: Int?,
    filterChip: String,
    sortOption: String,
    searchFocusRequester: FocusRequester,
    onQueryChange: (String) -> Unit,
    onColorFilterChange: (Int?) -> Unit,
    onFilterChipChange: (String) -> Unit,
    onSortOptionChange: (String) -> Unit,
    onToggleLayout: () -> Unit,
    onEmptyTrash: (() -> Unit)?
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(sectionTitle, style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onEmptyTrash != null) {
                    TextButton(onClick = onEmptyTrash) {
                        Text("Empty trash", color = DangerRed)
                    }
                }
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort notes"
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        listOf(
                            "LAST_MODIFIED" to "Last modified",
                            "CREATED" to "Created date",
                            "TITLE" to "Title (A-Z)",
                            "COLOR" to "Color"
                        ).forEach { (key, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                trailingIcon = if (sortOption == key) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else {
                                    null
                                },
                                onClick = {
                                    onSortOptionChange(key)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = onToggleLayout) {
                    Icon(
                        imageVector = if (isGridLayout) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                        contentDescription = "Toggle layout"
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().height(44.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            SharedStringTable.get(languageTag, "search_hint", "Search your notes"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().focusRequester(searchFocusRequester)
                    )
                }
                if (query.isNotEmpty() || colorFilter != null || filterChip != "ALL") {
                    IconButton(
                        onClick = {
                            onQueryChange("")
                            onColorFilterChange(null)
                            onFilterChipChange("ALL")
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear filters", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = filterChip == "ALL",
                onClick = { onFilterChipChange("ALL") },
                label = { Text("All") }
            )
            FilterChip(
                selected = filterChip == "PINNED",
                onClick = { onFilterChipChange(if (filterChip == "PINNED") "ALL" else "PINNED") },
                label = { Text(SharedStringTable.get(languageTag, "pinned", "Pinned")) }
            )
            FilterChip(
                selected = filterChip == "CHECKLIST",
                onClick = { onFilterChipChange(if (filterChip == "CHECKLIST") "ALL" else "CHECKLIST") },
                label = { Text("Checklists") }
            )
            Spacer(Modifier.width(4.dp))
            (0..6).forEach { colorIdx ->
                val selected = (colorIdx == 0 && colorFilter == null) || colorFilter == colorIdx
                val dotColor = if (colorIdx == 0) {
                    MaterialTheme.colorScheme.outline
                } else {
                    noteCardBackground(colorIdx, MaterialTheme.colorScheme.surfaceVariant)
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            shape = CircleShape
                        )
                        .clickable { onColorFilterChange(if (colorIdx == 0 || colorFilter == colorIdx) null else colorIdx) }
                )
            }
        }
    }
}

@Composable
private fun NoteCardItem(
    note: Note,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleChecklist: (lineIndex: Int) -> Unit
) {
    val bg = noteCardBackground(note.colorIndex, MaterialTheme.colorScheme.surface)
    val fg = noteCardForeground(note.colorIndex, MaterialTheme.colorScheme.onSurface)
    val muted = noteCardMutedForeground(note.colorIndex, MaterialTheme.colorScheme.onSurfaceVariant)
    val stats = remember(note.content) { MarkdownLineParser.computeStats(note.content) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        ),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = note.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (note.isPinned) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = fg, modifier = Modifier.size(15.dp))
                }
            }
            if (note.content.isNotBlank()) {
                DesktopMarkdownCardPreview(
                    content = note.content,
                    textColor = fg,
                    mutedColor = muted,
                    accentColor = MaterialTheme.colorScheme.primary,
                    maxBlocks = 6,
                    onToggleChecklist = if (note.inTrash) null else onToggleChecklist
                )
            }
            if (note.tags.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    note.tags.take(4).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = fg.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = fg,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(note.date, style = MaterialTheme.typography.labelSmall, color = muted.copy(alpha = 0.78f))
                if (stats.checklistTotal > 0) {
                    Text(
                        text = "✓ ${stats.checklistDone}/${stats.checklistTotal}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorPane(
    note: Note?,
    title: String,
    content: String,
    isPreviewMode: Boolean,
    onTogglePreviewMode: () -> Unit,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onToggleChecklist: (lineIndex: Int) -> Unit,
    onAddTag: (String) -> Unit,
    onRemoveTag: (String) -> Unit,
    onTogglePin: () -> Unit,
    onOpenColors: () -> Unit,
    onOpenDrawing: () -> Unit,
    onArchiveToggle: () -> Unit,
    onTrashOrRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (note == null) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text("Select a note or create a new one", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val bg = noteCardBackground(note.colorIndex, MaterialTheme.colorScheme.background)
    val fg = noteCardForeground(note.colorIndex, MaterialTheme.colorScheme.onBackground)
    val muted = noteCardMutedForeground(note.colorIndex, MaterialTheme.colorScheme.onSurfaceVariant)
    val stats = remember(content) { MarkdownLineParser.computeStats(content) }
    var newTagInput by remember { mutableStateOf("") }

    Column(modifier = modifier.background(bg).padding(20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = isPreviewMode,
                    onClick = { if (!isPreviewMode) onTogglePreviewMode() },
                    label = { Text("Preview") },
                    leadingIcon = { Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = !isPreviewMode,
                    onClick = { if (isPreviewMode) onTogglePreviewMode() },
                    label = { Text("Edit") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!note.inTrash) {
                    IconButton(onClick = onTogglePin) {
                        Icon(Icons.Rounded.PushPin, contentDescription = "Pin", tint = if (note.isPinned) MaterialTheme.colorScheme.primary else fg)
                    }
                    IconButton(onClick = onOpenColors) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Note color", tint = fg)
                    }
                    IconButton(onClick = onArchiveToggle) {
                        Icon(if (note.inArchive) Icons.Rounded.Unarchive else Icons.Rounded.Archive, contentDescription = "Archive", tint = fg)
                    }
                    IconButton(onClick = onTrashOrRestore) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Move to trash", tint = fg)
                    }
                } else {
                    IconButton(onClick = onTrashOrRestore) {
                        Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "Restore", tint = fg)
                    }
                    IconButton(onClick = onDeleteForever) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete permanently", tint = DangerRed)
                    }
                }
            }
        }

        if (!note.inTrash) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(fg.copy(alpha = 0.06f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ToolbarFormatButton(Icons.Rounded.CheckBox, "Checklist", fg) {
                    onContentChange(MarkdownLineParser.appendLineSnippet(content, "- [ ] "))
                }
                ToolbarFormatButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "Bullet", fg) {
                    onContentChange(MarkdownLineParser.appendLineSnippet(content, "- "))
                }
                ToolbarFormatButton(Icons.Rounded.FormatListNumbered, "Numbered", fg) {
                    onContentChange(MarkdownLineParser.appendLineSnippet(content, "1. "))
                }
                ToolbarFormatButton(Icons.Rounded.Brush, "Drawing", fg) {
                    onOpenDrawing()
                }
                ToolbarFormatButton(Icons.Rounded.Title, "Heading", fg) {
                    onContentChange(MarkdownLineParser.appendLineSnippet(content, "## "))
                }
                ToolbarFormatButton(Icons.Rounded.FormatBold, "Bold", fg) {
                    onContentChange("$content**bold**")
                }
                ToolbarFormatButton(Icons.Rounded.FormatItalic, "Italic", fg) {
                    onContentChange("$content*italic*")
                }
                ToolbarFormatButton(Icons.Rounded.FormatQuote, "Quote", fg) {
                    onContentChange(MarkdownLineParser.appendLineSnippet(content, "> "))
                }
                ToolbarFormatButton(Icons.Rounded.Code, "Code", fg) {
                    onContentChange("$content`code`")
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            if (title.isEmpty()) {
                Text("Title", style = MaterialTheme.typography.headlineMedium, color = muted.copy(alpha = 0.65f))
            }
            BasicTextField(
                value = title,
                onValueChange = onTitleChange,
                readOnly = note.inTrash,
                textStyle = MaterialTheme.typography.headlineMedium.copy(color = fg, lineHeight = 34.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(14.dp))

        if (isPreviewMode) {
            DesktopMarkdownEditorPreview(
                content = content,
                textColor = fg,
                mutedColor = muted,
                accentColor = MaterialTheme.colorScheme.primary,
                onToggleChecklist = onToggleChecklist,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else {
            val editScroll = rememberScrollState()
            Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(editScroll)) {
                if (content.isEmpty()) {
                    Text(
                        text = "Write Markdown, checklists (- [ ] task), bullets (- item), headings (# Title)...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = muted.copy(alpha = 0.6f)
                    )
                }
                BasicTextField(
                    value = content,
                    onValueChange = onContentChange,
                    readOnly = note.inTrash,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = fg, lineHeight = 25.sp),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = fg.copy(alpha = 0.12f))
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            note.tags.forEach { tag ->
                Surface(
                    shape = CircleShape,
                    color = fg.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("#$tag", style = MaterialTheme.typography.labelSmall, color = fg)
                        if (!note.inTrash) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove tag",
                                tint = fg.copy(alpha = 0.75f),
                                modifier = Modifier.size(13.dp).clickable { onRemoveTag(tag) }
                            )
                        }
                    }
                }
            }
            if (!note.inTrash) {
                Surface(
                    shape = CircleShape,
                    color = fg.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(82.dp)) {
                            if (newTagInput.isEmpty()) {
                                Text("+ Add tag", style = MaterialTheme.typography.labelSmall, color = muted)
                            }
                            BasicTextField(
                                value = newTagInput,
                                onValueChange = { newTagInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelSmall.copy(color = fg),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (newTagInput.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add tag",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp).clickable {
                                    onAddTag(newTagInput.trim())
                                    newTagInput = ""
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (note.inTrash) "In Trash • ${note.date}" else "Saved • ${note.date}",
                style = MaterialTheme.typography.labelSmall,
                color = muted
            )
            val checklistInfo = if (stats.checklistTotal > 0) " • ✓ ${stats.checklistDone}/${stats.checklistTotal}" else ""
            Text(
                text = "${stats.words} words • ${stats.characters} chars • ${stats.readingMinutes} min read$checklistInfo",
                style = MaterialTheme.typography.labelSmall,
                color = muted
            )
        }
    }
}

@Composable
private fun ToolbarFormatButton(
    icon: ImageVector,
    description: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun EmptyNotesState(section: DesktopSection, query: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
            Text(
                text = when {
                    query.isNotBlank() -> "No notes match \"$query\""
                    section == DesktopSection.ARCHIVE -> "No archived notes"
                    section == DesktopSection.TRASH -> "Trash is empty"
                    else -> "No notes yet"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
