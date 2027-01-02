package com.deepanjanxyz.notepad.ui.screens

import com.deepanjanxyz.notepad.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepanjanxyz.notepad.backup.DownloadsBackup
import com.deepanjanxyz.notepad.backup.MarkdownExport
import com.deepanjanxyz.notepad.backup.NotePdfExport
import com.deepanjanxyz.notepad.domain.model.ChecklistItem
import com.deepanjanxyz.notepad.domain.model.DrawingSerializer
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.model.NoteSegment
import com.deepanjanxyz.notepad.domain.model.RichBlockKind
import com.deepanjanxyz.notepad.domain.model.RichBlockSpan
import com.deepanjanxyz.notepad.domain.model.RichInlineKind
import com.deepanjanxyz.notepad.domain.model.RichInlineSpan
import com.deepanjanxyz.notepad.domain.model.RichLinkSpan
import com.deepanjanxyz.notepad.domain.model.RichTextCodec
import com.deepanjanxyz.notepad.domain.model.RichTextDocument
import com.deepanjanxyz.notepad.domain.model.containsStructuredLine
import com.deepanjanxyz.notepad.domain.model.hasNoText
import com.deepanjanxyz.notepad.domain.model.lineText
import com.deepanjanxyz.notepad.domain.model.parseNoteSegments
import com.deepanjanxyz.notepad.domain.model.renumberNumberedSegments
import com.deepanjanxyz.notepad.elitememoapi.MediaNotes
import com.deepanjanxyz.notepad.elitememoapi.adjustAudioLines
import com.deepanjanxyz.notepad.elitememoapi.cloneRecordings
import com.deepanjanxyz.notepad.elitememoapi.decodeAudioBody
import com.deepanjanxyz.notepad.elitememoapi.NoteContentBlock
import com.deepanjanxyz.notepad.ui.components.AudioNoteBlock
import com.deepanjanxyz.notepad.ui.components.AudioWaveformExtractor
import com.deepanjanxyz.notepad.ui.components.ReminderDialog
import com.deepanjanxyz.notepad.ui.components.StatefulBasicTextField
import com.deepanjanxyz.notepad.ui.components.resolveLabelChipColors
import com.deepanjanxyz.notepad.ui.feature_editor.components.ActiveLinkPill
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorAddSheet
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorBottomBar
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorColorPickerSheet
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorFindBar
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorFormattingBar
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorLabelsSheet
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorLinesContent
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorLinkDialog
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorMoreSheet
import com.deepanjanxyz.notepad.ui.feature_editor.components.EditorTopBar
import com.deepanjanxyz.notepad.ui.feature_editor.components.EmbeddedDrawingCard
import com.deepanjanxyz.notepad.ui.feature_editor.model.BlockStyle
import com.deepanjanxyz.notepad.ui.feature_editor.model.EditorFormat
import com.deepanjanxyz.notepad.ui.feature_editor.model.asSegment
import com.deepanjanxyz.notepad.ui.feature_editor.model.applyBodyOutput
import com.deepanjanxyz.notepad.ui.feature_editor.model.convertTo
import com.deepanjanxyz.notepad.ui.feature_editor.model.detectBlockStyle
import com.deepanjanxyz.notepad.ui.feature_editor.model.detectInlineFormats
import com.deepanjanxyz.notepad.ui.feature_editor.model.findMatchRanges
import com.deepanjanxyz.notepad.ui.feature_editor.model.toDomainKind
import com.deepanjanxyz.notepad.ui.theme.NoteColorOptions
import com.deepanjanxyz.notepad.ui.theme.OnBackgroundDark
import com.deepanjanxyz.notepad.ui.theme.OnPrimaryContainerDark
import com.deepanjanxyz.notepad.ui.theme.OnPrimaryDark
import com.deepanjanxyz.notepad.ui.theme.OnSurfaceVariantDark
import com.deepanjanxyz.notepad.ui.theme.PrimaryContainerDark
import com.deepanjanxyz.notepad.ui.theme.PrimaryDark
import com.deepanjanxyz.notepad.ui.theme.notePlaceholderColor
import com.deepanjanxyz.notepad.worker.NoteReminderScheduler
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// How long the editor waits after a change before it saves, in milliseconds.
private const val AUTO_SAVE_DELAY_MS = 500L

// Maximum label chips displayed in the editor bottom bar before collapsing.
private const val MAX_VISIBLE_EDITOR_LABELS = 4

// Sentinel focus index when the "add item" draft row has focus in lines mode.
private const val NEW_LINE_FOCUS_INDEX = -1

// How often the recording timer and the playback clock refresh, in milliseconds.
private const val VOICE_LEVEL_POLL_MS = 100L
private const val VOICE_START_POLL_MS = 50L
private const val LIVE_WAVEFORM_BARS = 36
private const val AUDIO_DRAG_STEP_PX = 96f

// Duration of the delete-button scale animation, in milliseconds.
private const val DELETE_ANIMATION_MS = 160

// Milliseconds in one second, for turning a player position into whole seconds.
private const val MILLIS_PER_SECOND = 1000

// How often the playback clock refreshes while a recording plays, in milliseconds.
private const val PLAYBACK_TICK_MS = 80L
private const val AUDIO_SAVE_ERROR = "Could not save audio."

internal data class EditorLinkDialogState(
    val initialText: String,
    val initialUrl: String,
    val isEditing: Boolean,
    val targetSegmentIndex: Int?,
    val selStart: Int,
    val selEnd: Int
)

private data class LineFindMatch(
    val segmentIndex: Int,
    val range: IntRange
)


/**
 * The note editor: the title, the body, the checklist, the labels, the reminder and the colour.
 *
 * `LongMethod` and `CyclomaticComplexMethod` are suppressed here rather than the
 * screen split. Its state, its callbacks and its layout are read together, and the
 * alternatives - threading a dozen parameters through new composables, or hiding the
 * flow behind them - would not make any of it simpler.
 */
