package com.deepanjanxyz.notepad.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.TextRange
import com.deepanjanxyz.notepad.domain.model.NoteSegment
import com.deepanjanxyz.notepad.domain.model.RichInlineKind
import com.deepanjanxyz.notepad.domain.model.RichInlineSpan
import com.deepanjanxyz.notepad.domain.model.RichLinkSpan
import com.deepanjanxyz.notepad.domain.model.RichTextDocument
import com.deepanjanxyz.notepad.ui.feature_editor.model.EditorFormat
import kotlinx.coroutines.sync.Mutex

/**
 * The note editor's state, held outside the composable.
 *
 * Every field is a Compose state object, so a section that reads it still
 * recomposes when it changes. Keeping the state here lets the editor screen be
 * split into smaller composables without threading two dozen parameters
 * through each of them.
 */
@Stable
internal class NoteEditorState(noteId: Long) {
    val bodyViewportWidthDp = mutableStateOf<Float?>(null)
    val bodyViewportHeightDp = mutableStateOf<Float?>(null)
    val isExportingPdf = mutableStateOf(false)
    val currentNoteId = mutableLongStateOf(noteId)
    val title = mutableStateOf("")
    val richDoc = mutableStateOf(RichTextDocument())
    val activeTypingKinds = mutableStateOf(emptySet<RichInlineKind>())
    val lastPlainSelection = mutableStateOf(TextRange.Zero)
    val drawingPart = mutableStateOf("")
    val colorIndex = mutableIntStateOf(0)
    val tags = mutableStateOf(listOf<String>())
    val isPinned = mutableStateOf(false)
    val inArchive = mutableStateOf(false)
    val reminderTime = mutableStateOf<Long?>(null)
    val editedAtMillis = mutableLongStateOf(0L)
    val isDeleting = mutableStateOf(false)
    val showReminderDialog = mutableStateOf(false)
    val showColorPicker = mutableStateOf(false)
    val showLabelsSheet = mutableStateOf(false)
    val showAddSheet = mutableStateOf(false)
    val showMoreSheet = mutableStateOf(false)
    val showFormattingBar = mutableStateOf(false)
    val showFindBar = mutableStateOf(false)
    val findQuery = mutableStateOf("")
    val activeMatchIndex = mutableIntStateOf(0)
    val isLoaded = mutableStateOf(false)
    val editorFormat = mutableStateOf(EditorFormat.PlainText)
    val segments = mutableStateOf(listOf<NoteSegment>())
    val segmentInlineSpans = mutableStateOf<List<List<RichInlineSpan>>>(emptyList())
    val segmentLinkSpans = mutableStateOf<List<List<RichLinkSpan>>>(emptyList())
    val newItemText = mutableStateOf("")
    val newItemSpans = mutableStateOf<List<RichInlineSpan>>(emptyList())
    val newItemLinkSpans = mutableStateOf<List<RichLinkSpan>>(emptyList())
    val focusedSegmentIndex = mutableStateOf<Int?>(null)
    val focusedSegmentSelection = mutableStateOf(TextRange.Zero)
    val linkDialogState = mutableStateOf<EditorLinkDialogState?>(null)
    val lastSavedSnapshot = mutableStateOf<String?>(null)
}

/**
 * Keeps the note the editor is working on across a configuration change or process
 * death. Without it the editor comes back as a brand-new note, and the next autosave
 * inserts a second row for content that is already stored.
 */
private val NoteEditorStateSaver = listSaver<NoteEditorState, Long>(
    save = { listOf(it.currentNoteId.longValue) },
    restore = { NoteEditorState(it.first()) }
)

/** One holder per editor screen; it survives recomposition and is kept across recreation. */
@Composable
internal fun rememberNoteEditorState(noteId: Long, sessionId: Long = 0L): NoteEditorState =
    rememberSaveable(noteId, sessionId, saver = NoteEditorStateSaver) { NoteEditorState(noteId) }

/**
 * Serialises saves for the whole process.
 *
 * A per-composition lock cannot order a save that is still in flight when the
 * activity is recreated, so the lock lives here: a restored editor waits for that
 * save before it reads the note, and cannot write stale content over it.
 */
internal object NoteSaveGate {
    val mutex = Mutex()
}
