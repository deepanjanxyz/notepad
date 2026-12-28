package com.deepanjanxyz.notepad.backup

import android.app.Application
import android.util.Log
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.model.Label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "EncryptedBackupWriter"

sealed interface EncryptedBackupStatus {
    data class Saved(val location: String) : EncryptedBackupStatus
    object NoNotes : EncryptedBackupStatus
    object TooLarge : EncryptedBackupStatus
    object Failed : EncryptedBackupStatus
}

data class PendingEncryptedImport(val name: String, val bytes: ByteArray)

/** Called only from Settings; never on a note change or automatic backup. */
class EncryptedBackupWriter(
    private val context: Application,
    private val scope: CoroutineScope,
    private val currentNotes: suspend () -> List<Note>,
    private val currentLabels: suspend () -> List<Label>
) {

    private val _status = MutableStateFlow<EncryptedBackupStatus?>(null)

    private val _pendingImport = MutableStateFlow<PendingEncryptedImport?>(null)

    val status: StateFlow<EncryptedBackupStatus?> = _status.asStateFlow()

    val pendingImport: StateFlow<PendingEncryptedImport?> = _pendingImport.asStateFlow()

    fun setPendingImport(name: String, bytes: ByteArray) {
        _pendingImport.value = PendingEncryptedImport(name, bytes)
    }

    fun clearPendingImport() {
        _pendingImport.value = null
    }

    fun export(password: String) {
        scope.launch {
            _status.value = null
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val notes = currentNotes().filter { it.isBackupWorthy() }
                    val labels = currentLabels()
                    if (notes.isEmpty() && labels.isEmpty()) {
                        return@runCatching EncryptedBackupStatus.NoNotes
                    }

                    // Same JSON payload as the normal backup, including label metadata.
                    val plaintext = buildBackupJson(notes, labels, context)
                    if (plaintext.isBlank()) return@runCatching EncryptedBackupStatus.NoNotes

                    val bytes = EncryptedBackup.encrypt(plaintext, password)
                    if (bytes.size > EncryptedBackupFile.MAX_BYTES) {
                        return@runCatching EncryptedBackupStatus.TooLarge
                    }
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

    fun clear() {
        _status.value = null
    }
}