@Suppress("LongMethod", "CyclomaticComplexMethod")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun NoteEditorScreen(
    noteId: Long,
    startInChecklist: Boolean,
    mixedChecklistEnabled: Boolean = false,
    startWithVoice: Boolean = false,
    sessionId: Long = 0L,
    onAudioTrimmed: () -> Unit,
    apiViewModel: com.deepanjanxyz.notepad.elitememoapi.EliteMemoApiViewModel? = null,
    availableTags: List<String>,
    labelDetails: List<Label> = emptyList(),
    onGetNote: suspend (Long) -> Note?,
    onSaveNote: suspend (Long, String, String, Int, List<String>, Boolean?, Boolean?, Long?) -> Long,
    onMoveToArchive: suspend (Long) -> Unit,
    onMoveToTrash: suspend (Long) -> Unit = {},
    onAddLabel: suspend (String) -> Unit,
    onClearReminder: suspend (Long) -> Unit,
    onOpenDrawing: (Long) -> Unit,
    onNewTextNote: () -> Unit,
    onNewDrawingNote: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = rememberNoteEditorState(noteId, sessionId)

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }
    val bodyScrollState = rememberScrollState()
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    var bodyViewportWidthDp by state.bodyViewportWidthDp
    var bodyViewportHeightDp by state.bodyViewportHeightDp
    var isExportingPdf by state.isExportingPdf
    var voicePlaying by remember { mutableStateOf(false) }
    var voiceSeconds by remember { mutableStateOf(0) }
    var voicePlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var voiceRecording by remember { mutableStateOf(false) }
    var voiceStarting by remember { mutableStateOf(false) }
    var voiceAudioRefs by remember { mutableStateOf<List<String>>(emptyList()) }
    var voiceAudioLines by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var activePlaybackRef by remember { mutableStateOf<String?>(null) }
    var playbackProgress by remember { mutableStateOf(0f) }
    var playbackDurationMs by remember { mutableStateOf(0) }
    var liveWaveformSamples by remember { mutableStateOf<List<Float>>(emptyList()) }
    var cachedWaveforms by remember { mutableStateOf<Map<String, List<Float>>>(emptyMap()) }
    var draggingAudioRef by remember { mutableStateOf<String?>(null) }
    var dragAccumulatedY by remember { mutableStateOf(0f) }
    var trimAudioRef by remember { mutableStateOf<String?>(null) }
    var trimDurationMs by remember { mutableStateOf(0L) }
    var trimRange by remember { mutableStateOf(0f..1f) }
    var trimBusy by remember { mutableStateOf(false) }
    var permissionRetryNonce by remember { mutableStateOf(0) }
    var voiceInterruptReason by remember { mutableStateOf<String?>(null) }
    val voicePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        voiceStarting = false
        coroutineScope.launch {
            val payload = result.data?.getStringExtra("payload")
            val startError = apiViewModel?.startAudioError(payload)
            if (result.resultCode == android.app.Activity.RESULT_OK &&
                apiViewModel?.startAudioRecordingSucceeded(payload) == true
            ) {
                liveWaveformSamples = emptyList()
                voiceRecording = true
                voiceSeconds = 0
            } else if (startError != null) {
                snackbarHostState.showSnackbar(startError)
            } else if (result.resultCode == android.app.Activity.RESULT_OK &&
                apiViewModel?.permissionGranted(payload) == true
            ) {
                val retry = apiViewModel.startAudio()
                if (retry == null) {
                    liveWaveformSamples = emptyList()
                    voiceRecording = true
                    voiceSeconds = 0
                } else {
                    snackbarHostState.showSnackbar(retry)
                }
            } else if (apiViewModel?.permissionPermanentlyDenied(payload) == true) {
                val action = snackbarHostState.showSnackbar(
                    message = "Microphone permission is disabled. Open Settings to allow it.",
                    actionLabel = "Settings",
                    withDismissAction = true
                )
                if (action == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:com.deepanjanxyz.notepad.core")
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                    }
                }
            } else {
                val action = snackbarHostState.showSnackbar(
                    message = "The microphone permission is needed to record.",
                    actionLabel = "Allow",
                    withDismissAction = true
                )
                if (action == androidx.compose.material3.SnackbarResult.ActionPerformed && apiViewModel != null) {
                    permissionRetryNonce++
                }
            }
        }
    }
    LaunchedEffect(permissionRetryNonce) {
        if (permissionRetryNonce > 0 && apiViewModel != null) {
            try {
                voicePermissionLauncher.launch(apiViewModel.startAudioActivityIntent())
            } catch (_: Exception) {
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            voicePlayer?.release()
            voicePlayer = null
        }
    }

    var currentNoteId by state.currentNoteId
    var title by state.title
    var richDoc by state.richDoc
    var activeTypingKinds by state.activeTypingKinds
    val bodyTextFieldState = rememberTextFieldState(initialText = "")
    var lastPlainSelection by state.lastPlainSelection
    var drawingPart by state.drawingPart
    var colorIndex by state.colorIndex
    var tags by state.tags
    var isPinned by state.isPinned
    var inArchive by state.inArchive
    var reminderTime by state.reminderTime
    var editedAtMillis by state.editedAtMillis
    var isDeleting by state.isDeleting
    var showReminderDialog by state.showReminderDialog
    var showColorPicker by state.showColorPicker
    var showLabelsSheet by state.showLabelsSheet
    var showAddSheet by state.showAddSheet
    var showMoreSheet by state.showMoreSheet
    var showFormattingBar by state.showFormattingBar
    var isTitleFocused by remember { mutableStateOf(false) }
    var showFindBar by state.showFindBar
    var findQuery by state.findQuery
    var activeMatchIndex by state.activeMatchIndex
    var isLoaded by state.isLoaded
    var editorFormat by state.editorFormat
    var segments by state.segments
    var segmentInlineSpans by state.segmentInlineSpans
    var segmentLinkSpans by state.segmentLinkSpans
    val newItemState = rememberTextFieldState()
    var newItemText by state.newItemText
    var newItemSpans by state.newItemSpans
    var newItemLinkSpans by state.newItemLinkSpans
    var focusedSegmentIndex by state.focusedSegmentIndex
    var focusedSegmentSelection by state.focusedSegmentSelection
    var linkDialogState by state.linkDialogState
    var lastSavedSnapshot by state.lastSavedSnapshot
    val saveMutex = NoteSaveGate.mutex

    fun beginVoiceRecording() {
        if (voiceRecording || voiceStarting) return
        val api = apiViewModel
        if (api == null) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Elite Memo Pro API is not available.")
            }
            return
        }
        voiceStarting = true
        try {
            voicePermissionLauncher.launch(api.startAudioActivityIntent())
        } catch (_: Exception) {
            voiceStarting = false
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Open Elite Memo Pro API once to grant microphone permission.")
            }
        }
    }

    LaunchedEffect(noteId) {
        // After a configuration change the route still says 0 for a note that was
        // created in this session, so fall back to the id the editor already saved.
        val loadId = if (noteId > 0L) noteId else currentNoteId
        if (loadId > 0L) {
            // Wait for a save from the previous composition to commit first.
            val existing = saveMutex.withLock { onGetNote(loadId) }
            if (existing != null) {
                title = existing.title
                colorIndex = existing.colorIndex
                tags = existing.tags
                isPinned = existing.isPinned
                inArchive = existing.inArchive
                reminderTime = existing.reminderTime
                editedAtMillis = existing.updatedAt

                val rawContent = existing.content
                val rawTextPart = if (DrawingSerializer.isDrawing(rawContent)) {
                    drawingPart = DrawingSerializer.extractDrawingPart(rawContent)
                    DrawingSerializer.extractTextPart(rawContent)
                } else {
                    drawingPart = ""
                    rawContent
                }

                val parsedBlocks = MediaNotes.parseBlocks(rawTextPart)
                val loadedRefs = mutableListOf<String>()
                val loadedLines = mutableMapOf<String, Int>()
                var lineCursor = 0
                for (block in parsedBlocks) {
                    when (block) {
                        is NoteContentBlock.TextBlock -> {
                            lineCursor += block.text.count { it == '\n' } + 1
                        }
                        is NoteContentBlock.AudioBlock -> {
                            loadedRefs.add(block.reference)
                            loadedLines[block.reference] = lineCursor
                        }
                    }
                }
                voiceAudioRefs = loadedRefs
                voiceAudioLines = loadedLines
                val decoded = decodeAudioBody(rawTextPart)
                richDoc = decoded

                if (decoded.text.containsStructuredLine()) {
                    editorFormat = EditorFormat.of(decoded.text)
                    segments = parseNoteSegments(decoded.text)
                    segmentInlineSpans = RichTextCodec.extractSegmentInlineSpans(decoded)
                    segmentLinkSpans = RichTextCodec.extractSegmentLinkSpans(decoded)
                } else {
                    bodyTextFieldState.setTextAndPlaceCursorAtEnd(decoded.text)
                    lastPlainSelection = bodyTextFieldState.selection
                    activeTypingKinds = RichTextCodec.inlineKindsAtCursor(decoded, decoded.text.length)
                }
            }
        } else if (startInChecklist) {
            // A note started from the checklist card opens already in checklist mode,
            // so the first line typed is an item rather than plain text.
            editorFormat = EditorFormat.Checklist
        }
        isLoaded = true
    }

    LaunchedEffect(isLoaded, startWithVoice) {
        if (isLoaded && startWithVoice) beginVoiceRecording()
    }

    LaunchedEffect(voiceRecording) {
        if (!voiceRecording) return@LaunchedEffect
        val startedAt = System.currentTimeMillis()
        while (voiceRecording) {
            val status = apiViewModel?.audioLevelStatus()
            val elapsedMs = System.currentTimeMillis() - startedAt
            if (status != null && (!status.permissionGranted || (elapsedMs > 1_200L && !status.recording))) {
                voiceInterruptReason = if (!status.permissionGranted) "permission" else if (!status.connected) "disconnected" else "stopped"
                break
            }
            val rawLevel = status?.level ?: 0
            val normalized = when {
                rawLevel <= 0 -> 0.06f
                rawLevel <= 100 -> (rawLevel / 100f).coerceIn(0.06f, 1f)
                else -> (rawLevel / 32767f).coerceIn(0.06f, 1f)
            }
            liveWaveformSamples = (liveWaveformSamples + normalized).takeLast(LIVE_WAVEFORM_BARS)
            voiceSeconds = (elapsedMs / MILLIS_PER_SECOND).toInt()
            kotlinx.coroutines.delay(VOICE_LEVEL_POLL_MS)
        }
    }

    LaunchedEffect(voiceAudioRefs) {
        for (ref in voiceAudioRefs) {
            if (cachedWaveforms.containsKey(ref)) continue
            val samples = withContext(Dispatchers.IO) {
                val sidecar = MediaNotes.loadPeaks(context, ref)
                if (sidecar.isNotEmpty()) {
                    sidecar
                } else {
                    val file = MediaNotes.fileFor(context, ref)
                    if (file != null) AudioWaveformExtractor.extractBars(file) else emptyList()
                }
            }
            if (samples.isNotEmpty()) {
                cachedWaveforms = cachedWaveforms + (ref to samples)
            }
        }
    }

    fun syncPlainBody() {
        val liveText = bodyTextFieldState.text.toString()
        if (liveText == richDoc.text) return
        val selection = bodyTextFieldState.selection
        voiceAudioLines = adjustAudioLines(voiceAudioLines, richDoc.text, liveText, selection.end)
        richDoc = RichTextCodec.adjustForTextEdit(richDoc, liveText, selection.end, activeTypingKinds)
        lastPlainSelection = selection
    }

    LaunchedEffect(bodyTextFieldState) {
        snapshotFlow { bodyTextFieldState.text.toString() to bodyTextFieldState.selection }
            .collect {
                if (isLoaded && !editorFormat.isLinesMode) {
                    syncPlainBody()
                    val selection = bodyTextFieldState.selection
                    if (selection != lastPlainSelection) {
                        activeTypingKinds = RichTextCodec.inlineKindsCoveringSelection(
                            richDoc, selection.start, selection.end
                        )
                        lastPlainSelection = selection
                    }
                }
            }
    }

    /** Keeps the note's text, lines, and inline formatting spans in step. */
    fun updateSegmentsWithSpans(
        newSegments: List<NoteSegment>,
        newSpans: List<List<RichInlineSpan>>,
        newLinks: List<List<RichLinkSpan>> = segmentLinkSpans,
        blockSpans: List<RichBlockSpan> = richDoc.blockSpans,
        preserveAudioLines: Boolean = false
    ) {
        segments = newSegments
        segmentInlineSpans = newSpans
        segmentLinkSpans = newLinks
        val updated = RichTextCodec.assembleFromSegments(newSegments, newSpans, blockSpans, newLinks)
        if (!preserveAudioLines) {
            voiceAudioLines = adjustAudioLines(voiceAudioLines, richDoc.text, updated.text)
        }
        richDoc = updated
    }

    /** Removes one line, leaving the lines and spans around it in place. */
    fun deleteSegment(index: Int) {
        if (index !in segments.indices) return
        val updatedSegments = segments.toMutableList().apply { removeAt(index) }
        val updatedSpans = segmentInlineSpans.toMutableList().apply {
            if (index in indices) removeAt(index)
        }
        val updatedLinks = segmentLinkSpans.toMutableList().apply {
            if (index in indices) removeAt(index)
        }
        focusedSegmentIndex = when (val currentFocus = focusedSegmentIndex) {
            null -> null
            index -> null
            else -> if (currentFocus > index) currentFocus - 1 else currentFocus
        }
        val updatedBlocks = richDoc.blockSpans.mapNotNull { span ->
            when {
                span.lineIndex == index -> null
                span.lineIndex > index -> span.copy(lineIndex = span.lineIndex - 1)
                else -> span
            }
        }
        updateSegmentsWithSpans(
            renumberNumberedSegments(updatedSegments), updatedSpans, updatedLinks, updatedBlocks
        )
    }

    /** Removes only the list marker on [index], preserving exact text, spans, and links (zero data loss). */
    fun convertSegmentToPlainText(index: Int) {
        val current = segments.getOrNull(index) ?: return
        if (current is NoteSegment.Text) return
        val updatedSegments = segments.toMutableList().apply { this[index] = NoteSegment.Text(current.lineText()) }
        val renumbered = renumberNumberedSegments(updatedSegments)
        val hasAnyListLine = renumbered.any {
            it is NoteSegment.Task || it is NoteSegment.Bullet || it is NoteSegment.Numbered
        }
        if (!hasAnyListLine && mixedChecklistEnabled) {
            val plainDoc = RichTextCodec.assembleFromSegments(
                renumbered,
                segmentInlineSpans,
                richDoc.blockSpans,
                segmentLinkSpans
            )
            bodyTextFieldState.setTextAndPlaceCursorAtEnd(plainDoc.text)
            lastPlainSelection = bodyTextFieldState.selection
            activeTypingKinds = RichTextCodec.inlineKindsAtCursor(plainDoc, plainDoc.text.length)
            richDoc = plainDoc
            segments = renumbered
            editorFormat = EditorFormat.PlainText
        } else {
            updateSegmentsWithSpans(renumbered, segmentInlineSpans, segmentLinkSpans)
        }
    }

    /** Flips one task and keeps checked tasks grouped at the bottom of their list without deleting them. */
    fun toggleTask(index: Int) {
        val task = segments.getOrNull(index) as? NoteSegment.Task ?: return
        val toggled = task.copy(item = task.item.copy(isChecked = !task.item.isChecked))
        val updatedSegments = segments.toMutableList().apply { this[index] = toggled }
        if (mixedChecklistEnabled) {
            updateSegmentsWithSpans(updatedSegments, segmentInlineSpans, segmentLinkSpans)
            return
        }
        val updatedSpans = segmentInlineSpans.toMutableList()
        val updatedLinks = segmentLinkSpans.toMutableList()
        while (updatedSpans.size < updatedSegments.size) updatedSpans.add(emptyList())
        while (updatedLinks.size < updatedSegments.size) updatedLinks.add(emptyList())

        val sortedSegs = mutableListOf<NoteSegment>()
        val sortedSpans = mutableListOf<List<RichInlineSpan>>()
        val sortedLinks = mutableListOf<List<RichLinkSpan>>()
        var i = 0
        while (i < updatedSegments.size) {
            if (updatedSegments[i] is NoteSegment.Task) {
                val unchecked = mutableListOf<Int>()
                val checked = mutableListOf<Int>()
                while (i < updatedSegments.size && updatedSegments[i] is NoteSegment.Task) {
                    val t = updatedSegments[i] as NoteSegment.Task
                    if (t.item.isChecked) checked.add(i) else unchecked.add(i)
                    i++
                }
                for (k in unchecked) {
                    sortedSegs.add(updatedSegments[k])
                    sortedSpans.add(updatedSpans[k])
                    sortedLinks.add(updatedLinks[k])
                }
                for (k in checked) {
                    sortedSegs.add(updatedSegments[k])
                    sortedSpans.add(updatedSpans[k])
                    sortedLinks.add(updatedLinks[k])
                }
            } else {
                sortedSegs.add(updatedSegments[i])
                sortedSpans.add(updatedSpans[i])
                sortedLinks.add(updatedLinks[i])
                i++
            }
        }
        updateSegmentsWithSpans(sortedSegs, sortedSpans, sortedLinks)
    }

    /** Rewrites the words of one line, updating only that line's inline spans. */
    fun setSegmentText(index: Int, newText: String, cursorOffset: Int) {
        val segment = segments.getOrNull(index) ?: return
        val oldText = segment.lineText()
        if (oldText == newText) return
        val currentSpans = segmentInlineSpans.getOrNull(index).orEmpty()
        val adjustedSpans = RichTextCodec.adjustLocalSpansForEdit(
            oldSpans = currentSpans,
            oldText = oldText,
            newText = newText,
            cursorAfterEdit = cursorOffset,
            activeTypingKinds = activeTypingKinds
        )
        val currentLinks = segmentLinkSpans.getOrNull(index).orEmpty()
        val adjustedLinks = RichTextCodec.adjustLocalLinkSpansForEdit(
            oldLinks = currentLinks,
            oldText = oldText,
            newText = newText,
            cursorAfterEdit = cursorOffset
        )
        val rewritten = when (segment) {
            is NoteSegment.Task -> segment.copy(item = segment.item.copy(text = newText))
            is NoteSegment.Bullet -> segment.copy(text = newText)
            is NoteSegment.Numbered -> segment.copy(text = newText)
            is NoteSegment.Text -> segment.copy(text = newText)
        }
        val nextSegments = segments.toMutableList().apply { this[index] = rewritten }
        val nextSpansList = segmentInlineSpans.toMutableList().apply {
            while (size <= index) add(emptyList())
            this[index] = adjustedSpans
        }
        val nextLinksList = segmentLinkSpans.toMutableList().apply {
            while (size <= index) add(emptyList())
            this[index] = adjustedLinks
        }
        updateSegmentsWithSpans(nextSegments, nextSpansList, nextLinksList)
    }

    /** Adds a line below [index], keeping existing lines and their spans intact. */
    fun splitSegment(index: Int) {
        val current = segments.getOrNull(index) ?: return
        if (current.hasNoText()) {
            if (mixedChecklistEnabled && current !is NoteSegment.Text) {
                val updated = segments.toMutableList().apply { this[index] = NoteSegment.Text("") }
                updateSegmentsWithSpans(renumberNumberedSegments(updated), segmentInlineSpans, segmentLinkSpans)
            } else {
                deleteSegment(index)
            }
            return
        }
        val inserted = when (current) {
            is NoteSegment.Task -> NoteSegment.Task(ChecklistItem(text = ""))
            is NoteSegment.Bullet -> NoteSegment.Bullet(text = "")
            is NoteSegment.Numbered -> current.copy(text = "")
            is NoteSegment.Text -> NoteSegment.Text("")
        }
        val updatedSegments = segments.toMutableList().apply { add(index + 1, inserted) }
        val updatedSpans = segmentInlineSpans.toMutableList().apply {
            while (size < segments.size) add(emptyList())
            add(index + 1, emptyList())
        }
        val updatedLinks = segmentLinkSpans.toMutableList().apply {
            while (size < segments.size) add(emptyList())
            add(index + 1, emptyList())
        }
        val updatedBlocks = richDoc.blockSpans.map { span ->
            if (span.lineIndex > index) span.copy(lineIndex = span.lineIndex + 1) else span
        }
        updateSegmentsWithSpans(
            renumberNumberedSegments(updatedSegments), updatedSpans, updatedLinks, updatedBlocks
        )
    }

    fun trimLeadingSpans(raw: String, spans: List<RichInlineSpan>): Pair<String, List<RichInlineSpan>> {
        val leadingTrim = raw.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) raw.length else it }
        val trimmed = raw.trim()
        val shifted = if (trimmed.isEmpty()) {
            emptyList()
        } else {
            val adjusted = spans.map {
                it.copy(start = it.start - leadingTrim, end = it.end - leadingTrim)
            }
            RichTextCodec.normalizeInlineSpans(adjusted, trimmed.length)
        }
        return trimmed to shifted
    }

    fun trimLeadingLinkSpans(raw: String, links: List<RichLinkSpan>): List<RichLinkSpan> {
        val leadingTrim = raw.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) raw.length else it }
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val adjusted = links.map {
            it.copy(start = it.start - leadingTrim, end = it.end - leadingTrim)
        }
        return RichTextCodec.normalizeLinkSpans(adjusted, trimmed.length)
    }

    fun syncNewItem() {
        val liveText = newItemState.text.toString()
        if (liveText == newItemText) return
        val cursor = newItemState.selection.end
        newItemSpans = RichTextCodec.adjustLocalSpansForEdit(
            newItemSpans, newItemText, liveText, cursor, activeTypingKinds
        )
        newItemLinkSpans = RichTextCodec.adjustLocalLinkSpansForEdit(
            newItemLinkSpans, newItemText, liveText, cursor
        )
        newItemText = liveText
    }

    fun clearNewItem() {
        newItemText = ""
        newItemSpans = emptyList()
        newItemLinkSpans = emptyList()
        newItemState.setTextAndPlaceCursorAtEnd("")
    }

    /** Appends the line typed into the add row, preserving any inline formatting on it. */
    fun addItem() {
        syncNewItem()
        val (trimmed, trimmedSpans) = trimLeadingSpans(newItemText, newItemSpans)
        if (trimmed.isBlank()) return
        val trimmedLinks = trimLeadingLinkSpans(newItemText, newItemLinkSpans)
        val appended = segments + if (mixedChecklistEnabled) NoteSegment.Text(trimmed) else editorFormat.asSegment(trimmed)
        val appendedSpans = segmentInlineSpans.toMutableList().apply {
            while (size < segments.size) add(emptyList())
            add(trimmedSpans)
        }
        val appendedLinks = segmentLinkSpans.toMutableList().apply {
            while (size < segments.size) add(emptyList())
            add(trimmedLinks)
        }
        clearNewItem()
        updateSegmentsWithSpans(renumberNumberedSegments(appended), appendedSpans, appendedLinks)
    }

    /**
     * Converts only the focused line between plain text and a list item
     * (checklist / bullet / numbered) so normal text and lists can mix freely in one note.
     */
    fun toggleCurrentLineFormat(format: EditorFormat) {
        if (!editorFormat.isLinesMode) {
            syncPlainBody()
            val fullText = richDoc.text
            val cursor = bodyTextFieldState.selection.start.coerceIn(0, fullText.length)
            val targetLineIndex = fullText.substring(0, cursor).count { it == '\n' }
            val sourceSegments = parseNoteSegments(fullText).ifEmpty { listOf(NoteSegment.Text("")) }.toMutableList()
            val sourceSpans = RichTextCodec.extractSegmentInlineSpans(richDoc).toMutableList()
            val sourceLinks = RichTextCodec.extractSegmentLinkSpans(richDoc).toMutableList()
            while (sourceSpans.size < sourceSegments.size) sourceSpans.add(emptyList())
            while (sourceLinks.size < sourceSegments.size) sourceLinks.add(emptyList())
            val idx = targetLineIndex.coerceIn(0, sourceSegments.lastIndex)
            val currentText = sourceSegments[idx].lineText()
            sourceSegments[idx] = format.asSegment(currentText)
            editorFormat = format
            updateSegmentsWithSpans(
                renumberNumberedSegments(sourceSegments),
                sourceSpans,
                sourceLinks
            )
            focusedSegmentIndex = idx
            return
        }

        val idx = focusedSegmentIndex
        if (idx == null || idx !in segments.indices) {
            editorFormat = format
            return
        }
        val current = segments[idx]
        val lineText = current.lineText()
        val targetIsSame = when (format) {
            EditorFormat.Checklist -> current is NoteSegment.Task
            EditorFormat.BulletedList -> current is NoteSegment.Bullet
            EditorFormat.NumberedList -> current is NoteSegment.Numbered
            EditorFormat.PlainText -> current is NoteSegment.Text
        }
        val replacement = if (targetIsSame) {
            NoteSegment.Text(lineText)
        } else {
            format.asSegment(lineText)
        }
        val updatedSegments = segments.toMutableList().apply { this[idx] = replacement }
        val renumbered = renumberNumberedSegments(updatedSegments)
        val hasAnyListLine = renumbered.any {
            it is NoteSegment.Task || it is NoteSegment.Bullet || it is NoteSegment.Numbered
        }
        if (!hasAnyListLine) {
            val plainDoc = RichTextCodec.assembleFromSegments(
                renumbered,
                segmentInlineSpans,
                richDoc.blockSpans,
                segmentLinkSpans
            )
            bodyTextFieldState.setTextAndPlaceCursorAtEnd(plainDoc.text)
            lastPlainSelection = bodyTextFieldState.selection
            activeTypingKinds = RichTextCodec.inlineKindsAtCursor(plainDoc, plainDoc.text.length)
            richDoc = plainDoc
            segments = renumbered
            editorFormat = EditorFormat.PlainText
        } else {
            updateSegmentsWithSpans(
                renumbered,
                segmentInlineSpans,
                segmentLinkSpans
            )
        }
    }

    /** Switches the body to [format], keeping each line's inline formatting spans. */
    fun selectFormat(format: EditorFormat) {
        if (format == editorFormat) return
        val sourceSegments: List<NoteSegment>
        val sourceSpans: List<List<RichInlineSpan>>
        val sourceLinks: List<List<RichLinkSpan>>
        if (!editorFormat.isLinesMode) {
            syncPlainBody()
            sourceSegments = parseNoteSegments(richDoc.text)
            sourceSpans = RichTextCodec.extractSegmentInlineSpans(richDoc)
            sourceLinks = RichTextCodec.extractSegmentLinkSpans(richDoc)
        } else {
            syncNewItem()
            sourceSegments = segments
            sourceSpans = segmentInlineSpans
            sourceLinks = segmentLinkSpans
        }

        val (draft, draftSpans) = trimLeadingSpans(newItemText, newItemSpans)
        val draftLinks = trimLeadingLinkSpans(newItemText, newItemLinkSpans)
        val combinedSegments: List<NoteSegment>
        val combinedSpans: List<List<RichInlineSpan>>
        val combinedLinks: List<List<RichLinkSpan>>
        if (format == EditorFormat.PlainText || draft.isNotEmpty()) clearNewItem()
        if (draft.isEmpty()) {
            combinedSegments = sourceSegments
            combinedSpans = sourceSpans
            combinedLinks = sourceLinks
        } else {
            combinedSegments = renumberNumberedSegments(sourceSegments + editorFormat.asSegment(draft))
            combinedSpans = sourceSpans.toMutableList().apply {
                while (size < sourceSegments.size) add(emptyList())
                add(draftSpans)
            }
            combinedLinks = sourceLinks.toMutableList().apply {
                while (size < sourceSegments.size) add(emptyList())
                add(draftLinks)
            }
        }

        val converted = combinedSegments.convertTo(format)
        if (format == EditorFormat.PlainText) {
            val plainDoc = RichTextCodec.assembleFromSegments(
                converted,
                combinedSpans,
                richDoc.blockSpans,
                combinedLinks
            )
            bodyTextFieldState.setTextAndPlaceCursorAtEnd(plainDoc.text)
            lastPlainSelection = bodyTextFieldState.selection
            activeTypingKinds = RichTextCodec.inlineKindsAtCursor(plainDoc, plainDoc.text.length)
            richDoc = plainDoc
            segments = converted
            segmentInlineSpans = combinedSpans
            segmentLinkSpans = combinedLinks
            focusedSegmentIndex = null
            editorFormat = format
        } else {
            editorFormat = format
            updateSegmentsWithSpans(converted, combinedSpans, combinedLinks, preserveAudioLines = true)
        }
    }

    fun getCombinedContent(textPart: String) = DrawingSerializer.combine(drawingPart, textPart)

    /** The serialized body (text plus any encoded formatting spans), add-row draft included. */
    fun effectiveContent(): String {
        val textContent = if (!editorFormat.isLinesMode) {
            syncPlainBody()
            RichTextCodec.encode(richDoc)
        } else {
            syncNewItem()
            if (newItemText.isBlank()) {
                RichTextCodec.encode(richDoc)
            } else {
                val (trimmed, trimmedSpans) = trimLeadingSpans(newItemText, newItemSpans)
                val trimmedLinks = trimLeadingLinkSpans(newItemText, newItemLinkSpans)
                val pendingSegments = renumberNumberedSegments(segments + editorFormat.asSegment(trimmed))
                val pendingSpans = segmentInlineSpans.toMutableList().apply {
                    while (size < segments.size) add(emptyList())
                    add(trimmedSpans)
                }
                val pendingLinks = segmentLinkSpans.toMutableList().apply {
                    while (size < segments.size) add(emptyList())
                    add(trimmedLinks)
                }
                RichTextCodec.encode(
                    RichTextCodec.assembleFromSegments(
                        segments = pendingSegments,
                        perSegmentSpans = pendingSpans,
                        blockSpans = richDoc.blockSpans,
                        perSegmentLinkSpans = pendingLinks
                    )
                )
            }
        }
        if (voiceAudioRefs.isEmpty()) return textContent
        val lines = if (textContent.isEmpty()) emptyList() else textContent.split('\n')
        val byLine = voiceAudioRefs.groupBy { ref ->
            (voiceAudioLines[ref] ?: lines.size).coerceIn(0, lines.size)
        }
        val blocks = mutableListOf<NoteContentBlock>()
        val textBuffer = mutableListOf<String>()
        fun flushText() {
            if (textBuffer.isNotEmpty()) {
                blocks.add(NoteContentBlock.TextBlock(textBuffer.joinToString("\n")))
                textBuffer.clear()
            }
        }
        byLine[0]?.forEach { ref -> blocks.add(NoteContentBlock.AudioBlock(ref)) }
        for (i in lines.indices) {
            textBuffer.add(lines[i])
            val afterHere = byLine[i + 1]
            if (!afterHere.isNullOrEmpty()) {
                flushText()
                afterHere.forEach { ref -> blocks.add(NoteContentBlock.AudioBlock(ref)) }
            }
        }
        flushText()
        return MediaNotes.serializeBlocks(blocks)
    }

    suspend fun stopVoiceRecording(): Boolean {
        var stopped = !voiceRecording
        if (voiceRecording) {
            val stored = apiViewModel?.stopAudio()
            val failure = when {
                stored == null || !stored.stopped ->
                    stored?.error ?: "The recording could not be stopped."
                stored.audioRef == null -> stored.error ?: "The recording could not be saved."
                else -> null
            }
            if (stored?.stopped == true) {
                voiceRecording = false
                voiceSeconds = 0
                stopped = true
                if (stored.audioRef != null) {
                    val newRef = stored.audioRef
                    val currentText = bodyTextFieldState.text.toString()
                    val cursorLine = if (!editorFormat.isLinesMode) {
                        currentText.take(bodyTextFieldState.selection.end.coerceIn(0, currentText.length))
                            .count { it == '\n' } + if (currentText.isNotEmpty()) 1 else 0
                    } else {
                        segments.size
                    }
                    voiceAudioRefs = if (voiceAudioRefs.contains(newRef)) voiceAudioRefs else voiceAudioRefs + newRef
                    voiceAudioLines = voiceAudioLines + (newRef to cursorLine)
                    liveWaveformSamples = emptyList()
                }
            }
            if (failure != null) {
                snackbarHostState.showSnackbar(failure)
            }
        }
        return stopped
    }

    LaunchedEffect(voiceInterruptReason) {
        val reason = voiceInterruptReason ?: return@LaunchedEffect
        voiceInterruptReason = null
        coroutineScope.launch {
        stopVoiceRecording()
        if (reason == "permission" || reason == "disconnected") {
            val action = snackbarHostState.showSnackbar(
                message = if (reason == "permission") {
                    "Microphone permission was removed. Recording saved so far."
                } else {
                    "Recording paused because the companion stopped. Saved so far."
                },
                actionLabel = if (reason == "permission") "Allow" else "Record",
                withDismissAction = true
            )
            if (action == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                if (reason == "permission") {
                    apiViewModel?.startAudioActivityIntent()?.let { startIntent ->
                        voicePermissionLauncher.launch(startIntent)
                    }
                } else {
                    permissionRetryNonce++
                }
            }
        }
            }
    }


    suspend fun finishVoiceBeforeLeaving(): Boolean {
        while (voiceStarting) kotlinx.coroutines.delay(VOICE_START_POLL_MS)
        return stopVoiceRecording()
    }

    fun buildSnapshotFor(
        id: Long,
        noteTitle: String,
        combinedContent: String,
        noteColorIndex: Int,
        noteTags: List<String>,
        noteIsPinned: Boolean,
        noteInArchive: Boolean,
        noteReminderTime: Long?
    ): String = listOf(
        id.toString(),
        noteTitle,
        combinedContent,
        noteColorIndex.toString(),
        noteTags.joinToString("\u0000"),
        noteIsPinned.toString(),
        noteInArchive.toString(),
        noteReminderTime?.toString().orEmpty()
    ).joinToString("\u0001")

    // Call with saveMutex held so reading editor state and writing its snapshot stay ordered.
    suspend fun saveCurrentRevision(allowEmpty: Boolean = false) {
        val latestEffective = effectiveContent()
        val latestHasContent = title.isNotBlank() || latestEffective.isNotBlank() ||
            drawingPart.isNotBlank() || tags.isNotEmpty() || reminderTime != null
        if (!latestHasContent && !allowEmpty) return

        val targetId = currentNoteId
        val noteTitle = title
        val combined = getCombinedContent(latestEffective)
        val noteColorIndex = colorIndex
        val noteTags = tags
        val noteIsPinned = isPinned
        val noteInArchive = inArchive
        val noteReminderTime = reminderTime

        val snapshot = buildSnapshotFor(
            id = targetId,
            noteTitle = noteTitle,
            combinedContent = combined,
            noteColorIndex = noteColorIndex,
            noteTags = noteTags,
            noteIsPinned = noteIsPinned,
            noteInArchive = noteInArchive,
            noteReminderTime = noteReminderTime
        )
        if (snapshot == lastSavedSnapshot) return

        val savedId = onSaveNote(
            targetId,
            noteTitle,
            combined,
            noteColorIndex,
            noteTags,
            noteIsPinned,
            noteInArchive,
            noteReminderTime
        )
        val resolvedId = if (targetId <= 0L && savedId > 0L) {
            currentNoteId = savedId
            savedId
        } else {
            targetId
        }
        editedAtMillis = System.currentTimeMillis()
        lastSavedSnapshot = buildSnapshotFor(
            id = resolvedId,
            noteTitle = noteTitle,
            combinedContent = combined,
            noteColorIndex = noteColorIndex,
            noteTags = noteTags,
            noteIsPinned = noteIsPinned,
            noteInArchive = noteInArchive,
            noteReminderTime = noteReminderTime
        )
    }

    fun launchSerializedSave(allowEmpty: Boolean = false) {
        if (isDeleting || !isLoaded) return

        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                saveMutex.withLock {
                    if (!isDeleting) saveCurrentRevision(allowEmpty && currentNoteId > 0L)
                }
            }
        }
    }

    fun clearReminder() {
        reminderTime = null
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                saveMutex.withLock {
                    val idToClear = currentNoteId
                    if (idToClear > 0L) {
                        onClearReminder(idToClear)
                        lastSavedSnapshot = null
                    }
                }
            }
        }
    }

    // Observed in a snapshot flow instead of effect keys: reading the editor state here
    // would recompose the whole screen on every keystroke.
    LaunchedEffect(Unit) {
        snapshotFlow {
            listOf(
                title, richDoc, newItemText, newItemSpans, newItemLinkSpans, drawingPart,
                colorIndex, tags, isPinned, inArchive, reminderTime, isLoaded,
                voiceAudioRefs, voiceAudioLines
            )
        }.collectLatest {
            val effectiveText = effectiveContent()
            val hasSomethingToSave = title.isNotBlank() || effectiveText.isNotBlank() ||
                drawingPart.isNotBlank() || tags.isNotEmpty() || reminderTime != null
            if (isLoaded && hasSomethingToSave && !isDeleting) {
                delay(AUTO_SAVE_DELAY_MS)
                launchSerializedSave()
            }
        }
    }

    fun forceSave() {
        launchSerializedSave()
    }

    fun leaveEditorThen(next: () -> Unit) {
        coroutineScope.launch {
            if (!finishVoiceBeforeLeaving()) return@launch
            saveMutex.withLock { saveCurrentRevision() }
            next()
        }
    }

    fun closeEditor() = leaveEditorThen(onNavigateBack)

    fun shareNote() {
        val textPart = RichTextCodec.extractPlainText(effectiveContent())
        val body = buildString {
            if (title.isNotBlank()) {
                append(title)
                append("\n\n")
            }
            if (textPart.isNotBlank()) append(textPart)
        }.trim().ifBlank { "Shared from Elite Memo Pro" }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share note"))
    }

    fun runPdfExport() {
        if (isExportingPdf) return
        isExportingPdf = true
        val noteTitle = title
        val textPart = effectiveContent()
        val viewportWidthDp = bodyViewportWidthDp
        val viewportHeightDp = bodyViewportHeightDp
        val scrollOverflow = if (imeBottomPx == 0) bodyScrollState.maxValue > 0 else null
        coroutineScope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    NotePdfExport.exportNote(
                        context = context,
                        title = noteTitle,
                        content = textPart,
                        viewportWidthDp = viewportWidthDp,
                        viewportHeightDp = viewportHeightDp,
                        isContentScrollable = scrollOverflow
                    )
                }
                snackbarHostState.showSnackbar(outcome.message)
            } finally {
                isExportingPdf = false
            }
        }
    }

    val pdfPermissionMessage = stringResource(R.string.storage_permission_export_pdf)

    val pdfPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runPdfExport()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(pdfPermissionMessage)
            }
        }
    }

    fun exportPdf() {
        val missingPermission = DownloadsBackup.needsLegacyPermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (missingPermission) {
            pdfPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            runPdfExport()
        }
    }

    fun runMarkdownExport() {
        val noteToExport = Note(
            id = currentNoteId,
            title = title,
            content = getCombinedContent(effectiveContent()),
            colorIndex = colorIndex,
            tags = tags,
            isPinned = isPinned,
            inArchive = inArchive,
            reminderTime = reminderTime
        )
        coroutineScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                MarkdownExport.exportOne(context, noteToExport)
            }
            snackbarHostState.showSnackbar(outcome.message)
        }
    }

    val markdownPermissionMessage = stringResource(R.string.storage_permission_export)

    var pendingAudioExportRef by remember { mutableStateOf<String?>(null) }
    val audioExportPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val refToExport = pendingAudioExportRef
        pendingAudioExportRef = null
        if (granted && refToExport != null) {
            val file = MediaNotes.fileFor(context, refToExport)
            if (file != null) {
                coroutineScope.launch {
                    val err = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        try {
                            com.deepanjanxyz.notepad.backup.DownloadsBackup.writeBytes(
                                context = context,
                                bytes = file.readBytes(),
                                name = file.name,
                                mimeType = MediaNotes(context).mimeTypeFor(refToExport)
                            )
                            null
                        } catch (e: java.io.IOException) {
                            e.message ?: AUDIO_SAVE_ERROR
                        } catch (e: SecurityException) {
                            e.message ?: AUDIO_SAVE_ERROR
                        } catch (e: IllegalStateException) {
                            e.message ?: AUDIO_SAVE_ERROR
                        }
                    }
                    snackbarHostState.showSnackbar(err ?: "Saved ${file.name} to EliteMemoPro folder.")
                }
            }
        } else if (!granted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(markdownPermissionMessage)
            }
        }
    }

    val markdownPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runMarkdownExport()
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(markdownPermissionMessage)
            }
        }
    }

    fun exportMarkdown() {
        val needsPermission = DownloadsBackup.needsLegacyPermission &&
            !DownloadsBackup.hasFolderAccess(context) &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            markdownPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            runMarkdownExport()
        }
    }

    BackHandler {
        closeEditor()
    }

    DisposableEffect(Unit) {
        onDispose {
            forceSave()
        }
    }

    val hasCustomColor = colorIndex in 1 until NoteColorOptions.size
    val editorBackground = if (hasCustomColor) {
        NoteColorOptions[colorIndex]
    } else {
        MaterialTheme.colorScheme.background
    }

    val accentColor = if (hasCustomColor) PrimaryDark else MaterialTheme.colorScheme.primary
    val onAccentColor = if (hasCustomColor) OnPrimaryDark else MaterialTheme.colorScheme.onPrimary
    val accentContainer = if (hasCustomColor) {
        PrimaryContainerDark
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val onAccentContainer = if (hasCustomColor) {
        OnPrimaryContainerDark
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val textPrimary = if (hasCustomColor) OnBackgroundDark else MaterialTheme.colorScheme.onBackground
    val textMuted = if (hasCustomColor) {
        OnSurfaceVariantDark
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val textPlaceholder = notePlaceholderColor(
        colorIndex = colorIndex,
        fallback = textMuted.copy(alpha = 0.65f)
    )
    val chipContainer = if (hasCustomColor) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val chipBorder = if (hasCustomColor) {
        Color.White.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val allUniqueLabels = remember(availableTags, tags) {
        (availableTags + tags)
            .map { it.replace("#", "").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val modalSheetEnabledValues = remember { setOf(SheetValue.Hidden, SheetValue.Expanded) }
    val labelsSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = modalSheetEnabledValues
    )
    val colorSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = modalSheetEnabledValues
    )
    val addSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = modalSheetEnabledValues
    )
    val moreSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = modalSheetEnabledValues
    )

    // Derived so typing in the body recomputes the ranges without recomposing the screen.
    val matchRanges by remember(editorFormat) {
        derivedStateOf {
            if (showFindBar && !editorFormat.isLinesMode) {
                findMatchRanges(richDoc.text, findQuery)
            } else {
                emptyList()
            }
        }
    }
    val lineMatches = remember(segments, newItemText, findQuery, showFindBar, editorFormat) {
        if (!showFindBar || findQuery.isBlank() || !editorFormat.isLinesMode) {
            emptyList()
        } else {
            buildList {
                segments.forEachIndexed { idx, segment ->
                    findMatchRanges(segment.lineText(), findQuery).forEach { range ->
                        add(LineFindMatch(segmentIndex = idx, range = range))
                    }
                }
                if (newItemText.isNotBlank()) {
                    findMatchRanges(newItemText, findQuery).forEach { range ->
                        add(LineFindMatch(segmentIndex = NEW_LINE_FOCUS_INDEX, range = range))
                    }
                }
            }
        }
    }
    val matchCount = if (editorFormat.isLinesMode) lineMatches.size else matchRanges.size
    LaunchedEffect(matchCount) {
        activeMatchIndex = if (matchCount == 0) {
            0
        } else {
            activeMatchIndex.coerceIn(0, matchCount - 1)
        }
    }
    var activeMatchJumpToken by remember { mutableIntStateOf(0) }
    val activeLineMatch = if (editorFormat.isLinesMode) lineMatches.getOrNull(activeMatchIndex) else null
    val findHighlightColor = accentContainer
    val findActiveColor = accentColor.copy(alpha = 0.45f)
    val currentAccentColor by rememberUpdatedState(accentColor)
    val currentFindHighlightColor by rememberUpdatedState(findHighlightColor)
    val currentFindActiveColor by rememberUpdatedState(findActiveColor)
    // Keep one OutputTransformation instance so BasicTextField does not recreate
    // TransformedTextFieldState and reset the IME session on every keystroke.
    val bodyIsEmpty by remember { derivedStateOf { richDoc.text.isEmpty() } }
    val bodyOutputTransformation = remember(state) {
        OutputTransformation {
            applyBodyOutput(
                doc = state.richDoc.value,
                linkColor = currentAccentColor,
                showFindBar = state.showFindBar.value,
                findQuery = state.findQuery.value,
                activeMatchIndex = state.activeMatchIndex.intValue,
                findHighlightColor = currentFindHighlightColor,
                findActiveColor = currentFindActiveColor
            )
        }
    }

    val linkOpenErrorMessage = stringResource(R.string.link_open_error)
    fun openExternalUrl(rawUrl: String) {
        val safeUrl = RichTextCodec.sanitizeLinkUrl(rawUrl)
        if (safeUrl == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar(linkOpenErrorMessage) }
            return
        }
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!opened) {
            coroutineScope.launch { snackbarHostState.showSnackbar(linkOpenErrorMessage) }
        }
    }

    fun currentActiveLink(): RichLinkSpan? = when {
        !editorFormat.isLinesMode -> RichTextCodec.linkAt(
            richDoc,
            bodyTextFieldState.selection.start,
            bodyTextFieldState.selection.end
        )
        focusedSegmentIndex == NEW_LINE_FOCUS_INDEX -> RichTextCodec.linkAt(
            linkSpans = newItemLinkSpans,
            textLength = newItemText.length,
            selStart = focusedSegmentSelection.start,
            selEnd = focusedSegmentSelection.end
        )
        focusedSegmentIndex != null && focusedSegmentIndex in segments.indices -> {
            val idx = focusedSegmentIndex!!
            RichTextCodec.linkAt(
                linkSpans = segmentLinkSpans.getOrNull(idx).orEmpty(),
                textLength = segments[idx].lineText().length,
                selStart = focusedSegmentSelection.start,
                selEnd = focusedSegmentSelection.end
            )
        }
        else -> null
    }

    fun openLinkDialog() {
        if (!editorFormat.isLinesMode) {
            val sel = bodyTextFieldState.selection
            val s = minOf(sel.start, sel.end).coerceIn(0, richDoc.text.length)
            val e = maxOf(sel.start, sel.end).coerceIn(0, richDoc.text.length)
            val existing = RichTextCodec.linkAt(richDoc, s, e)
            val spanStart = existing?.start ?: s
            val spanEnd = existing?.end ?: e
            val initialText = if (spanStart < spanEnd) {
                richDoc.text.substring(spanStart, spanEnd)
            } else {
                ""
            }
            linkDialogState = EditorLinkDialogState(
                initialText = initialText,
                initialUrl = existing?.url.orEmpty(),
                isEditing = existing != null,
                targetSegmentIndex = null,
                selStart = spanStart,
                selEnd = spanEnd
            )
            return
        }

        val targetIdx = focusedSegmentIndex ?: NEW_LINE_FOCUS_INDEX
        if (targetIdx == NEW_LINE_FOCUS_INDEX) {
            val sel = if (focusedSegmentIndex == NEW_LINE_FOCUS_INDEX) {
                focusedSegmentSelection
            } else {
                TextRange(newItemText.length)
            }
            val s = minOf(sel.start, sel.end).coerceIn(0, newItemText.length)
            val e = maxOf(sel.start, sel.end).coerceIn(0, newItemText.length)
            val existing = RichTextCodec.linkAt(newItemLinkSpans, newItemText.length, s, e)
            val spanStart = existing?.start ?: s
            val spanEnd = existing?.end ?: e
            linkDialogState = EditorLinkDialogState(
                initialText = if (spanStart < spanEnd) newItemText.substring(spanStart, spanEnd) else "",
                initialUrl = existing?.url.orEmpty(),
                isEditing = existing != null,
                targetSegmentIndex = NEW_LINE_FOCUS_INDEX,
                selStart = spanStart,
                selEnd = spanEnd
            )
            return
        }

        val lineText = segments.getOrNull(targetIdx)?.lineText().orEmpty()
        val lineLinks = segmentLinkSpans.getOrNull(targetIdx).orEmpty()
        val s = minOf(focusedSegmentSelection.start, focusedSegmentSelection.end).coerceIn(0, lineText.length)
        val e = maxOf(focusedSegmentSelection.start, focusedSegmentSelection.end).coerceIn(0, lineText.length)
        val existing = RichTextCodec.linkAt(lineLinks, lineText.length, s, e)
        val spanStart = existing?.start ?: s
        val spanEnd = existing?.end ?: e
        linkDialogState = EditorLinkDialogState(
            initialText = if (spanStart < spanEnd) lineText.substring(spanStart, spanEnd) else "",
            initialUrl = existing?.url.orEmpty(),
            isEditing = existing != null,
            targetSegmentIndex = targetIdx,
            selStart = spanStart,
            selEnd = spanEnd
        )
    }

    fun applyLinkFromDialog(state: EditorLinkDialogState, displayText: String, safeUrl: String) {
        val segIdx = state.targetSegmentIndex
        if (segIdx == null) {
            val (updated, newCursor) = RichTextCodec.applyLink(
                doc = richDoc,
                selStart = state.selStart,
                selEnd = state.selEnd,
                rawUrl = safeUrl,
                displayText = displayText
            )
            voiceAudioLines = adjustAudioLines(voiceAudioLines, richDoc.text, updated.text, newCursor)
            richDoc = updated
            bodyTextFieldState.edit {
                if (toString() != updated.text) {
                    replace(0, length, updated.text)
                }
                selection = TextRange(newCursor.coerceIn(0, updated.text.length))
            }
            lastPlainSelection = bodyTextFieldState.selection
            return
        }

        if (segIdx == NEW_LINE_FOCUS_INDEX) {
            val itemDoc = RichTextDocument(
                text = newItemText,
                inlineSpans = newItemSpans,
                linkSpans = newItemLinkSpans
            )
            val (updated, newCursor) = RichTextCodec.applyLink(
                doc = itemDoc,
                selStart = state.selStart,
                selEnd = state.selEnd,
                rawUrl = safeUrl,
                displayText = displayText
            )
            newItemText = updated.text
            newItemState.edit {
                if (toString() != updated.text) {
                    replace(0, length, updated.text)
                }
                selection = TextRange(newCursor.coerceIn(0, updated.text.length))
            }
            newItemSpans = updated.inlineSpans
            newItemLinkSpans = updated.linkSpans
            focusedSegmentIndex = NEW_LINE_FOCUS_INDEX
            focusedSegmentSelection = TextRange(newCursor.coerceIn(0, updated.text.length))
            return
        }

        if (segIdx in segments.indices) {
            val segment = segments[segIdx]
            val itemDoc = RichTextDocument(
                text = segment.lineText(),
                inlineSpans = segmentInlineSpans.getOrNull(segIdx).orEmpty(),
                linkSpans = segmentLinkSpans.getOrNull(segIdx).orEmpty()
            )
            val (updated, newCursor) = RichTextCodec.applyLink(
                doc = itemDoc,
                selStart = state.selStart,
                selEnd = state.selEnd,
                rawUrl = safeUrl,
                displayText = displayText
            )
            val rewritten = when (segment) {
                is NoteSegment.Task -> segment.copy(item = segment.item.copy(text = updated.text))
                is NoteSegment.Bullet -> segment.copy(text = updated.text)
                is NoteSegment.Numbered -> segment.copy(text = updated.text)
                is NoteSegment.Text -> segment.copy(text = updated.text)
            }
            val nextSegments = segments.toMutableList().apply { this[segIdx] = rewritten }
            val nextSpans = segmentInlineSpans.toMutableList().apply {
                while (size <= segIdx) add(emptyList())
                this[segIdx] = updated.inlineSpans
            }
            val nextLinks = segmentLinkSpans.toMutableList().apply {
                while (size <= segIdx) add(emptyList())
                this[segIdx] = updated.linkSpans
            }
            updateSegmentsWithSpans(nextSegments, nextSpans, nextLinks)
            focusedSegmentIndex = segIdx
            focusedSegmentSelection = TextRange(newCursor.coerceIn(0, updated.text.length))
        }
    }

    fun removeLinkAtTarget(targetSegmentIndex: Int?, selStart: Int, selEnd: Int) {
        if (targetSegmentIndex == null) {
            richDoc = RichTextCodec.removeLink(richDoc, selStart, selEnd)
            return
        }
        if (targetSegmentIndex == NEW_LINE_FOCUS_INDEX) {
            newItemLinkSpans = RichTextCodec.removeLink(
                RichTextDocument(text = newItemText, linkSpans = newItemLinkSpans),
                selStart,
                selEnd
            ).linkSpans
            return
        }
        if (targetSegmentIndex in segments.indices) {
            val lineText = segments[targetSegmentIndex].lineText()
            val existingLinks = segmentLinkSpans.getOrNull(targetSegmentIndex).orEmpty()
            val updatedLinks = RichTextCodec.removeLink(
                RichTextDocument(text = lineText, linkSpans = existingLinks),
                selStart,
                selEnd
            ).linkSpans
            val nextLinks = segmentLinkSpans.toMutableList().apply {
                while (size <= targetSegmentIndex) add(emptyList())
                this[targetSegmentIndex] = updatedLinks
            }
            updateSegmentsWithSpans(segments, segmentInlineSpans, nextLinks)
        }
    }

    fun removeCurrentActiveLink(targetSegmentIndex: Int?, link: RichLinkSpan) {
        removeLinkAtTarget(targetSegmentIndex, link.start, link.end)
    }

    fun toggleInlineFormatting(kind: RichInlineKind) {
        if (!editorFormat.isLinesMode) {
            val sel = bodyTextFieldState.selection
            if (sel.collapsed) {
                activeTypingKinds = if (kind in activeTypingKinds) {
                    activeTypingKinds - kind
                } else {
                    activeTypingKinds + kind
                }
            } else {
                val updated = RichTextCodec.toggleInlineSpan(richDoc, sel.start, sel.end, kind)
                richDoc = updated
                activeTypingKinds = RichTextCodec.inlineKindsCoveringSelection(updated, sel.start, sel.end)
            }
            return
        }

        val targetIdx = focusedSegmentIndex
        val sel = focusedSegmentSelection
        if (targetIdx == NEW_LINE_FOCUS_INDEX) {
            if (sel.collapsed) {
                activeTypingKinds = if (kind in activeTypingKinds) {
                    activeTypingKinds - kind
                } else {
                    activeTypingKinds + kind
                }
            } else {
                val updatedSpans = RichTextCodec.toggleInlineSpan(
                    RichTextDocument(newItemText, newItemSpans),
                    sel.start,
                    sel.end,
                    kind
                ).inlineSpans
                newItemSpans = updatedSpans
                activeTypingKinds = RichTextCodec.inlineKindsCoveringSelection(
                    RichTextDocument(newItemText, updatedSpans),
                    sel.start,
                    sel.end
                )
            }
            return
        }

        if (targetIdx != null && targetIdx in segments.indices) {
            if (sel.collapsed) {
                activeTypingKinds = if (kind in activeTypingKinds) {
                    activeTypingKinds - kind
                } else {
                    activeTypingKinds + kind
                }
            } else {
                val lineText = segments[targetIdx].lineText()
                val existing = segmentInlineSpans.getOrNull(targetIdx).orEmpty()
                val updatedLineSpans = RichTextCodec.toggleInlineSpan(
                    RichTextDocument(lineText, existing),
                    sel.start,
                    sel.end,
                    kind
                ).inlineSpans
                val nextList = segmentInlineSpans.toMutableList().apply {
                    while (size <= targetIdx) add(emptyList())
                    this[targetIdx] = updatedLineSpans
                }
                updateSegmentsWithSpans(segments, nextList)
                activeTypingKinds = RichTextCodec.inlineKindsCoveringSelection(
                    RichTextDocument(lineText, updatedLineSpans),
                    sel.start,
                    sel.end
                )
            }
            return
        }

        activeTypingKinds = if (kind in activeTypingKinds) {
            activeTypingKinds - kind
        } else {
            activeTypingKinds + kind
        }
    }

    fun clearEditorFormatting() {
        activeTypingKinds = emptySet()
        if (!editorFormat.isLinesMode) {
            val sel = bodyTextFieldState.selection
            richDoc = RichTextCodec.clearFormatting(richDoc, sel.start, sel.end)
            return
        }
        val targetIdx = focusedSegmentIndex
        val sel = focusedSegmentSelection
        if (targetIdx == NEW_LINE_FOCUS_INDEX) {
            val clearedDoc = RichTextCodec.clearFormatting(
                RichTextDocument(
                    text = newItemText,
                    inlineSpans = newItemSpans,
                    linkSpans = newItemLinkSpans
                ),
                sel.start,
                sel.end
            )
            newItemSpans = clearedDoc.inlineSpans
            newItemLinkSpans = clearedDoc.linkSpans
        } else if (targetIdx != null && targetIdx in segments.indices) {
            val lineText = segments[targetIdx].lineText()
            val existing = segmentInlineSpans.getOrNull(targetIdx).orEmpty()
            val existingLinks = segmentLinkSpans.getOrNull(targetIdx).orEmpty()
            val clearedDoc = RichTextCodec.clearFormatting(
                RichTextDocument(
                    text = lineText,
                    inlineSpans = existing,
                    linkSpans = existingLinks
                ),
                sel.start,
                sel.end
            )
            val nextList = segmentInlineSpans.toMutableList().apply {
                while (size <= targetIdx) add(emptyList())
                this[targetIdx] = clearedDoc.inlineSpans
            }
            val nextLinks = segmentLinkSpans.toMutableList().apply {
                while (size <= targetIdx) add(emptyList())
                this[targetIdx] = clearedDoc.linkSpans
            }
            val nextBlocks = richDoc.blockSpans.filterNot { it.lineIndex == targetIdx }
            updateSegmentsWithSpans(segments, nextList, nextLinks, nextBlocks)
        }
    }

    fun selectEditorBlockStyle(style: BlockStyle) {
        if (!editorFormat.isLinesMode) {
            richDoc = RichTextCodec.applyBlockKind(
                richDoc,
                bodyTextFieldState.selection.start,
                style.toDomainKind()
            )
            return
        }
        if (style == BlockStyle.Normal) return
        val targetLine = when {
            focusedSegmentIndex == NEW_LINE_FOCUS_INDEX && newItemText.trim().isNotEmpty() -> segments.size
            focusedSegmentIndex != null && focusedSegmentIndex in segments.indices -> focusedSegmentIndex!!
            else -> 0
        }
        selectFormat(EditorFormat.PlainText)
        val lines = richDoc.text.split("\n")
        var lineOffset = 0
        for (i in 0 until minOf(targetLine, lines.size)) {
            lineOffset += lines[i].length + 1
        }
        val lineEnd = (lineOffset + (lines.getOrNull(targetLine)?.length ?: 0)).coerceIn(0, richDoc.text.length)
        richDoc = RichTextCodec.applyBlockKind(
            richDoc,
            lineOffset.coerceIn(0, richDoc.text.length),
            style.toDomainKind()
        )
        bodyTextFieldState.edit {
            selection = TextRange(lineEnd)
        }
        lastPlainSelection = bodyTextFieldState.selection
    }

    val plainBodyBringIntoView = remember { BringIntoViewRequester() }
    var plainBodyLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var plainMatchToReveal by remember { mutableStateOf<IntRange?>(null) }

    LaunchedEffect(activeMatchJumpToken, plainMatchToReveal, editorFormat) {
        val range = plainMatchToReveal ?: return@LaunchedEffect
        if (editorFormat.isLinesMode) return@LaunchedEffect
        val text = bodyTextFieldState.text.toString()
        if (range.first !in text.indices) return@LaunchedEffect
        val layout = snapshotFlow { plainBodyLayout }
            .first { it?.layoutInput?.text?.text == text } ?: return@LaunchedEffect
        plainBodyBringIntoView.bringIntoView(layout.getCursorRect(range.first))
        plainMatchToReveal = null
    }

    fun revealPlainMatch(range: IntRange?) {
        plainMatchToReveal = range
        if (range != null) {
            bodyTextFieldState.edit {
                selection = TextRange(
                    range.first.coerceIn(0, length),
                    (range.last + 1).coerceIn(0, length)
                )
            }
        }
    }

    fun jumpToMatch(index: Int) {
        val count = if (editorFormat.isLinesMode) lineMatches.size else matchRanges.size
        if (index !in 0 until count) return
        activeMatchIndex = index
        activeMatchJumpToken++
        if (!editorFormat.isLinesMode) revealPlainMatch(matchRanges[index])
    }

    val copiedMessage = stringResource(R.string.editor_note_copied)
    fun makeCopy() {
        val combined = getCombinedContent(effectiveContent())
        val references = voiceAudioRefs
        coroutineScope.launch {
            val clonedContent = withContext(Dispatchers.IO) {
                cloneRecordings(context, combined, references)
            }
            if (clonedContent == null) {
                snackbarHostState.showSnackbar(AUDIO_SAVE_ERROR)
                return@launch
            }
            val copyId = onSaveNote(0L, title, clonedContent, colorIndex, tags, false, false, null)
            if (copyId > 0L) snackbarHostState.showSnackbar(copiedMessage)
        }
    }

    val editorDeleteAlpha by animateFloatAsState(
        targetValue = if (isDeleting) 0f else 1f,
        animationSpec = tween(durationMillis = DELETE_ANIMATION_MS),
        label = "editor_delete_alpha"
    )
    val editorDeleteScale by animateFloatAsState(
        targetValue = if (isDeleting) 0.95f else 1f,
        animationSpec = tween(durationMillis = DELETE_ANIMATION_MS),
        label = "editor_delete_scale"
    )

    androidx.compose.runtime.LaunchedEffect(voicePlaying, activePlaybackRef) {
        while (voicePlaying) {
            val player = voicePlayer
            if (player != null) {
                val pos = runCatching { player.currentPosition }.getOrDefault(0)
                val dur = runCatching { player.duration }.getOrDefault(0)
                if (dur > 0) {
                    playbackDurationMs = dur
                    playbackProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
                voiceSeconds = pos / MILLIS_PER_SECOND
            }
            kotlinx.coroutines.delay(PLAYBACK_TICK_MS)
        }
    }

    // Editor shortcuts follow the Google Docs and Keep conventions.
    fun handleBodyCtrlShortcut(key: Key): Boolean = when (key) {
        Key.B -> {
            toggleInlineFormatting(RichInlineKind.BOLD)
            true
        }
        Key.I -> {
            toggleInlineFormatting(RichInlineKind.ITALIC)
            true
        }
        Key.U -> {
            toggleInlineFormatting(RichInlineKind.UNDERLINE)
            true
        }
        Key.K -> {
            openLinkDialog()
            true
        }
        else -> false
    }

    fun handleGlobalCtrlShortcut(key: Key): Boolean = when (key) {
        Key.F -> {
            showFindBar = true
            true
        }
        Key.S -> {
            forceSave()
            true
        }
        Key.Enter, Key.NumPadEnter -> {
            closeEditor()
            true
        }
        Key.N -> {
            leaveEditorThen(onNewTextNote)
            true
        }
        Key.D -> {
            leaveEditorThen(onNewDrawingNote)
            true
        }
        else -> false
    }

    fun handleBodyShiftShortcut(key: Key): Boolean = when (key) {
        Key.X -> {
            toggleInlineFormatting(RichInlineKind.STRIKETHROUGH)
            true
        }
        Key.K -> {
            val link = currentActiveLink()
            if (link != null) {
                removeCurrentActiveLink(focusedSegmentIndex.takeIf { editorFormat.isLinesMode }, link)
            }
            link != null
        }
        Key.Seven -> {
            selectFormat(EditorFormat.NumberedList)
            true
        }
        Key.Eight -> {
            selectFormat(EditorFormat.BulletedList)
            true
        }
        Key.Nine -> {
            selectFormat(EditorFormat.Checklist)
            true
        }
        else -> false
    }

    fun handleEditorShortcut(event: KeyEvent, inBody: Boolean): Boolean {
        val usable = event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0
        val ctrl = event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        return when {
            !usable -> false
            event.key == Key.Escape && showFindBar && !event.isCtrlPressed -> {
                showFindBar = false
                true
            }
            !ctrl -> false
            inBody && event.isShiftPressed -> handleBodyShiftShortcut(event.key)
            inBody -> handleBodyCtrlShortcut(event.key)
            !event.isShiftPressed -> handleGlobalCtrlShortcut(event.key)
            else -> false
        }
    }

    val bodyShortcutModifier = Modifier.onPreviewKeyEvent { handleEditorShortcut(it, inBody = true) }

    Scaffold(
        containerColor = editorBackground,
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding()) },
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .onPreviewKeyEvent { handleEditorShortcut(it, inBody = false) }
            .graphicsLayer {
                alpha = editorDeleteAlpha
                scaleX = editorDeleteScale
                scaleY = editorDeleteScale
            }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            EditorTopBar(
                isPinned = isPinned,
                onTogglePin = { isPinned = !isPinned },
                onArchive = {
                    inArchive = true
                    isPinned = false
                    coroutineScope.launch {
                        if (!finishVoiceBeforeLeaving()) return@launch
                        saveMutex.withLock { saveCurrentRevision() }
                        if (currentNoteId > 0L) {
                            onMoveToArchive(currentNoteId)
                        }
                        onNavigateBack()
                    }
                },
                onSaveAndClose = { closeEditor() },
                onNavigateBack = { closeEditor() },
                textPrimary = textPrimary,
                accentColor = accentColor,
                accentContainer = accentContainer
            )

            AnimatedVisibility(visible = showFindBar) {
                EditorFindBar(
                    query = findQuery,
                    matchCount = matchCount,
                    activeMatchIndex = activeMatchIndex,
                    hasCustomNoteColor = hasCustomColor,
                    textPrimary = textPrimary,
                    textMuted = textMuted,
                    accentColor = accentColor,
                    onQueryChange = {
                        findQuery = it
                        activeMatchIndex = 0
                        activeMatchJumpToken++
                        if (!editorFormat.isLinesMode) {
                            syncPlainBody()
                            revealPlainMatch(findMatchRanges(richDoc.text, it).firstOrNull())
                        }
                    },
                    onPreviousMatch = {
                        if (matchCount > 0) {
                            val prev = if (activeMatchIndex <= 0) {
                                matchCount - 1
                            } else {
                                activeMatchIndex - 1
                            }
                            jumpToMatch(prev)
                        }
                    },
                    onNextMatch = {
                        if (matchCount > 0) {
                            val next = (activeMatchIndex + 1) % matchCount
                            jumpToMatch(next)
                        }
                    },
                    onClose = {
                        showFindBar = false
                        findQuery = ""
                        plainMatchToReveal = null
                        activeMatchIndex = 0
                    }
                )
            }

            if (voiceStarting) {
                Text(
                    text = "Starting recording…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
            if (voiceRecording) {
                AudioNoteBlock(
                    recording = true,
                    playing = false,
                    seconds = voiceSeconds,
                    waveformSamples = liveWaveformSamples,
                    onPlayPause = { coroutineScope.launch { stopVoiceRecording() } },
                    onDeleteConfirmed = {
                        voiceRecording = false
                        liveWaveformSamples = emptyList()
                        voiceSeconds = 0
                        coroutineScope.launch { apiViewModel?.stopAudio() }
                    }
                )
            }

            fun startOrTogglePlayback(ref: String, initialSeekFraction: Float? = null) {
                val file = MediaNotes.fileFor(context, ref)
                if (file == null) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("The recording file is missing.")
                    }
                    return
                }
                if (activePlaybackRef == ref && voicePlayer != null) {
                    val player = voicePlayer!!
                    if (initialSeekFraction != null) {
                        val dur = runCatching { player.duration }.getOrDefault(playbackDurationMs)
                        if (dur > 0) {
                            val targetMs = (initialSeekFraction.coerceIn(0f, 1f) * dur).toInt()
                            try { player.seekTo(targetMs) } catch (_: Exception) {}
                            playbackDurationMs = dur
                            playbackProgress = initialSeekFraction.coerceIn(0f, 1f)
                            voiceSeconds = targetMs / MILLIS_PER_SECOND
                        }
                        return
                    }
                    if (voicePlaying) {
                        try { player.pause() } catch (_: Exception) {}
                        voicePlaying = false
                    } else {
                        try { player.start() } catch (_: Exception) {}
                        voicePlaying = true
                    }
                    return
                }
                voicePlayer?.release()
                voicePlayer = null
                voicePlaying = false
                activePlaybackRef = ref
                playbackProgress = 0f
                playbackDurationMs = 0
                voiceSeconds = 0
                val player = android.media.MediaPlayer()
                runCatching {
                    player.setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    java.io.FileInputStream(file).use { fis ->
                        player.setDataSource(fis.fd)
                    }
                    player.prepare()
                    val dur = player.duration
                    playbackDurationMs = dur
                    if (initialSeekFraction != null && dur > 0) {
                        val targetMs = (initialSeekFraction.coerceIn(0f, 1f) * dur).toInt()
                        player.seekTo(targetMs)
                        playbackProgress = initialSeekFraction.coerceIn(0f, 1f)
                        voiceSeconds = targetMs / MILLIS_PER_SECOND
                    }
                    player.setOnCompletionListener {
                        voicePlaying = false
                        playbackProgress = 0f
                        voiceSeconds = 0
                        try { player.seekTo(0) } catch (_: Exception) {}
                    }
                    player.start()
                }.onSuccess {
                    voicePlayer = player
                    voicePlaying = true
                }.onFailure { exception ->
                    android.util.Log.w(
                        "NoteEditorScreen",
                        "Could not play the recording at ${file.name}.",
                        exception
                    )
                    player.release()
                    voicePlayer = null
                    voicePlaying = false
                    activePlaybackRef = null
                    playbackProgress = 0f
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Could not play this recording.")
                    }
                }
            }

            voiceAudioRefs.forEachIndexed { index, ref ->
                androidx.compose.runtime.key(ref) {
                val isCurrent = activePlaybackRef == ref
                AudioNoteBlock(
                    recording = false,
                    playing = isCurrent && voicePlaying,
                    seconds = if (isCurrent) voiceSeconds else 0,
                    waveformSamples = cachedWaveforms[ref].orEmpty(),
                    playbackProgress = if (isCurrent) playbackProgress else 0f,
                    onPlayPause = { startOrTogglePlayback(ref) },
                    onSeek = { fraction -> startOrTogglePlayback(ref, initialSeekFraction = fraction) },
                    onLongPressDragStart = {
                        draggingAudioRef = ref
                        dragAccumulatedY = 0f
                    },
                    onLongPressDrag = { deltaY ->
                        if (draggingAudioRef != ref) return@AudioNoteBlock
                        dragAccumulatedY += deltaY
                        val currentIndex = voiceAudioRefs.indexOf(ref)
                        if (currentIndex == -1) return@AudioNoteBlock
                        if (dragAccumulatedY > AUDIO_DRAG_STEP_PX && currentIndex < voiceAudioRefs.lastIndex) {
                            val mutable = voiceAudioRefs.toMutableList()
                            val swapped = mutable[currentIndex + 1]
                            mutable[currentIndex + 1] = ref
                            mutable[currentIndex] = swapped
                            voiceAudioRefs = mutable
                            val lineA = voiceAudioLines[ref] ?: 0
                            val lineB = voiceAudioLines[swapped] ?: 0
                            voiceAudioLines = voiceAudioLines + (ref to maxOf(lineA, lineB)) + (swapped to minOf(lineA, lineB))
                            dragAccumulatedY = 0f
                        } else if (dragAccumulatedY < -AUDIO_DRAG_STEP_PX && currentIndex > 0) {
                            val mutable = voiceAudioRefs.toMutableList()
                            val swapped = mutable[currentIndex - 1]
                            mutable[currentIndex - 1] = ref
                            mutable[currentIndex] = swapped
                            voiceAudioRefs = mutable
                            val lineA = voiceAudioLines[ref] ?: 0
                            val lineB = voiceAudioLines[swapped] ?: 0
                            voiceAudioLines = voiceAudioLines + (ref to minOf(lineA, lineB)) + (swapped to maxOf(lineA, lineB))
                            dragAccumulatedY = 0f
                        }
                    },
                    onLongPressDragEnd = {
                        draggingAudioRef = null
                        dragAccumulatedY = 0f
                    },
                    onSave = {
                        val needsPermission = DownloadsBackup.needsLegacyPermission &&
                            !DownloadsBackup.hasFolderAccess(context) &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                            PackageManager.PERMISSION_GRANTED
                        val file = MediaNotes.fileFor(context, ref)
                        if (file == null) {
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Audio file not found.")
                            }
                        } else if (needsPermission) {
                            pendingAudioExportRef = ref
                            audioExportPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            coroutineScope.launch {
                                val error = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    try {
                                        com.deepanjanxyz.notepad.backup.DownloadsBackup.writeBytes(
                                            context = context,
                                            bytes = file.readBytes(),
                                            name = file.name,
                                            mimeType = MediaNotes(context).mimeTypeFor(ref)
                                        )
                                        null
                                    } catch (e: java.io.IOException) {
                                        e.message ?: AUDIO_SAVE_ERROR
                                    } catch (e: SecurityException) {
                                        e.message ?: AUDIO_SAVE_ERROR
                                    } catch (e: IllegalStateException) {
                                        e.message ?: AUDIO_SAVE_ERROR
                                    }
                                }
                                if (error == null) {
                                    snackbarHostState.showSnackbar("Saved ${file.name} to EliteMemoPro folder.")
                                } else {
                                    snackbarHostState.showSnackbar(error)
                                }
                            }
                        }
                    },
                    onTrim = {
                        val file = MediaNotes.fileFor(context, ref)
                        if (file != null) {
                            val retriever = android.media.MediaMetadataRetriever()
                            val dur = try {
                                retriever.setDataSource(file.absolutePath)
                                retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                                    ?.toLongOrNull() ?: 0L
                            } catch (_: Exception) {
                                0L
                            } finally {
                                try { retriever.release() } catch (_: Exception) {}
                            }
                            if (dur > 300L) {
                                trimDurationMs = dur
                                trimRange = 0f..1f
                                trimAudioRef = ref
                            } else {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Recording is too short to trim.")
                                }
                            }
                        }
                    },
                    onMoveUp = if (index > 0) {
                        {
                            val currentIndex = voiceAudioRefs.indexOf(ref)
                            if (currentIndex > 0) {
                                val mutable = voiceAudioRefs.toMutableList()
                                val swapped = mutable[currentIndex - 1]
                                mutable[currentIndex - 1] = ref
                                mutable[currentIndex] = swapped
                                voiceAudioRefs = mutable
                                val lineA = voiceAudioLines[ref] ?: 0
                                val lineB = voiceAudioLines[swapped] ?: 0
                                voiceAudioLines = voiceAudioLines + (ref to minOf(lineA, lineB)) + (swapped to maxOf(lineA, lineB))
                                launchSerializedSave(allowEmpty = true)
                            }
                        }
                    } else null,
                    onMoveDown = if (index < voiceAudioRefs.lastIndex) {
                        {
                            val currentIndex = voiceAudioRefs.indexOf(ref)
                            if (currentIndex in 0 until voiceAudioRefs.lastIndex) {
                                val mutable = voiceAudioRefs.toMutableList()
                                val swapped = mutable[currentIndex + 1]
                                mutable[currentIndex + 1] = ref
                                mutable[currentIndex] = swapped
                                voiceAudioRefs = mutable
                                val lineA = voiceAudioLines[ref] ?: 0
                                val lineB = voiceAudioLines[swapped] ?: 0
                                voiceAudioLines = voiceAudioLines + (ref to maxOf(lineA, lineB)) + (swapped to minOf(lineA, lineB))
                                launchSerializedSave(allowEmpty = true)
                            }
                        }
                    } else null,
                    onDeleteConfirmed = {
                        if (activePlaybackRef == ref) {
                            voicePlayer?.release()
                            voicePlayer = null
                            voicePlaying = false
                            activePlaybackRef = null
                            playbackProgress = 0f
                            voiceSeconds = 0
                        }
                        voiceAudioRefs = voiceAudioRefs.filterNot { it == ref }
                        voiceAudioLines = voiceAudioLines - ref
                        launchSerializedSave(allowEmpty = true)
                    }
                )
                            }
            }

            trimAudioRef?.let { targetRef ->
                val startMs = (trimRange.start * trimDurationMs).toLong().coerceIn(0L, trimDurationMs)
                val endMs = (trimRange.endInclusive * trimDurationMs).toLong().coerceIn(startMs, trimDurationMs)
                var previewPlaying by remember(targetRef) { mutableStateOf(false) }
                var previewPlayer by remember(targetRef) { mutableStateOf<android.media.MediaPlayer?>(null) }

                fun stopPreview() {
                    previewPlaying = false
                    try {
                        previewPlayer?.stop()
                    } catch (_: Exception) {
                    }
                    try {
                        previewPlayer?.release()
                    } catch (_: Exception) {
                    }
                    previewPlayer = null
                }

                androidx.compose.runtime.DisposableEffect(targetRef) {
                    onDispose { stopPreview() }
                }

                LaunchedEffect(previewPlaying, startMs, endMs) {
                    if (!previewPlaying) return@LaunchedEffect
                    while (previewPlaying) {
                        val player = previewPlayer ?: break
                        val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                        if (pos >= endMs) {
                            stopPreview()
                            break
                        }
                        kotlinx.coroutines.delay(50L)
                    }
                }

                val audioTrimmedMsg = stringResource(R.string.audio_trimmed)
                val audioTrimFailedMsg = stringResource(R.string.audio_trim_failed)
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = {
                        if (!trimBusy) {
                            stopPreview()
                            trimAudioRef = null
                        }
                    },
                    title = { Text(stringResource(R.string.audio_trim)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.audio_trim_selected, formatTrimMs(startMs), formatTrimMs(endMs), formatTrimMs((endMs - startMs).coerceAtLeast(0L))),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                androidx.compose.material3.IconButton(
                                    enabled = !trimBusy && endMs > startMs + 250L,
                                    onClick = {
                                        if (previewPlaying) {
                                            stopPreview()
                                        } else {
                                            val file = MediaNotes.fileFor(context, targetRef) ?: return@IconButton
                                            stopPreview()
                                            runCatching {
                                                val player = android.media.MediaPlayer().apply {
                                                    setDataSource(file.absolutePath)
                                                    prepare()
                                                    seekTo(startMs.toInt())
                                                    setOnCompletionListener { stopPreview() }
                                                    start()
                                                }
                                                previewPlayer = player
                                                previewPlaying = true
                                            }.onFailure {
                                                stopPreview()
                                            }
                                        }
                                    }
                                ) {
                                    androidx.compose.material3.Icon(
                                        imageVector = if (previewPlaying) {
                                            androidx.compose.material.icons.Icons.Filled.Pause
                                        } else {
                                            androidx.compose.material.icons.Icons.Filled.PlayArrow
                                        },
                                        contentDescription = stringResource(if (previewPlaying) R.string.audio_trim_pause_preview else R.string.audio_trim_play_selected)
                                    )
                                }
                            }
                            @Suppress("DEPRECATION")
                            androidx.compose.material3.RangeSlider(
                                value = trimRange,
                                onValueChange = { updated ->
                                    if (!trimBusy) {
                                        if (previewPlaying) stopPreview()
                                        trimRange = updated
                                    }
                                },
                                valueRange = 0f..1f,
                                enabled = !trimBusy
                            )
                        }
                    },
                    confirmButton = {
                        androidx.compose.material3.TextButton(
                            enabled = !trimBusy && endMs > startMs + 250L,
                            onClick = {
                                stopPreview()
                                val file = MediaNotes.fileFor(context, targetRef) ?: return@TextButton
                                trimBusy = true
                                coroutineScope.launch {
                                    if (activePlaybackRef == targetRef) {
                                        voicePlayer?.release()
                                        voicePlayer = null
                                        voicePlaying = false
                                        activePlaybackRef = null
                                        playbackProgress = 0f
                                        voiceSeconds = 0
                                    }
                                    val ok = com.deepanjanxyz.notepad.ui.components.AudioTrimmer.trimInPlace(
                                        source = file,
                                        startMs = startMs,
                                        endMs = endMs,
                                        totalDurationMs = trimDurationMs
                                    )
                                    trimBusy = false
                                    trimAudioRef = null
                                    if (ok) {
                                        onAudioTrimmed()
                                        val updatedPeaks = withContext(Dispatchers.IO) {
                                            val sidecar = MediaNotes.loadPeaks(context, targetRef)
                                            if (sidecar.isNotEmpty()) sidecar
                                            else AudioWaveformExtractor.extractBars(file)
                                        }
                                        if (updatedPeaks.isNotEmpty()) {
                                            cachedWaveforms = cachedWaveforms + (targetRef to updatedPeaks)
                                        } else {
                                            cachedWaveforms = cachedWaveforms - targetRef
                                        }
                                        snackbarHostState.showSnackbar(audioTrimmedMsg)
                                    } else {
                                        snackbarHostState.showSnackbar(audioTrimFailedMsg)
                                    }
                                }
                            }
                        ) {
                            Text(stringResource(if (trimBusy) R.string.audio_trimming else R.string.action_save))
                        }
                    },
                    dismissButton = {
                        androidx.compose.material3.TextButton(
                            enabled = !trimBusy,
                            onClick = { trimAudioRef = null }
                        ) {
                            Text(stringResource(R.string.labels_cancel))
                        }
                    }
                )
            }

            // MAIN CONTENT BODY
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        with(density) {
                            bodyViewportWidthDp = size.width.toDp().value
                            val measuredHeight = size.height.toDp().value
                            if (imeBottomPx == 0 || bodyViewportHeightDp == null) {
                                bodyViewportHeightDp = measuredHeight
                            } else {
                                bodyViewportHeightDp = maxOf(bodyViewportHeightDp ?: measuredHeight, measuredHeight)
                            }
                        }
                    }
                    .verticalScroll(bodyScrollState)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                // Embedded Drawing Card
                if (drawingPart.isNotBlank() && DrawingSerializer.isDrawing(drawingPart)) {
                    EmbeddedDrawingCard(
                        drawingPart = drawingPart,
                        onClick = {
                            forceSave()
                            onOpenDrawing(currentNoteId)
                        },
                        onDelete = {
                            drawingPart = ""
                            forceSave()
                        }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Active Reminder Indicator Chip
                if (reminderTime != null) {
                    val isPast = reminderTime!! < System.currentTimeMillis()
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isPast) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            accentContainer.copy(alpha = 0.75f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isPast) {
                                MaterialTheme.colorScheme.outlineVariant
                            } else {
                                accentColor.copy(alpha = 0.5f)
                            }
                        ),
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showReminderDialog = true }
                            .testTag("active_reminder_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Alarm,
                                contentDescription = null,
                                tint = if (isPast) {
                                    MaterialTheme.colorScheme.outline
                                } else {
                                    accentColor
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = NoteReminderScheduler.formatReminderDateTime(reminderTime!!),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isPast) {
                                    MaterialTheme.colorScheme.outline
                                } else {
                                    onAccentContainer
                                }
                            )
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.editor_remove_reminder),
                                tint = if (isPast) {
                                    MaterialTheme.colorScheme.outline
                                } else {
                                    onAccentContainer.copy(alpha = 0.8f)
                                },
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { clearReminder() }
                                    .testTag("remove_reminder_icon")
                            )
                        }
                    }
                }

                // Title Field
                StatefulBasicTextField(
                    value = title,
                    onValueChange = { title = it },
                    textStyle = TextStyle(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary
                    ),
                    cursorBrush = SolidColor(accentColor),
                    decorator = { innerTextField ->
                        Box {
                            if (title.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.note_title_hint),
                                    style = TextStyle(
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = textPlaceholder
                                    )
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focusState ->
                            isTitleFocused = focusState.isFocused
                            if (focusState.isFocused) {
                                showFormattingBar = false
                            }
                        }
                        .testTag("note_title_input")
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (editorFormat.isLinesMode) {
                    EditorLinesContent(
                        segments = segments,
                        segmentInlineSpans = segmentInlineSpans,
                        segmentLinkSpans = segmentLinkSpans,
                        newItemText = newItemText,
                        newItemState = newItemState,
                        newItemSpans = newItemSpans,
                        newItemLinkSpans = newItemLinkSpans,
                        newItemFormat = if (mixedChecklistEnabled) EditorFormat.PlainText else editorFormat,
                        findQuery = if (showFindBar) findQuery else "",
                        findHighlightColor = findHighlightColor,
                        findActiveColor = findActiveColor,
                        activeMatchSegmentIndex = activeLineMatch?.segmentIndex,
                        activeMatchRange = activeLineMatch?.range,
                        activeMatchJumpToken = activeMatchJumpToken,
                        newLineFocusIndex = NEW_LINE_FOCUS_INDEX,
                        onNewItemTextChange = { syncNewItem() },
                        onNewItemSelectionChange = { liveText, sel ->
                            // The selection can arrive before the edit that determines its formatting.
                            if (focusedSegmentIndex == NEW_LINE_FOCUS_INDEX) focusedSegmentSelection = sel
                            if (focusedSegmentIndex == NEW_LINE_FOCUS_INDEX && liveText == newItemText) {
                                activeTypingKinds = if (sel.collapsed) {
                                    RichTextCodec.inlineKindsAtCursor(
                                        RichTextDocument(newItemText, newItemSpans),
                                        sel.start
                                    )
                                } else {
                                    RichTextCodec.inlineKindsCoveringSelection(
                                        RichTextDocument(newItemText, newItemSpans),
                                        sel.start,
                                        sel.end
                                    )
                                }
                            }
                        },
                        onNewItemFocusChange = { sel ->
                            focusedSegmentIndex = NEW_LINE_FOCUS_INDEX
                            focusedSegmentSelection = sel
                            activeTypingKinds = if (sel.collapsed) {
                                RichTextCodec.inlineKindsAtCursor(
                                    RichTextDocument(newItemText, newItemSpans),
                                    sel.start
                                )
                            } else {
                                RichTextCodec.inlineKindsCoveringSelection(
                                    RichTextDocument(newItemText, newItemSpans),
                                    sel.start,
                                    sel.end
                                )
                            }
                        },
                        onAddItem = { addItem() },
                        onToggleTask = { index -> toggleTask(index) },
                        onSegmentTextChange = { index, text, cursorOffset ->
                            setSegmentText(index, text, cursorOffset)
                        },
                        onSegmentSelectionChange = { index, liveText, sel ->
                            val lineText = segments.getOrNull(index)?.lineText()
                            if (focusedSegmentIndex == index) focusedSegmentSelection = sel
                            if (focusedSegmentIndex == index && lineText != null && liveText == lineText) {
                                val lineSpans = segmentInlineSpans.getOrNull(index).orEmpty()
                                val lineDoc = RichTextDocument(lineText, lineSpans)
                                activeTypingKinds = if (sel.collapsed) {
                                    RichTextCodec.inlineKindsAtCursor(lineDoc, sel.start)
                                } else {
                                    RichTextCodec.inlineKindsCoveringSelection(lineDoc, sel.start, sel.end)
                                }
                            }
                        },
                        onSegmentFocusChange = { index, sel ->
                            focusedSegmentIndex = index
                            focusedSegmentSelection = sel
                            val lineText = segments.getOrNull(index)?.lineText().orEmpty()
                            val lineSpans = segmentInlineSpans.getOrNull(index).orEmpty()
                            val lineDoc = RichTextDocument(lineText, lineSpans)
                            activeTypingKinds = if (sel.collapsed) {
                                RichTextCodec.inlineKindsAtCursor(lineDoc, sel.start)
                            } else {
                                RichTextCodec.inlineKindsCoveringSelection(lineDoc, sel.start, sel.end)
                            }
                        },
                        textFieldModifier = bodyShortcutModifier,
                        onSplitSegment = { index -> splitSegment(index) },
                        onDeleteSegment = { index -> deleteSegment(index) },
                        onConvertLineToText = if (mixedChecklistEnabled) { index -> convertSegmentToPlainText(index) } else null,
                        textPrimary = textPrimary,
                        textPlaceholder = textPlaceholder,
                        textMuted = textMuted,
                        accentColor = accentColor,
                        onAccentColor = onAccentColor
                    )
                } else {
                    BasicTextField(
                        state = bodyTextFieldState,
                        outputTransformation = bodyOutputTransformation,
                        onTextLayout = { getResult -> plainBodyLayout = getResult() },
                        lineLimits = TextFieldLineLimits.MultiLine(),
                        textStyle = TextStyle(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = textPrimary,
                            lineHeight = 26.sp
                        ),
                        cursorBrush = SolidColor(accentColor),
                        decorator = { innerTextField ->
                            Box(modifier = Modifier.heightIn(min = 200.dp)) {
                                if (bodyIsEmpty) {
                                    Text(
                                        text = stringResource(R.string.editor_note_label),
                                        style = TextStyle(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Normal,
                                            color = textPlaceholder
                                        )
                                    )
                                }
                                innerTextField()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(bodyShortcutModifier)
                            .bringIntoViewRequester(plainBodyBringIntoView)
                            .testTag("note_content_input")
                    )
                }
            }

            val cleanTags = remember(tags) {
                tags.map { it.replace("#", "").trim() }.filter { it.isNotBlank() }
            }
            var showAllEditorLabels by remember(currentNoteId) { mutableStateOf(false) }
            val hasExtraLabels = cleanTags.size > MAX_VISIBLE_EDITOR_LABELS
            val visibleEditorTags = if (showAllEditorLabels || !hasExtraLabels) {
                cleanTags
            } else {
                cleanTags.take(MAX_VISIBLE_EDITOR_LABELS)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                if (cleanTags.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            visibleEditorTags.forEach { cleanTag ->
                                val labelColor = labelDetails.firstOrNull {
                                    it.name.equals(cleanTag, ignoreCase = true)
                                }?.color
                                val labelChipColors = resolveLabelChipColors(
                                    labelColor = labelColor,
                                    onColoredNote = hasCustomColor,
                                    defaultContainer = chipContainer,
                                    defaultBorder = chipBorder,
                                    defaultContent = textPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = labelChipColors.container,
                                    border = BorderStroke(1.dp, labelChipColors.border),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { showLabelsSheet = true }
                                        .testTag("editor_tag_$cleanTag")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = cleanTag,
                                            style = TextStyle(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = labelChipColors.content
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        if (hasExtraLabels) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showAllEditorLabels = !showAllEditorLabels }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("editor_see_all_labels")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (showAllEditorLabels) {
                                            R.string.labels_show_less
                                        } else {
                                            R.string.labels_see_all
                                        }
                                    ),
                                    style = TextStyle(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentColor
                                    )
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (showAllEditorLabels) {
                                        Icons.Default.ExpandLess
                                    } else {
                                        Icons.Default.ExpandMore
                                    },
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Derived so moving the cursor re-checks the link without recomposing the editor.
                val activeLink by remember { derivedStateOf { currentActiveLink() } }
                val linkSegmentIndex = focusedSegmentIndex.takeIf { editorFormat.isLinesMode }
                AnimatedVisibility(visible = activeLink != null) {
                    activeLink?.let { link ->
                        ActiveLinkPill(
                            url = link.url,
                            accentColor = accentColor,
                            textPrimary = textPrimary,
                            hasCustomNoteColor = hasCustomColor,
                            onOpen = { openExternalUrl(link.url) },
                            onEdit = { openLinkDialog() },
                            onRemove = { removeCurrentActiveLink(linkSegmentIndex, link) }
                        )
                    }
                }

                AnimatedVisibility(visible = showFormattingBar) {
                    // Derived so typing re-checks the active formats without recomposing the bar.
                    val activeBlockStyle by remember {
                        derivedStateOf {
                            if (!editorFormat.isLinesMode) {
                                detectBlockStyle(richDoc, bodyTextFieldState.selection)
                            } else {
                                BlockStyle.Normal
                            }
                        }
                    }
                    val activeInlineFormats by remember {
                        derivedStateOf {
                            when {
                                !editorFormat.isLinesMode -> detectInlineFormats(
                                    doc = richDoc,
                                    selection = bodyTextFieldState.selection,
                                    activeTypingKinds = activeTypingKinds
                                )
                                focusedSegmentIndex == NEW_LINE_FOCUS_INDEX -> detectInlineFormats(
                                    itemSpans = newItemSpans,
                                    itemLinks = newItemLinkSpans,
                                    itemTextLength = newItemText.length,
                                    selection = focusedSegmentSelection,
                                    activeTypingKinds = activeTypingKinds
                                )
                                focusedSegmentIndex != null && focusedSegmentIndex in segments.indices -> {
                                    val idx = focusedSegmentIndex!!
                                    detectInlineFormats(
                                        itemSpans = segmentInlineSpans.getOrNull(idx).orEmpty(),
                                        itemLinks = segmentLinkSpans.getOrNull(idx).orEmpty(),
                                        itemTextLength = segments[idx].lineText().length,
                                        selection = focusedSegmentSelection,
                                        activeTypingKinds = activeTypingKinds
                                    )
                                }
                                else -> detectInlineFormats(
                                    itemSpans = emptyList(),
                                    itemLinks = emptyList(),
                                    itemTextLength = 0,
                                    selection = TextRange.Zero,
                                    activeTypingKinds = activeTypingKinds
                                )
                            }
                        }
                    }
                    EditorFormattingBar(
                        blockStyle = activeBlockStyle,
                        inlineFormats = activeInlineFormats,
                        hasCustomNoteColor = hasCustomColor,
                        textPrimary = textPrimary,
                        accentContainer = accentContainer,
                        onAccentContainer = onAccentContainer,
                        onSelectBlockStyle = { style -> selectEditorBlockStyle(style) },
                        onToggleBold = { toggleInlineFormatting(RichInlineKind.BOLD) },
                        onToggleItalic = { toggleInlineFormatting(RichInlineKind.ITALIC) },
                        onToggleUnderline = { toggleInlineFormatting(RichInlineKind.UNDERLINE) },
                        onToggleStrikethrough = { toggleInlineFormatting(RichInlineKind.STRIKETHROUGH) },
                        onInsertOrEditLink = { openLinkDialog() },
                        onClearFormatting = { clearEditorFormatting() },
                        currentFormat = editorFormat,
                        showListButtons = mixedChecklistEnabled,
                        onSelectListFormat = { format -> if (mixedChecklistEnabled) toggleCurrentLineFormat(format) else selectFormat(format) },
                        onClose = { showFormattingBar = false }
                    )
                }

                EditorBottomBar(
                    hasColor = colorIndex > 0,
                    isFormattingVisible = showFormattingBar && !isTitleFocused,
                    isFormattingEnabled = !isTitleFocused,
                    hasCustomNoteColor = hasCustomColor,
                    textPrimary = textPrimary,
                    accentColor = accentColor,
                    accentContainer = accentContainer,
                    onAccentContainer = onAccentContainer,
                    onOpenAddMenu = { showAddSheet = true },
                    onOpenColorPicker = { showColorPicker = true },
                    onToggleFormatting = { showFormattingBar = !showFormattingBar },
                    onOpenMoreMenu = { showMoreSheet = true }
                )
            }
        }
    }

    if (showAddSheet) {
        EditorAddSheet(
            currentFormat = editorFormat,
            showListFormats = !mixedChecklistEnabled,
            onOpenDrawing = {
                coroutineScope.launch {
                    if (!finishVoiceBeforeLeaving()) return@launch
                    saveMutex.withLock { saveCurrentRevision() }
                    onOpenDrawing(currentNoteId)
                }
            },
            onSelectFormat = { format -> selectFormat(format) },
            onDismiss = { showAddSheet = false },
            sheetState = addSheetState
        )
    }

    if (showMoreSheet) {
        EditorMoreSheet(
            editedAtMillis = editedAtMillis,
            hasReminder = reminderTime != null,
            onOpenReminder = { showReminderDialog = true },
            onFindInNote = { showFindBar = true },
            onMakeCopy = { makeCopy() },
            onSend = { shareNote() },
            onExportPdf = { exportPdf() },
            onExportMarkdown = { exportMarkdown() },
            onOpenLabels = { showLabelsSheet = true },
            onVoiceNote = {
                showMoreSheet = false
                beginVoiceRecording()
            },
            onDelete = {
                if (!isDeleting) {
                    isDeleting = true
                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            if (!finishVoiceBeforeLeaving()) {
                                isDeleting = false
                                return@launch
                            }
                            withContext(NonCancellable) {
                                saveMutex.withLock {
                                    val idToTrash = currentNoteId
                                    if (idToTrash > 0L) {
                                        if (isLoaded) saveCurrentRevision(allowEmpty = true)
                                        onMoveToTrash(idToTrash)
                                    }
                                }
                            }
                            try {
                                moreSheetState.hide()
                            } catch (_: Exception) {
                                // The sheet may already be closed.
                            }
                            showMoreSheet = false
                            delay(150L)
                        } finally {
                            if (isDeleting) onNavigateBack()
                        }
                    }
                }
            },
            onDismiss = { showMoreSheet = false },
            sheetState = moreSheetState
        )
    }

    if (showLabelsSheet) {
        EditorLabelsSheet(
            allUniqueLabels = allUniqueLabels,
            labelDetails = labelDetails,
            currentTags = tags,
            onToggleLabel = { label ->
                val isChecked = tags.any { it.equals(label, ignoreCase = true) }
                tags = if (isChecked) {
                    tags.filterNot { it.equals(label, ignoreCase = true) }
                } else {
                    (tags + label).distinct()
                }
            },
            onCreateLabel = { clean ->
                coroutineScope.launch { onAddLabel(clean) }
                tags = (tags + clean).distinct()
            },
            onDismiss = { showLabelsSheet = false },
            sheetState = labelsSheetState
        )
    }

    if (showColorPicker) {
        EditorColorPickerSheet(
            selectedColorIndex = colorIndex,
            onColorSelected = { colorIndex = it },
            onDismiss = { showColorPicker = false },
            sheetState = colorSheetState
        )
    }

    if (showReminderDialog) {
        ReminderDialog(
            currentReminderTime = reminderTime,
            onSetReminder = { newMillis ->
                reminderTime = newMillis
                launchSerializedSave()
            },
            onClearReminder = { clearReminder() },
            onDismiss = { showReminderDialog = false }
        )
    }

    linkDialogState?.let { dialogState ->
        EditorLinkDialog(
            initialText = dialogState.initialText,
            initialUrl = dialogState.initialUrl,
            isEditing = dialogState.isEditing,
            onSave = { displayText, safeUrl ->
                applyLinkFromDialog(dialogState, displayText, safeUrl)
                linkDialogState = null
            },
            onOpen = if (dialogState.isEditing) {
                { safeUrl -> openExternalUrl(safeUrl) }
            } else {
                null
            },
            onRemove = if (dialogState.isEditing) {
                {
                    removeLinkAtTarget(
                        dialogState.targetSegmentIndex,
                        dialogState.selStart,
                        dialogState.selEnd
                    )
                    linkDialogState = null
                }
            } else {
                null
            },
            onDismiss = { linkDialogState = null }
        )
    }
}

private fun formatTrimMs(ms: Long): String {
    val totalSeconds = (ms / 1_000L).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
