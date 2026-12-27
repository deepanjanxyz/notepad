package com.deepanjanxyz.notepad.ui.viewmodel

import android.app.Application
import android.util.Log
import com.deepanjanxyz.notepad.backup.BackupFolder
import com.deepanjanxyz.notepad.backup.BackupParseResult
import com.deepanjanxyz.notepad.backup.DownloadsBackup
import com.deepanjanxyz.notepad.backup.buildBackupJson
import com.deepanjanxyz.notepad.backup.isBackupWorthy
import com.deepanjanxyz.notepad.backup.parseBackupJson
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.model.Note
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "BackupWriter"

/** How long a burst of changes is left to settle before the backup is written. */
private const val AUTO_SAVE_DELAY_MS = 600L

/**
 * Writes the JSON backup to Downloads, on the manual action and on every change
 * while automatic backup is on, and keeps the outcome the screen reports.
 *
 * The file work lives here so the view model only hands over backup data and
 * the place to put it back.
 */
class BackupWriter(
    private val context: Application,
    private val scope: CoroutineScope,
    private val backupNotes: StateFlow<List<Note>>,
    private val backupLabels: StateFlow<List<Label>>,
    private val currentNotes: suspend () -> List<Note>,
    private val currentLabels: suspend () -> List<Label>,
    private val importBackup: suspend (List<Note>, List<Label>) -> Unit
) {

    private val _status = MutableStateFlow<AutoBackupStatus?>(null)

    /** The outcome of the most recent backup, for the screen to report. */
    val status: StateFlow<AutoBackupStatus?> = _status.asStateFlow()

    private var autoBackupJob: Job? = null

    // The automatic backup and "Back up now" write the same file from their own
    // coroutines, so they take turns.
    private val writeMutex = Mutex()

    /**
     * Starts or stops the automatic backup to match the persisted setting. While it
     * is on, the file is rewritten whenever the set of notes changes.
     */
    fun followSetting(enabled: Boolean) {
        if (!enabled) {
            autoBackupJob?.cancel()
            autoBackupJob = null
            return
        }
        if (autoBackupJob?.isActive == true) return
        autoBackupJob = scope.launch {
            // Somewhere to write even when there is nothing to write yet.
            withContext(Dispatchers.IO) { DownloadsBackup.ensureFolder(context) }
            writeAutoBackup()
            launch {
                backupLabels
                    .dropWhile { it.isEmpty() }
                    .collectLatest {
                        delay(AUTO_SAVE_DELAY_MS)
                        writeAutoBackup()
                    }
            }
            backupNotes
                // Only the empty value from before the database loads is skipped: a
                // change replayed while the first write runs is written too.
                .dropWhile { it.isEmpty() }
                .collectLatest {
                    delay(AUTO_SAVE_DELAY_MS)
                    writeAutoBackup()
                }
        }
    }

    /** Trimming changes the recording without emitting a new database row. */
    fun audioChanged() {
        if (autoBackupJob?.isActive == true) backUp()
    }

    /** Writes a backup now, used by the manual "Back up now" action. */
    fun backUp(name: String = DownloadsBackup.FILE_NAME) {
        scope.launch { write(name) }
    }

    private suspend fun writeAutoBackup() = write(DownloadsBackup.FILE_NAME)

    private suspend fun write(name: String) {
        writeMutex.withLock { writeLocked(name) }
    }

    private suspend fun writeLocked(name: String) {
        val folderLost = withContext(Dispatchers.IO) {
            !BackupFolder.hasAccess(context) && BackupFolder.isPermissionLost(context)
        }
        if (folderLost) {
            _status.value = AutoBackupStatus(
                location = DownloadsBackup.locationLabel(name),
                lastModified = null,
                error = "The backup folder could not be reached; allow access to it again"
            )
            return
        }
        // A folder just handed over may already hold a backup written by an earlier
        // installation. Its notes come in before the file is replaced, and the write
        // is held back while they cannot be read.
        if (BackupFolder.hasAdoption(context)) {
            if (adoptExistingBackup()) {
                _status.value = AutoBackupStatus(
                    location = DownloadsBackup.locationLabel(name),
                    lastModified = null,
                    error = "The backup folder or its existing backup could not be read"
                )
                return
            }
            BackupFolder.finishAdoption(context)
        }
        val notes = currentNotes().filter { it.isBackupWorthy() }
        val labels = currentLabels()
        if (notes.isEmpty() && labels.isEmpty()) {
            Log.d(TAG, "Skipped the backup: there are no notes or labels to store")
            return
        }
        // A labels-only backup must not replace one that still holds notes, but it is
        // written when the folder has no such file, so labels can be restored alone.
        if (notes.isEmpty() && existingBackupHoldsNotes(name)) {
            Log.d(TAG, "Skipped the backup: the existing backup still holds notes")
            return
        }
        runCatching {
            withContext(Dispatchers.IO) {
                DownloadsBackup.write(context, buildBackupJson(notes, labels, context), name)
            }
        }.onSuccess {
            _status.value = AutoBackupStatus(
                location = DownloadsBackup.locationLabel(name),
                lastModified = System.currentTimeMillis()
            )
        }.onFailure { error ->
            Log.w(TAG, "Backup to Downloads failed", error)
            _status.value = AutoBackupStatus(
                location = DownloadsBackup.locationLabel(name),
                lastModified = null,
                error = error.message
            )
        }
    }

    /**
     * Brings in the notes of a backup already in the folder. True when that backup
     * cannot be read, which is the one case where the write has to wait.
     */
    private suspend fun adoptExistingBackup(): Boolean {
        val result = runCatching {
            withContext(Dispatchers.IO) {
                DownloadsBackup.readForAdoption(context)?.let { parseBackupJson(it, context) }
            }
        }
        val parsed = result.getOrElse { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Could not look up or read the existing backup", error)
            return true
        }

        return when (parsed) {
            null -> false
            is BackupParseResult.Success -> {
                importBackup(parsed.notes, parsed.labels)
                false
            }
            is BackupParseResult.Failure -> {
                Log.w(TAG, "The backup already in the folder was not read: ${parsed.reason}")
                true
            }
        }
    }

    /**
     * True when an existing backup carries notes that the write or its cleanup could drop.
     * A file that cannot be read counts as true: keeping it beats risking its notes.
     */
    private suspend fun existingBackupHoldsNotes(name: String): Boolean {
        val outcome = runCatching {
            withContext(Dispatchers.IO) {
                DownloadsBackup.readForPreservation(context, name).any { text ->
                    when (val parsed = parseBackupJson(text)) {
                        is BackupParseResult.Success -> parsed.notes.isNotEmpty()
                        is BackupParseResult.Failure -> true
                    }
                }
            }
        }
        return outcome.getOrElse { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Could not read the existing backup", error)
            true
        }
    }
}
