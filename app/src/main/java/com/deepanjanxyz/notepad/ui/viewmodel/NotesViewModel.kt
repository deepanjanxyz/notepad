package com.deepanjanxyz.notepad.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deepanjanxyz.notepad.NotepadApplication
import com.deepanjanxyz.notepad.backup.DownloadsBackup
import com.deepanjanxyz.notepad.backup.EncryptedBackupWriter
import com.deepanjanxyz.notepad.backup.MarkdownCopy
import com.deepanjanxyz.notepad.domain.model.AppSettings
import com.deepanjanxyz.notepad.domain.model.DrawingSerializer
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.model.ThemeMode
import com.deepanjanxyz.notepad.domain.usecase.label.LabelUseCases
import com.deepanjanxyz.notepad.domain.usecase.note.NoteUseCases
import com.deepanjanxyz.notepad.domain.usecase.note.SavedNote
import com.deepanjanxyz.notepad.domain.usecase.settings.SettingsUseCases
import com.deepanjanxyz.notepad.ui.feature_drawing.model.DrawingToolPrefs
import com.deepanjanxyz.notepad.worker.NoteReminderScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

// How long the view model waits after a change before it saves, in milliseconds.
private const val AUTO_SAVE_DELAY_MS = 600L


sealed interface Screen {
    data object Home : Screen
    data class Editor(
        val noteId: Long = 0L,
        val returnTo: Screen = Home,
        val startInChecklist: Boolean = false,
        val startWithVoice: Boolean = false,
        val sessionId: Long = 0L
    ) : Screen
    data class Drawing(val noteId: Long = 0L, val returnTo: Screen = Home) : Screen
    data object Archive : Screen
    data object Trash : Screen
    data object Settings : Screen
    data object EliteMemoApi : Screen
}

/** Sort orders offered for the home note list. */
enum class NoteSortOption(val label: String) {
    LAST_MODIFIED("Last modified"),
    DATE_CREATED("Date created"),
    TITLE_ASC("Title A\u2013Z"),
    TITLE_DESC("Title Z\u2013A"),
    COLOR("Color"),
    CUSTOM("Custom")
}

/** Result of an import: how many notes were added and how many were skipped as duplicates. */
data class ImportOutcome(val imported: Int, val skipped: Int)

/**
 * Outcome of the most recent automatic backup. Settings shows this so it can
 * report what actually happened instead of claiming a save that never ran.
 */
data class AutoBackupStatus(
    val location: String,
    val lastModified: Long?,
    val error: String? = null
)

data class NotesUiState(
    val currentScreen: Screen = Screen.Home,
    val isSelectionMode: Boolean = false,
    val selectedNoteIds: Set<Long> = emptySet(),
    val isLocked: Boolean = false,
    val lockEnabled: Boolean = false,
    val themeMode: String = ThemeMode.SYSTEM,
    val isGridLayout: Boolean = true,
    val searchQuery: String = "",
    val selectedColorFilter: Int? = null,
    val selectedTagFilter: String? = null,
    val showEditLabelsDialog: Boolean = false,
    val sortOption: NoteSortOption = NoteSortOption.LAST_MODIFIED,
    val autoBackup: Boolean = false,
    val labelAppearanceEnabled: Boolean = false,
    val mixedChecklistEnabled: Boolean = false
)

/**
 * The app's one view model. Every screen reads its state and calls back into it, so
 * its functions are the app's verbs.
 *
 * Kept as one class: these functions share the same repositories, the same
 * dispatcher and the same state, and the screens read that state as one object.
 */
class NotesViewModel(application: Application) : AndroidViewModel(application) {

    private val noteUseCases: NoteUseCases = (application as NotepadApplication).container.noteUseCases
    private val labelUseCases: LabelUseCases = (application as NotepadApplication).container.labelUseCases
    private val settingsUseCases: SettingsUseCases = (application as NotepadApplication).container.settingsUseCases

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private companion object {
        const val TAG = "NotesViewModel"
    }

