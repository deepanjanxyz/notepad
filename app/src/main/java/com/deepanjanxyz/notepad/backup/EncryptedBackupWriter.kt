package com.deepanjanxyz.notepad.backup

import android.app.Application
import android.util.Log
import com.deepanjanxyz.notepad.domain.model.Note
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "EncryptedBackupWriter"

/** What the last manual encrypted export did, for Settings to report. */
sealed interface EncryptedBackupStatus {
    data class Saved(val location: String) : EncryptedBackupStatus
    object NoNotes : EncryptedBackupStatus
    object Failed : EncryptedBackupStatus
}

/**
 * The manual encrypted export.
 *
 * It is deliberately not connected to the note flow: an encrypted file is only
 * written when [export] is called from the Settings action, never on a note
 * change and never by the automatic backup. Each call encrypts the current set of
 * notes - the same notes the JSON backup covers - and writes a new file.
 */
class EncryptedBackupWriter(
    private val context: Application,
    private val scope: CoroutineScope,
    private val currentNotes: suspend () -> List<Note>
) {

    private val _status = MutableStateFlow<EncryptedBackupStatus?>(null)

    /** The outcome of the most recent export, for the screen to report. */
    val status: StateFlow<EncryptedBackupStatus?> = _status.asStateFlow()

    /** Encrypts all current notes with [password] and writes a new file. */
    fun export(password: String) {
        scope.launch {
            _status.value = null
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val notes = currentNotes().filter { it.isBackupWorthy() }
                    if (notes.isEmpty()) return@runCatching EncryptedBackupStatus.NoNotes

                    // The encrypted payload is the same JSON document the normal
                    // backup writes, so a restore keeps exactly the same fields.
                    val plaintext = buildBackupJson(notes)
                    if (plaintext.isBlank()) return@runCatching EncryptedBackupStatus.NoNotes

                    val bytes = EncryptedBackup.encrypt(plaintext, password)
                    val name = EncryptedBackupFile.writeNew(context, bytes)
                    EncryptedBackupStatus.Saved(DownloadsBackup.locationLabel(name))
                }.getOrElse { error ->
                    Log.w(TAG, "Encrypted backup failed", error)
                    EncryptedBackupStatus.Failed
                }
            }
            _status.value = outcome
        }
    }

    /** Clears the outcome once the screen has shown it. */
    fun clear() {
        _status.value = null
    }
}
