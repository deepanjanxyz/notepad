package com.deepanjanxyz.notepad.domain.usecase.note

import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.repository.NoteRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Outcome of persisting a note: the stored row id together with the reminder
 * time that is now in the database.
 *
 * Returning the effective reminder time here lets the caller decide whether a
 * reminder needs to be (re)scheduled without issuing a second read of the row
 * it just wrote.
 */
data class SavedNote(
    val id: Long,
    val reminderTime: Long?
)

class SaveNoteUseCase(private val repository: NoteRepository) {
    suspend operator fun invoke(
        id: Long,
        title: String,
        content: String,
        colorIndex: Int,
        tags: List<String>,
        isPinned: Boolean? = null,
        inArchive: Boolean? = null,
        reminderTime: Long? = null,
        clientId: String? = null
    ): SavedNote {
        // A create retried under the same client id resolves to the note it
        // already made, so the retry updates that note instead of duplicating it.
        val clientKey = clientId?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedId = resolveId(id, clientKey)
        val existing = if (resolvedId != 0L) repository.getNoteById(resolvedId) else null
        val finalReminderTime = reminderTime ?: existing?.reminderTime
        val noteToSave = noteFor(
            resolvedId = resolvedId,
            existing = existing,
            title = title,
            content = content,
            colorIndex = colorIndex,
            tags = tags,
            isPinned = isPinned,
            inArchive = inArchive,
            reminderTime = finalReminderTime
        )
        val savedId = if (resolvedId == 0L && clientKey != null) {
            repository.insertWithClientId(noteToSave, clientKey)
        } else {
            repository.insertOrUpdate(noteToSave)
        }
        return SavedNote(id = savedId, reminderTime = finalReminderTime)
    }

    private suspend fun resolveId(id: Long, clientKey: String?): Long =
        if (id == 0L && clientKey != null) {
            repository.findNoteIdByClientId(clientKey) ?: 0L
        } else {
            id
        }

    @Suppress("LongParameterList")
    private fun noteFor(
        resolvedId: Long,
        existing: Note?,
        title: String,
        content: String,
        colorIndex: Int,
        tags: List<String>,
        isPinned: Boolean?,
        inArchive: Boolean?,
        reminderTime: Long?
    ): Note {
        val now = System.currentTimeMillis()
        // A new note is created and modified now; an edit only moves updatedAt,
        // so the creation time survives. A row written before the timestamps
        // existed has 0 here, which is treated as "unknown" and set now.
        return Note(
            id = resolvedId,
            title = title,
            content = content,
            colorIndex = colorIndex,
            tags = tags,
            date = existing?.date ?: SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date()),
            isPinned = isPinned ?: existing?.isPinned ?: false,
            inTrash = existing?.inTrash ?: false,
            inArchive = inArchive ?: existing?.inArchive ?: false,
            reminderTime = reminderTime,
            createdAt = existing?.createdAt?.takeIf { it > 0L } ?: now,
            updatedAt = now,
            trashedAt = existing?.trashedAt ?: 0L
        )
    }

    suspend operator fun invoke(note: Note): Long {
        return repository.insertOrUpdate(note)
    }
}