    /**
     * Mirrors the persisted settings into the UI state. The lock flag is applied
     * only on the first emission so that unlocking during a session is not undone
     * by later settings changes (e.g. switching the theme).
     */
    private fun observeSettings() {
        viewModelScope.launch {
            var isFirstEmission = true
            settingsUseCases.getSettings().collect { settings ->
                // A settings emission can describe an older write while a newer order is pending.
                if (pendingNoteOrderSave == null) applyPersistedNoteOrder(settings)
                _uiState.update { current ->
                    current.copy(
                        themeMode = settings.themeMode,
                        isGridLayout = settings.isGridLayout,
                        lockEnabled = settings.lockEnabled,
                        autoBackup = settings.autoBackup,
                        labelAppearanceEnabled = settings.labelAppearanceEnabled,
                        mixedChecklistEnabled = settings.mixedChecklistEnabled,
                        isLocked = if (isFirstEmission) settings.lockEnabled else current.isLocked
                    )
                }
                backupWriter.followSetting(settings.autoBackup)
                isFirstEmission = false
            }
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedColorFilter = MutableStateFlow<Int?>(null)
    val selectedColorFilter: StateFlow<Int?> = _selectedColorFilter.asStateFlow()

    private val _selectedTagFilter = MutableStateFlow<String?>(null)
    val selectedTagFilter: StateFlow<String?> = _selectedTagFilter.asStateFlow()

    private val _sortOption = MutableStateFlow(NoteSortOption.LAST_MODIFIED)
    private val _customOrder = MutableStateFlow<List<Long>>(emptyList())
    private var pendingNoteOrderSave: Any? = null
    private val noteOrderWriteMutex = Mutex()

    // Ids of the notes most recently moved to Trash or Archive, so the home
    // screen's Undo action can restore exactly that batch.
    private var lastTrashedIds: List<Long> = emptyList()
    private var lastArchivedIds: List<Long> = emptyList()

    // Archiving clears the pin, so Undo has to put it back per note, batch by batch.
    private val archivedPins = ArchivedPinMemory()

    // One-shot result of the most recent import, surfaced to the Settings screen.
    private val _importOutcome = MutableStateFlow<ImportOutcome?>(null)
    val importOutcome: StateFlow<ImportOutcome?> = _importOutcome.asStateFlow()

    // Room DB Labels Stream - starts completely clean
    val roomLabels: StateFlow<List<String>> = labelUseCases.getLabels()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val roomLabelDetails: StateFlow<List<Label>> = labelUseCases.getLabelDetails()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    private val backupLabels: StateFlow<List<Label>> = labelUseCases.getLabelDetails()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    // All active notes stream (not trash, not archive)
    val rawActiveNotes: StateFlow<List<Note>> = noteUseCases.getNotes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Archive notes stream
    val archiveNotes: StateFlow<List<Note>> = noteUseCases.getArchiveNotes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // All trash notes stream
    val trashNotes: StateFlow<List<Note>> = noteUseCases.getTrashNotes()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Filtered active notes combining query, color tag, user-defined tag, and
    // the selected sort order.
    val filteredNotes: StateFlow<List<Note>> = combine(
        rawActiveNotes,
        _searchQuery,
        _selectedColorFilter,
        _selectedTagFilter,
        combine(_sortOption, _customOrder) { sort, order -> sort to order }
    ) { allNotes, query, colorFilter, tagFilter, (sortOption, customOrder) ->
        val filtered = noteUseCases.filterNotes(
            notes = allNotes,
            query = query,
            colorFilter = colorFilter,
            tagFilter = tagFilter
        )
        sortNotes(filtered, sortOption, customOrder)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // All unique tags combining Room DB labels and note tags
    val allTags: StateFlow<List<String>> = combine(rawActiveNotes, roomLabels) { notes, labels ->
        val tagsFromNotes = notes.flatMap { it.tags }
        (labels + tagsFromNotes)
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allLabelDetails: StateFlow<List<Label>> = combine(allTags, roomLabelDetails) { names, details ->
        val detailsByName = details.associateBy { it.name.lowercase() }
        names.distinctBy { it.lowercase() }
            .map { name -> detailsByName[name.lowercase()] ?: Label(name = name) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Every note the user can back up: active notes plus archived notes.
    // Trashed notes are intentionally excluded from a backup.
    val backupNotes: StateFlow<List<Note>> = combine(
        rawActiveNotes,
        archiveNotes
    ) { active, archived -> active + archived }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun onColorFilterChange(colorIndex: Int?) {
        _selectedColorFilter.value = colorIndex
        _uiState.value = _uiState.value.copy(selectedColorFilter = colorIndex)
    }

    fun onTagFilterChange(tag: String?) {
        _selectedTagFilter.value = tag
        _uiState.value = _uiState.value.copy(selectedTagFilter = tag)
    }

    fun setSortOption(option: NoteSortOption) {
        _sortOption.value = option
        _uiState.update { it.copy(sortOption = option) }
        persistNoteOrder("sortOption") {
            settingsUseCases.saveSettings.setCustomOrderAndSort(_customOrder.value, option.name)
        }
    }

    /**
     * Persists a drag-and-drop custom order and switches the active sort mode to
     * [NoteSortOption.CUSTOM]. If filters are active, hidden notes keep their
     * relative slots while [reorderedVisibleIds] updates the visible ones in place.
     */
    fun commitCustomOrder(reorderedVisibleIds: List<Long>) {
        if (reorderedVisibleIds.isEmpty()) return
        val baseline = sortNotes(rawActiveNotes.value, _sortOption.value, _customOrder.value)
        val visibleSet = reorderedVisibleIds.toHashSet()
        val replacementIter = reorderedVisibleIds.iterator()
        val mergedActiveOrder = baseline.map { note ->
            if (note.id in visibleSet && replacementIter.hasNext()) {
                replacementIter.next()
            } else {
                note.id
            }
        }.toMutableList()
        while (replacementIter.hasNext()) {
            val id = replacementIter.next()
            if (id !in mergedActiveOrder) mergedActiveOrder.add(id)
        }
        val activeSet = mergedActiveOrder.toHashSet()
        val preservedInactive = _customOrder.value.filter { it !in activeSet }
        val finalOrder = (mergedActiveOrder + preservedInactive).distinct()

        _customOrder.value = finalOrder
        _sortOption.value = NoteSortOption.CUSTOM
        _uiState.update { it.copy(sortOption = NoteSortOption.CUSTOM) }
        persistNoteOrder("customOrder") {
            settingsUseCases.saveSettings.setCustomOrderAndSort(finalOrder, NoteSortOption.CUSTOM.name)
        }
    }

    private fun applyPersistedNoteOrder(settings: AppSettings) {
        val sort = NoteSortOption.entries.firstOrNull { it.name == settings.sortOption }
            ?: NoteSortOption.LAST_MODIFIED
        _customOrder.value = settings.customOrder
        _sortOption.value = sort
        _uiState.update { it.copy(sortOption = sort) }
    }

    private fun persistNoteOrder(label: String, save: suspend () -> Unit) {
        val request = Any()
        pendingNoteOrderSave = request
        suspend fun syncPersistedOrder() {
            if (pendingNoteOrderSave !== request) return
            val settings = settingsUseCases.getSettings().first()
            // Reading settings can suspend while the user starts another save.
            if (pendingNoteOrderSave !== request) return
            pendingNoteOrderSave = null
            applyPersistedNoteOrder(settings)
        }
        persistSetting(
            label,
            onSuccess = ::syncPersistedOrder,
            onFailure = ::syncPersistedOrder
        ) {
            noteOrderWriteMutex.withLock {
                if (pendingNoteOrderSave === request) save()
            }
        }
    }

    fun toggleLayoutView() {
        val newLayout = !_uiState.value.isGridLayout
        // Update synchronously so two quick toggles don't both read the same value.
        _uiState.update { it.copy(isGridLayout = newLayout) }
        persistSetting(
            label = "layout",
            onFailure = {
                // Restore the persisted value, but only if no newer toggle has
                // superseded this optimistic one in the meantime.
                if (_uiState.value.isGridLayout == newLayout) {
                    val persisted = settingsUseCases.getSettings().first().isGridLayout
                    _uiState.update { it.copy(isGridLayout = persisted) }
                }
            }
        ) {
            settingsUseCases.saveSettings.setGridLayout(newLayout)
        }
    }

    fun setEditLabelsDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showEditLabelsDialog = visible)
    }

    fun addLabel(labelName: String) {
        val trimmed = labelName.replace("#", "").trim().take(30).trim()
        if (trimmed.isNotBlank()) {
            val exists = allTags.value.any { it.equals(trimmed, ignoreCase = true) }
            if (!exists) {
                viewModelScope.launch {
                    labelUseCases.addLabel(trimmed)
                }
            }
        }
    }

    fun addLabel(labelName: String, color: Long?, description: String?) {
        val clean = Label.sanitizeName(labelName)
        if (clean.isBlank()) return
        viewModelScope.launch {
            if (allTags.value.none { it.equals(clean, ignoreCase = true) }) {
                labelUseCases.addLabel(clean, color, description)
            }
        }
    }

    fun updateLabel(oldName: String, newName: String, color: Long?, description: String?) {
        val clean = if (newName == oldName) oldName else Label.sanitizeName(newName)
        if (clean.isBlank()) return
        viewModelScope.launch {
            val conflicts = allTags.value.any {
                it.equals(clean, ignoreCase = true) && !it.equals(oldName, ignoreCase = true)
            }
            if (!conflicts) {
                labelUseCases.updateLabel(oldName, clean, color, description)
            }
        }
    }

    fun renameLabel(oldName: String, newName: String) {
        val trimmed = newName.replace("#", "").trim().take(30).trim()
        if (trimmed.isNotBlank() && !trimmed.equals(oldName, ignoreCase = true)) {
            val exists = allTags.value.any { it.equals(trimmed, ignoreCase = true) }
            if (!exists) {
                viewModelScope.launch {
                    labelUseCases.renameLabel(oldName, trimmed)
                }
            }
        }
    }

    fun deleteLabel(labelName: String) {
        viewModelScope.launch {
            labelUseCases.deleteLabel(labelName)
            if (_uiState.value.selectedTagFilter.equals(labelName, ignoreCase = true)) {
                onTagFilterChange(null)
            }
        }
    }

    /**
     * Opens the note [noteId] on the screen its content calls for: a drawing opens
     * on the drawing canvas, and everything else in the editor.
     *
     * Called for a reminder notification and for a note shortcut widget, neither of
     * which knows what kind of note it points at.
     */
    fun openNoteById(noteId: Long) {
        // A newer tap wins: the older lookup is cancelled so it cannot navigate
        // after the newer one has already opened its note.
        openNoteJob?.cancel()
        openNoteJob = viewModelScope.launch {
            val note = noteUseCases.getNoteById(noteId) ?: return@launch
            val target = if (DrawingSerializer.isDrawing(note.content)) {
                Screen.Drawing(note.id)
            } else {
                Screen.Editor(note.id)
            }
            navigateTo(target)
        }
    }

    private var editorSessionSeq = 0L

    /** A fresh editor session so a new note does not reuse the previous editor's state. */
    fun nextEditorSession(): Long = ++editorSessionSeq

    private var openNoteJob: Job? = null

    fun navigateTo(screen: Screen) {
        // Any other navigation wins over a lookup still running: the note it was
        // about to open must not replace the screen the user has just chosen.
        openNoteJob?.cancel()
        openNoteJob = null
        _uiState.value = _uiState.value.copy(
            currentScreen = screen,
            isSelectionMode = false,
            selectedNoteIds = emptySet()
        )
    }

    fun unlockApp() {
        _uiState.value = _uiState.value.copy(isLocked = false)
    }

    fun setLockEnabled(enabled: Boolean) {
        // Reflect the change only once it is persisted, so a failed write is never
        // reported to the user as saved.
        persistSetting(
            label = "lock",
            onSuccess = { _uiState.update { it.copy(lockEnabled = enabled, isLocked = enabled) } }
        ) {
            settingsUseCases.saveSettings.setLockEnabled(enabled)
        }
    }

    fun setTheme(theme: String) {
        persistSetting("theme") { settingsUseCases.saveSettings.setThemeMode(theme) }
    }

    /**
     * Persists a settings change, logging (instead of crashing on) a failed write.
     * [onSuccess] runs only after the value has been durably stored, and
     * [onFailure] runs after a write that could not be persisted.
     */
    private fun persistSetting(
        label: String,
        onSuccess: suspend () -> Unit = {},
        onFailure: suspend () -> Unit = {},
        block: suspend () -> Unit
    ) {
        viewModelScope.launch {
            try {
                block()
                onSuccess()
            } catch (e: IOException) {
                Log.w(TAG, "Failed to persist $label setting", e)
                onFailure()
            }
        }
    }

    // --- Backup ---------------------------------------------------------------

    /**
     * The Markdown copy of the notes: writing it and reading it back.
     *
     * The file work, its messages and the outcome it reports all live in the
     * backup package, so this class only hands it the notes and the place to
     * add them, and Settings asks it directly for what it needs.
     */
    val markdownCopy = MarkdownCopy(getApplication(), viewModelScope, ::importNotesNow)

    /** Manual only: nothing outside the Settings action calls it. */
    val encryptedBackup = EncryptedBackupWriter(
        context = getApplication(),
        scope = viewModelScope,
        currentNotes = {
            (noteUseCases.getNotes().first() + noteUseCases.getArchiveNotes().first())
                .distinctBy { it.id }
        },
        currentLabels = { labelUseCases.getLabelDetails().first() }
    )

    /**
     * The JSON backup: the automatic write and the manual one.
     *
     * The file work and its messages live in [BackupWriter], so this class hands it
     * the notes and the place to put them back and nothing else.
     */
    val backupWriter = BackupWriter(
        context = getApplication(),
        scope = viewModelScope,
        backupNotes = backupNotes,
        backupLabels = backupLabels,
        currentNotes = {
            (noteUseCases.getNotes().first() + noteUseCases.getArchiveNotes().first())
                .distinctBy { it.id }
        },
        currentLabels = { labelUseCases.getLabelDetails().first() },
        importBackup = ::importBackupNow
    )

    val autoBackupStatus: StateFlow<AutoBackupStatus?> = backupWriter.status

    // Started last, once every property it reaches for exists. Settings arrive as a
    // flow that emits at once, so starting this at the top of the class let the
    // first emission run before [backupWriter] was built, and the app crashed on
    // launch with a null writer.
    init {
        observeSettings()
    }

    /**
     * Turns automatic backup on or off. The switch is reflected only once the
     * choice is persisted, mirroring the other settings.
     */
    fun setAutoBackup(enabled: Boolean) {
        persistSetting(
            label = "auto backup",
            onSuccess = { _uiState.update { it.copy(autoBackup = enabled) } }
        ) {
            settingsUseCases.saveSettings.setAutoBackup(enabled)
        }
    }

    fun setLabelAppearanceEnabled(enabled: Boolean) {
        persistSetting(
            label = "label appearance",
            onSuccess = { _uiState.update { it.copy(labelAppearanceEnabled = enabled) } }
        ) {
            settingsUseCases.saveSettings.setLabelAppearanceEnabled(enabled)
        }
    }

    fun setMixedChecklistEnabled(enabled: Boolean) {
        persistSetting(
            label = "mixed checklist",
            onSuccess = { _uiState.update { it.copy(mixedChecklistEnabled = enabled) } }
        ) {
            settingsUseCases.saveSettings.setMixedChecklistEnabled(enabled)
        }
    }

    /** Writes a backup to Downloads now, used by the manual "Back up now" action. */
    fun backUp(name: String = DownloadsBackup.FILE_NAME) {
        backupWriter.backUp(name)
    }

    fun toggleSelection(noteId: Long) {
        val current = _uiState.value.selectedNoteIds.toMutableSet()
        if (current.contains(noteId)) {
            current.remove(noteId)
        } else {
            current.add(noteId)
        }
        _uiState.value = _uiState.value.copy(
            selectedNoteIds = current,
            isSelectionMode = current.isNotEmpty()
        )
    }

    fun clearSelection() {
        _uiState.value = _uiState.value.copy(
            selectedNoteIds = emptySet(),
            isSelectionMode = false
        )
    }

    fun selectAll(noteList: List<Note> = filteredNotes.value) {
        val allIds = noteList.map { it.id }.toSet()
        _uiState.value = _uiState.value.copy(
            selectedNoteIds = allIds,
            isSelectionMode = allIds.isNotEmpty()
        )
    }

    fun togglePin(noteId: Long, currentPinned: Boolean) {
        viewModelScope.launch {
            noteUseCases.togglePin(noteId, !currentPinned)
        }
    }

    fun togglePinForSelected() {
        val selectedIds = _uiState.value.selectedNoteIds.toList()
        if (selectedIds.isEmpty()) return

        val active = rawActiveNotes.value
        val selectedNotes = active.filter { selectedIds.contains(it.id) }
        val shouldPin = selectedNotes.any { !it.isPinned }

        viewModelScope.launch {
            selectedIds.forEach { id ->
                noteUseCases.togglePin(id, shouldPin)
            }
            clearSelection()
        }
    }

    fun setNotesColor(noteIds: List<Long>, colorIndex: Int) {
        val ids = noteIds.distinct()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            noteUseCases.bulkUpdate.setColor(ids, colorIndex)
        }
    }

    fun setTagForNotes(noteIds: List<Long>, tag: String, enabled: Boolean) {
        val ids = noteIds.distinct()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            noteUseCases.bulkUpdate.setTag(ids, tag, enabled)
        }
    }

    /** Creates and applies [tag] sequentially in one coroutine so label registration cannot duplicate rows. */
    fun createAndApplyTag(noteIds: List<Long>, tag: String) {
        val clean = tag.replace("#", "").trim().take(30).trim()
        if (clean.isEmpty()) return
        val ids = noteIds.distinct()
        viewModelScope.launch {
            if (ids.isEmpty()) {
                if (allTags.value.none { it.equals(clean, ignoreCase = true) }) {
                    labelUseCases.addLabel(clean)
                }
            } else {
                noteUseCases.bulkUpdate.setTag(ids, clean, enabled = true)
            }
        }
    }

    // Move to Trash (Recycler)
    fun moveToTrash(noteId: Long) {
        if (noteId <= 0L) return
        lastTrashedIds = listOf(noteId)
        viewModelScope.launch {
            noteUseCases.trashNote(noteId)
            NoteReminderScheduler.cancelReminder(getApplication(), noteId)
        }
    }

    fun moveSelectedToTrash() {
        moveSelectedToTrash(_uiState.value.selectedNoteIds.toList())
    }

    fun moveSelectedToTrash(selectedIds: List<Long>) {
        val idsToTrash = selectedIds.distinct()
        if (idsToTrash.isEmpty()) return
        lastTrashedIds = idsToTrash
        viewModelScope.launch {
            noteUseCases.trashNote(idsToTrash)
            idsToTrash.forEach { id ->
                NoteReminderScheduler.cancelReminder(getApplication(), id)
            }
            clearSelection()
        }
    }

    /** Restores the specified [noteIds] from Trash, backing an Undo snackbar action. */
    fun undoMoveToTrash(noteIds: List<Long> = lastTrashedIds) {
        val ids = noteIds.distinct()
        if (ids.isEmpty()) return
        if (lastTrashedIds == ids) {
            lastTrashedIds = emptyList()
        }
        viewModelScope.launch {
            noteUseCases.restoreNote(ids)
        }
    }

    // Restore from Trash
    fun restoreFromTrash(noteId: Long) {
        viewModelScope.launch {
            noteUseCases.restoreNote(noteId)
        }
    }

    fun restoreSelectedTrashNotes(selectedIds: List<Long>) {
        val ids = selectedIds.distinct()
        if (ids.isEmpty()) {
            clearSelection()
            return
        }
        viewModelScope.launch {
            noteUseCases.restoreNote(ids)
            clearSelection()
        }
    }

    private fun rememberPinnedState(ids: List<Long>) {
        archivedPins.remember(rawActiveNotes.value.filter { it.id in ids }.map { it.id to it.isPinned })
    }

    /** Drops the remembered pin state once an archive's Undo is no longer offered. */
    fun forgetArchivedPins(ids: List<Long>) {
        archivedPins.forget(ids)
    }

    // Archive / Unarchive
    fun moveToArchive(noteId: Long) {
        if (noteId <= 0L) return
        lastArchivedIds = listOf(noteId)
        rememberPinnedState(lastArchivedIds)
        viewModelScope.launch {
            noteUseCases.archiveNote.moveToArchive(noteId)
        }
    }

    fun moveSelectedToArchive() {
        val ids = _uiState.value.selectedNoteIds.toList()
        if (ids.isEmpty()) return
        lastArchivedIds = ids
        rememberPinnedState(ids)
        viewModelScope.launch {
            noteUseCases.archiveNote.moveNotesToArchive(ids)
            clearSelection()
        }
    }

    /** Restores the specified [noteIds] from Archive, backing an Undo snackbar action. */
    fun undoMoveToArchive(noteIds: List<Long> = lastArchivedIds) {
        val ids = noteIds.distinct()
        if (ids.isEmpty()) return
        if (lastArchivedIds == ids) {
            lastArchivedIds = emptyList()
        }
        val pinnedToRestore = archivedPins.pinnedToRestore(ids)
        archivedPins.forget(ids)
        viewModelScope.launch {
            noteUseCases.archiveNote.restoreNotesFromArchive(ids)
            pinnedToRestore.forEach { id -> noteUseCases.togglePin(id, true) }
        }
    }

    fun restoreFromArchive(noteId: Long) {
        viewModelScope.launch {
            noteUseCases.archiveNote.restoreFromArchive(noteId)
        }
    }

    fun restoreSelectedArchiveNotes(selectedIds: List<Long>) {
        val ids = selectedIds.distinct()
        if (ids.isEmpty()) {
            clearSelection()
            return
        }
        viewModelScope.launch {
            noteUseCases.archiveNote.restoreNotesFromArchive(ids)
            clearSelection()
        }
    }

    // Permanent deletion in Trash
    fun permanentlyDelete(noteId: Long) {
        viewModelScope.launch {
            noteUseCases.permanentlyDeleteNote(noteId)
            NoteReminderScheduler.cancelReminder(getApplication(), noteId)
        }
    }

    fun permanentlyDeleteSelectedTrashNotes(selectedIds: List<Long>) {
        val ids = selectedIds.distinct()
        if (ids.isEmpty()) {
            clearSelection()
            return
        }
        viewModelScope.launch {
            noteUseCases.permanentlyDeleteNote(ids)
            ids.forEach { id ->
                NoteReminderScheduler.cancelReminder(getApplication(), id)
            }
            clearSelection()
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            noteUseCases.emptyTrash()
            clearSelection()
        }
    }

    // Note Editor actions
    suspend fun getNote(noteId: Long): Note? {
        return noteUseCases.getNoteById(noteId)
    }

    suspend fun saveNote(
        id: Long,
        title: String,
        content: String,
        colorIndex: Int,
        tags: List<String>,
        isPinned: Boolean? = null,
        inArchive: Boolean? = null,
        reminderTime: Long? = null
    ): SavedNote {
        val saved = noteUseCases.saveNote(
            id = id,
            title = title,
            content = content,
            colorIndex = colorIndex,
            tags = tags,
            isPinned = isPinned,
            inArchive = inArchive,
            reminderTime = reminderTime
        )
        val effectiveReminder = saved.reminderTime
        if (effectiveReminder != null && effectiveReminder > System.currentTimeMillis()) {
            NoteReminderScheduler.scheduleReminder(
                context = getApplication(),
                noteId = saved.id,
                triggerAtMillis = effectiveReminder
            )
        }
        return saved
    }

    /** Persists the reminder and updates its alarm before returning. */
    suspend fun setNoteReminder(noteId: Long, reminderTime: Long?) {
        noteUseCases.setNoteReminder(noteId, reminderTime)
        val context = getApplication<Application>()
        if (reminderTime != null) {
            NoteReminderScheduler.scheduleReminder(
                context = context,
                noteId = noteId,
                triggerAtMillis = reminderTime
            )
        } else {
            NoteReminderScheduler.cancelReminder(context, noteId)
        }
    }

    /**
     * Imports notes from a backup file, inserting each as a new note.
     *
     * The note's own creation date and timestamps are carried across, and any
     * reminder still in the future is scheduled, so a restored note behaves like
     * one that was never lost. A note that matches an existing one on every field
     * (including notes added by an earlier import in this same batch) is skipped,
     * so restoring the same backup twice does not duplicate.
     */
    fun importNotes(notes: List<Note>) {
        viewModelScope.launch { importNotesNow(notes) }
    }

    fun importBackup(notes: List<Note>, labels: List<Label>) {
        viewModelScope.launch { importBackupNow(notes, labels) }
    }

    private suspend fun importBackupNow(notes: List<Note>, labels: List<Label>) {
        labels.forEach { label ->
            labelUseCases.updateLabel(label.name, label.name, label.color, label.description)
        }
        importNotesNow(notes)
    }

    /** The body of [importNotes], so a caller that has to wait for it can. */
    private suspend fun importNotesNow(notes: List<Note>) {
        if (notes.isEmpty()) {
            _importOutcome.value = ImportOutcome(imported = 0, skipped = 0)
            return
        }
        val context = getApplication<Application>()
        val now = System.currentTimeMillis()
        val seen = (rawActiveNotes.value + archiveNotes.value + trashNotes.value)
            .map { noteKey(it) }
            .toMutableSet()
        var imported = 0
        var skipped = 0
        notes.forEach { note ->
            if (!seen.add(noteKey(note))) {
                skipped++
                return@forEach
            }
            // Stored through the Note overload rather than the field-by-field
            // one, so the backup's own creation date and timestamps survive
            // the restore instead of being regenerated as today.
            val newId = noteUseCases.saveNote(
                note.copy(
                    id = 0L,
                    inTrash = false,
                    createdAt = note.createdAt.takeIf { it > 0L } ?: now,
                    updatedAt = note.updatedAt.takeIf { it > 0L } ?: now
                )
            )
            // A reminder time in the database does not fire anything on its
            // own, so the alarm is scheduled for every future reminder that
            // came in with the backup.
            val trigger = note.reminderTime
            if (trigger != null && trigger > now) {
                NoteReminderScheduler.scheduleReminder(
                    context = context,
                    noteId = newId,
                    triggerAtMillis = trigger
                )
            }
            imported++
        }
        _importOutcome.value = ImportOutcome(imported = imported, skipped = skipped)
    }

    /** Consumes the one-shot import result so it is only shown once. */
    fun clearImportOutcome() {
        _importOutcome.value = null
    }

    /**
     * Identity used to decide whether an imported note is one we already hold.
     *
     * Every field that can tell two notes apart is part of the key, not just the
     * text: two notes written on the same day with the same title and body are
     * still different notes if their tags, reminder, colour or flags differ, and
     * neither should be dropped. Only a note matching on every field counts as
     * one we already have, which is what makes restoring the same backup twice a
     * no-op rather than a way to duplicate the whole list.
     */
    private fun noteKey(note: Note): String = listOf(
        note.title.trim(),
        note.content.trim(),
        note.date.trim(),
        note.colorIndex.toString(),
        note.isPinned.toString(),
        note.inArchive.toString(),
        note.reminderTime?.toString().orEmpty(),
        note.tags.map { it.trim().lowercase() }.sorted().joinToString(",")
    ).joinToString("\u0000")

    private fun sortNotes(
        notes: List<Note>,
        option: NoteSortOption,
        customOrder: List<Long> = emptyList()
    ): List<Note> {
        val comparator = when (option) {
            // Order by the real timestamps, falling back to the id only for rows
            // that predate them, so editing an old note actually moves it up.
            NoteSortOption.LAST_MODIFIED ->
                compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt }.thenByDescending { it.id }
            NoteSortOption.DATE_CREATED ->
                compareByDescending<Note> { it.isPinned }.thenBy { it.createdAt }.thenBy { it.id }
            NoteSortOption.TITLE_ASC -> compareByDescending<Note> { it.isPinned }.thenBy { it.title.lowercase() }
            NoteSortOption.TITLE_DESC ->
                compareByDescending<Note> { it.isPinned }.thenByDescending { it.title.lowercase() }
            NoteSortOption.COLOR -> compareByDescending<Note> { it.isPinned }.thenBy { it.colorIndex }
            NoteSortOption.CUSTOM -> {
                val orderIndex = customOrder.withIndex().associate { it.value to it.index }
                compareByDescending<Note> { it.isPinned }
                    .thenBy { if (it.id in orderIndex) 1 else 0 }
                    .thenBy { orderIndex[it.id] ?: Int.MAX_VALUE }
                    .thenByDescending { it.updatedAt }
                    .thenByDescending { it.id }
            }
        }
        return notes.sortedWith(comparator)
    }

    fun addCustomTag(tag: String) {
        addLabel(tag)
    }

    fun deleteCustomTag(tag: String) {
        deleteLabel(tag)
    }

    // The drawing tool colours and sizes last used. Kept here rather than in the
    // drawing screen so they survive leaving and reopening it.
    private var drawingToolPrefs: DrawingToolPrefs? = null

    fun currentDrawingToolPrefs(): DrawingToolPrefs? = drawingToolPrefs

    fun saveDrawingToolPrefs(prefs: DrawingToolPrefs) {
        drawingToolPrefs = prefs
    }
}
