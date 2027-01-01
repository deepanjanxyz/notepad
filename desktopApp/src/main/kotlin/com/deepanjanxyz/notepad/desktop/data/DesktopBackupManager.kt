package com.deepanjanxyz.notepad.desktop.data

import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.security.SharedEncryptedBackup
import java.io.File

/**
 * Handles plain JSON backup (`elite-memo-backup.json`) and Android-compatible
 * encrypted `.empbackup` export/import on Windows, Linux, and future macOS.
 */
object DesktopBackupManager {

    fun defaultBackupDir(): File {
        val home = File(System.getProperty("user.home"))
        val downloads = File(home, "Downloads")
        return if (downloads.isDirectory) downloads else DesktopNoteStore.defaultStorageFile().parentFile
    }

    fun encodeNotesJson(notes: List<Note>): String {
        val items = notes.joinToString(",") { note ->
            val tagsJson = note.tags.joinToString(",") { DesktopJsonCodec.quote(it) }
            buildString {
                append('{')
                append("\"id\":").append(note.id)
                append(",\"title\":").append(DesktopJsonCodec.quote(note.title))
                append(",\"content\":").append(DesktopJsonCodec.quote(note.content))
                append(",\"date\":").append(DesktopJsonCodec.quote(note.date))
                append(",\"isPinned\":").append(note.isPinned)
                append(",\"colorIndex\":").append(note.colorIndex)
                append(",\"tags\":[").append(tagsJson).append(']')
                append(",\"inTrash\":").append(note.inTrash)
                append(",\"inArchive\":").append(note.inArchive)
                append(",\"createdAt\":").append(note.createdAt)
                append(",\"updatedAt\":").append(note.updatedAt)
                append(",\"trashedAt\":").append(note.trashedAt)
                append('}')
            }
        }
        return "{\"format\":\"elite-memo-backup\",\"notes\":[$items]}"
    }

    @Suppress("UNCHECKED_CAST")
    fun decodeNotesJson(json: String): List<Note> {
        val root = DesktopJsonCodec.parseObject(json) ?: return emptyList()
        val list = root["notes"] as? List<Any?> ?: return emptyList()
        return list.mapNotNull { entry ->
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            val tags = (m["tags"] as? List<Any?>).orEmpty().mapNotNull { it as? String }
            Note(
                id = (m["id"] as? Number)?.toLong() ?: 0L,
                title = m["title"] as? String ?: "",
                content = m["content"] as? String ?: "",
                date = m["date"] as? String ?: "",
                isPinned = m["isPinned"] as? Boolean ?: false,
                colorIndex = (m["colorIndex"] as? Number)?.toInt() ?: 0,
                tags = tags,
                inTrash = m["inTrash"] as? Boolean ?: false,
                inArchive = m["inArchive"] as? Boolean ?: false,
                createdAt = (m["createdAt"] as? Number)?.toLong() ?: 0L,
                updatedAt = (m["updatedAt"] as? Number)?.toLong() ?: 0L,
                trashedAt = (m["trashedAt"] as? Number)?.toLong() ?: 0L
            )
        }
    }

    fun exportPlainJson(notes: List<Note>, targetFile: File = File(defaultBackupDir(), SharedEncryptedBackup.PLAIN_BACKUP_FILE_NAME)): File {
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(encodeNotesJson(notes), Charsets.UTF_8)
        return targetFile
    }

    fun exportEncryptedBackup(
        notes: List<Note>,
        password: String,
        targetFile: File = File(defaultBackupDir(), SharedEncryptedBackup.newFileName())
    ): File {
        targetFile.parentFile?.mkdirs()
        val encrypted = SharedEncryptedBackup.encrypt(encodeNotesJson(notes), password)
        targetFile.writeBytes(encrypted)
        return targetFile
    }

    fun importBackup(file: File, password: String): Result<List<Note>> = runCatching {
        val bytes = file.readBytes()
        if (SharedEncryptedBackup.isEncrypted(bytes)) {
            when (val decrypted = SharedEncryptedBackup.decrypt(bytes, password)) {
                is SharedEncryptedBackup.ReadResult.Success -> decodeNotesJson(decrypted.json)
                SharedEncryptedBackup.ReadResult.WrongPassword -> error("Wrong backup password")
                SharedEncryptedBackup.ReadResult.Invalid -> error("Encrypted backup file is corrupted")
                SharedEncryptedBackup.ReadResult.NotEncrypted -> decodeNotesJson(bytes.toString(Charsets.UTF_8))
            }
        } else {
            decodeNotesJson(bytes.toString(Charsets.UTF_8))
        }
    }
}
