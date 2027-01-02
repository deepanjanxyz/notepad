package com.deepanjanxyz.notepad.desktop.data

import com.deepanjanxyz.notepad.domain.model.AppSettings
import com.deepanjanxyz.notepad.domain.model.Folder
import com.deepanjanxyz.notepad.domain.model.FolderTree
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.model.ThemeMode
import com.deepanjanxyz.notepad.domain.repository.NoteRepository
import com.deepanjanxyz.notepad.domain.repository.SettingsRepository
import com.deepanjanxyz.notepad.domain.security.CompanionConnectionMode
import com.deepanjanxyz.notepad.domain.security.CompanionSyncConfig
import com.deepanjanxyz.notepad.domain.security.SavedPeerDevice
import com.deepanjanxyz.notepad.domain.security.SharedEncryptedBackup
import com.deepanjanxyz.notepad.domain.util.NoteFilter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * Pure-JVM implementation of [NoteRepository] and [SettingsRepository] backed
 * by a local JSON file under the OS user data directory.
 */
data class AppLockConfig(
    val enabled: Boolean = false,
    val saltHex: String = "",
    val proofHex: String = ""
) {
    val isConfigured: Boolean
        get() = saltHex.isNotBlank() && proofHex.isNotBlank()

    fun matches(password: String): Boolean =
        SharedEncryptedBackup.verifyPasswordProof(password, saltHex, proofHex)
}

class DesktopNoteStore(
    private val storageFile: File = defaultStorageFile(),
    seedDemoIfEmpty: Boolean = true
) : NoteRepository, SettingsRepository {

    private val lock = Any()
    private val dateFormatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    private val notesFlow = MutableStateFlow<List<Note>>(emptyList())
    private val labelsFlow = MutableStateFlow<List<Label>>(emptyList())
    private val settingsFlow = MutableStateFlow(AppSettings(themeMode = ThemeMode.DARK))
    private val companionConfigFlow = MutableStateFlow(CompanionSyncConfig())
    private val appLockFlow = MutableStateFlow(AppLockConfig())
    private val appLanguageFlow = MutableStateFlow("en")
    private val foldersFlow = MutableStateFlow<List<Folder>>(emptyList())
    private val noteFoldersFlow = MutableStateFlow<Map<Long, Long>>(emptyMap())
    private val wallpaperColorIndexFlow = MutableStateFlow(0)
    private val wallpaperPathFlow = MutableStateFlow("")
    private var nextNoteId = 1L
    private var nextLabelId = 1L
    private var nextFolderId = 1L

    init {
        loadFromDisk()
        if (seedDemoIfEmpty && notesFlow.value.isEmpty() && !storageFile.exists()) {
            seedSampleData()
            persistToDisk()
        }
    }

    override val settings: Flow<AppSettings> = settingsFlow

    override fun getAllNotes(): Flow<List<Note>> =
        notesFlow.map { list -> list.filter { !it.inTrash && !it.inArchive } }

    override fun getArchiveNotes(): Flow<List<Note>> =
        notesFlow.map { list -> list.filter { !it.inTrash && it.inArchive } }

    override fun getTrashNotes(): Flow<List<Note>> =
        notesFlow.map { list -> list.filter { it.inTrash } }

    override suspend fun getPinnedChecklistNotes(): List<Note> =
        notesFlow.value.filter { !it.inTrash && !it.inArchive && it.isPinned && it.content.contains("- [") }

    override fun searchNotes(query: String): Flow<List<Note>> =
        getAllNotes().map { list -> NoteFilter.filterNotes(list, query) }

    override suspend fun getNoteById(id: Long): Note? =
        notesFlow.value.firstOrNull { it.id == id }

    override suspend fun insertOrUpdate(note: Note): Long = synchronized(lock) {
        val now = System.currentTimeMillis()
        val existing = notesFlow.value.firstOrNull { note.id > 0L && it.id == note.id }
        val resolvedId = existing?.id ?: if (note.id > 0L) {
            nextNoteId = maxOf(nextNoteId, note.id + 1L)
            note.id
        } else {
            nextNoteId++
        }
        val saved = note.copy(
            id = resolvedId,
            createdAt = if (note.createdAt > 0L) note.createdAt else existing?.createdAt ?: now,
            updatedAt = if (note.updatedAt > 0L) note.updatedAt else now,
            date = note.date.ifBlank { dateFormatter.format(Date(now)) }
        )
        notesFlow.update { current ->
            val without = current.filterNot { it.id == resolvedId }
            (listOf(saved) + without).sortedWith(
                compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt }
            )
        }
        persistToDisk()
        resolvedId
    }

    override suspend fun moveToTrash(id: Long) = moveNotesToTrash(listOf(id))

    override suspend fun moveNotesToTrash(ids: List<Long>) = updateNotes(ids) { note, now ->
        note.copy(inTrash = true, inArchive = false, isPinned = false, trashedAt = now, updatedAt = now)
    }

    override suspend fun restoreFromTrash(id: Long) = restoreNotesFromTrash(listOf(id))

    override suspend fun restoreNotesFromTrash(ids: List<Long>) = updateNotes(ids) { note, now ->
        note.copy(inTrash = false, trashedAt = 0L, updatedAt = now)
    }

    override suspend fun moveToArchive(id: Long) = moveNotesToArchive(listOf(id))

    override suspend fun moveNotesToArchive(ids: List<Long>) = updateNotes(ids) { note, now ->
        note.copy(inArchive = true, isPinned = false, updatedAt = now)
    }

    override suspend fun restoreFromArchive(id: Long) = restoreNotesFromArchive(listOf(id))

    override suspend fun restoreNotesFromArchive(ids: List<Long>) = updateNotes(ids) { note, now ->
        note.copy(inArchive = false, updatedAt = now)
    }

    override suspend fun permanentlyDelete(id: Long) = permanentlyDeleteNotes(listOf(id))

    override suspend fun permanentlyDeleteNotes(ids: List<Long>) = synchronized(lock) {
        val target = ids.toSet()
        notesFlow.update { list -> list.filterNot { it.id in target } }
        persistToDisk()
    }

    override suspend fun emptyTrash() = synchronized(lock) {
        notesFlow.update { list -> list.filterNot { it.inTrash } }
        persistToDisk()
    }

    override suspend fun purgeExpiredTrash() = synchronized(lock) {
        val cutoff = System.currentTimeMillis() - NoteRepository.TRASH_RETENTION_MILLIS
        notesFlow.update { list ->
            list.filterNot { it.inTrash && it.trashedAt > 0L && it.trashedAt < cutoff }
        }
        persistToDisk()
    }

    override suspend fun togglePin(id: Long, isPinned: Boolean) = updateNotes(listOf(id)) { note, now ->
        note.copy(isPinned = isPinned, updatedAt = now)
    }

    override suspend fun updateReminderTime(id: Long, reminderTime: Long?) = updateNotes(listOf(id)) { note, now ->
        note.copy(reminderTime = reminderTime, updatedAt = now)
    }

    override suspend fun toggleChecklistLine(noteId: Long, lineIndex: Int) = updateNotes(listOf(noteId)) { note, now ->
        val lines = note.content.lines().toMutableList()
        if (lineIndex !in lines.indices) return@updateNotes note
        val line = lines[lineIndex]
        lines[lineIndex] = when {
            line.startsWith("- [ ] ") -> line.replaceFirst("- [ ] ", "- [x] ")
            line.startsWith("- [x] ") -> line.replaceFirst("- [x] ", "- [ ] ")
            else -> line
        }
        note.copy(content = lines.joinToString("\n"), updatedAt = now)
    }

    override suspend fun updateNotesColor(ids: List<Long>, colorIndex: Int) = updateNotes(ids) { note, now ->
        note.copy(colorIndex = colorIndex, updatedAt = now)
    }

    override suspend fun setTagForNotes(ids: List<Long>, tag: String, enabled: Boolean) =
        updateNotes(ids) { note, now ->
            val clean = Label.sanitizeName(tag)
            if (clean.isBlank()) return@updateNotes note
            val updatedTags = if (enabled) {
                (note.tags + clean).distinct()
            } else {
                note.tags.filterNot { it.equals(clean, ignoreCase = true) }
            }
            note.copy(tags = updatedTags, updatedAt = now)
        }

    override fun getAllLabels(): Flow<List<String>> = labelsFlow.map { list -> list.map { it.name } }

    override fun getLabelDetails(): Flow<List<Label>> = labelsFlow

    override suspend fun insertLabel(name: String) = insertLabel(name, null, null)

    override suspend fun insertLabel(name: String, color: Long?, description: String?) = synchronized(lock) {
        val clean = Label.sanitizeName(name)
        if (clean.isBlank()) return@synchronized
        if (labelsFlow.value.any { it.name.equals(clean, ignoreCase = true) }) return@synchronized
        labelsFlow.update { current ->
            current + Label(
                id = nextLabelId++,
                name = clean,
                color = color,
                description = Label.sanitizeDescription(description)
            )
        }
        persistToDisk()
    }

    override suspend fun renameLabel(oldName: String, newName: String) =
        updateLabel(oldName, newName, null, null)

    override suspend fun updateLabel(oldName: String, newName: String, color: Long?, description: String?) =
        synchronized(lock) {
            val clean = Label.sanitizeName(newName)
            if (clean.isBlank()) return@synchronized
            labelsFlow.update { current ->
                current.map { label ->
                    if (label.name.equals(oldName, ignoreCase = true)) {
                        label.copy(name = clean, color = color ?: label.color, description = Label.sanitizeDescription(description) ?: label.description)
                    } else {
                        label
                    }
                }
            }
            notesFlow.update { current ->
                current.map { note ->
                    val replaced = note.tags.map { if (it.equals(oldName, ignoreCase = true)) clean else it }.distinct()
                    note.copy(tags = replaced)
                }
            }
            persistToDisk()
        }

    override suspend fun deleteLabel(name: String) = synchronized(lock) {
        labelsFlow.update { current -> current.filterNot { it.name.equals(name, ignoreCase = true) } }
        notesFlow.update { current ->
            current.map { note -> note.copy(tags = note.tags.filterNot { it.equals(name, ignoreCase = true) }) }
        }
        persistToDisk()
    }

    override suspend fun setThemeMode(themeMode: String) = updateSettings { it.copy(themeMode = themeMode) }
    override suspend fun setGridLayout(isGridLayout: Boolean) = updateSettings { it.copy(isGridLayout = isGridLayout) }
    override suspend fun setLockEnabled(enabled: Boolean) = updateSettings { it.copy(lockEnabled = enabled) }
    override suspend fun setAutoBackup(enabled: Boolean) = updateSettings { it.copy(autoBackup = enabled) }
    override suspend fun setLabelAppearanceEnabled(enabled: Boolean) = updateSettings { it.copy(labelAppearanceEnabled = enabled) }
    override suspend fun setSortOption(sortOption: String) = updateSettings { it.copy(sortOption = sortOption) }
    override suspend fun setCustomOrder(order: List<Long>) = updateSettings { it.copy(customOrder = order) }
    override suspend fun setCustomOrderAndSort(order: List<Long>, sortOption: String) =
        updateSettings { it.copy(customOrder = order, sortOption = sortOption) }

    val companionConfig: Flow<CompanionSyncConfig> = companionConfigFlow
    val appLockConfig: Flow<AppLockConfig> = appLockFlow
    val appLanguage: Flow<String> = appLanguageFlow

    fun snapshotAppLanguage(): String = appLanguageFlow.value

    fun setAppLanguage(langTag: String) = synchronized(lock) {
        appLanguageFlow.value = langTag
        persistToDisk()
    }

    override suspend fun setMixedChecklistEnabled(enabled: Boolean) {
        updateSettings { it.copy(mixedChecklistEnabled = enabled) }
    }

    val folders: Flow<List<Folder>> = foldersFlow
    val noteFolders: Flow<Map<Long, Long>> = noteFoldersFlow
    val wallpaperColorIndex: Flow<Int> = wallpaperColorIndexFlow
    val wallpaperPath: Flow<String> = wallpaperPathFlow

    fun insertFolder(name: String, parentFolderId: Long?, colorIndex: Int): Long = synchronized(lock) {
        val now = System.currentTimeMillis()
        val id = nextFolderId++
        val folder = Folder(
            id = id,
            name = name.trim(),
            parentFolderId = parentFolderId,
            colorIndex = colorIndex,
            createdAt = now,
            updatedAt = now
        )
        foldersFlow.value = foldersFlow.value + folder
        persistToDisk()
        id
    }

    fun updateFolder(folderId: Long, name: String, parentFolderId: Long?, colorIndex: Int) = synchronized(lock) {
        val current = foldersFlow.value
        val safeParent = if (FolderTree.canMoveInto(current, folderId, parentFolderId)) parentFolderId else current.firstOrNull { it.id == folderId }?.parentFolderId
        val now = System.currentTimeMillis()
        foldersFlow.value = current.map { f ->
            if (f.id == folderId) f.copy(name = name.trim(), parentFolderId = safeParent, colorIndex = colorIndex, updatedAt = now) else f
        }
        persistToDisk()
    }

    fun deleteFolder(folderId: Long) = synchronized(lock) {
        val toRemove = FolderTree.descendantIds(foldersFlow.value, folderId) + folderId
        foldersFlow.value = foldersFlow.value.filterNot { it.id in toRemove }
        noteFoldersFlow.value = noteFoldersFlow.value.filterValues { it !in toRemove }
        persistToDisk()
    }

    fun setNoteFolder(noteId: Long, folderId: Long?) = synchronized(lock) {
        val updated = noteFoldersFlow.value.toMutableMap()
        if (folderId == null) {
            updated.remove(noteId)
        } else {
            updated[noteId] = folderId
        }
        noteFoldersFlow.value = updated
        persistToDisk()
    }

    fun setWallpaper(colorIndex: Int, imagePath: String) = synchronized(lock) {
        wallpaperColorIndexFlow.value = colorIndex
        wallpaperPathFlow.value = imagePath
        persistToDisk()
    }

    fun snapshotAppLockConfig(): AppLockConfig = appLockFlow.value

    fun updateAppLockConfig(config: AppLockConfig) = synchronized(lock) {
        appLockFlow.value = config
        persistToDisk()
    }

    fun snapshotCompanionConfig(): CompanionSyncConfig = companionConfigFlow.value

    fun updateCompanionConfig(config: CompanionSyncConfig) = synchronized(lock) {
        companionConfigFlow.value = config
        persistToDisk()
    }

    suspend fun importBackupNotes(imported: List<Note>): Int = synchronized(lock) {
        var count = 0
        imported.forEach { incoming ->
            val now = System.currentTimeMillis()
            val resolvedId = nextNoteId++
            val saved = incoming.copy(
                id = resolvedId,
                createdAt = if (incoming.createdAt > 0L) incoming.createdAt else now,
                updatedAt = if (incoming.updatedAt > 0L) incoming.updatedAt else now,
                date = incoming.date.ifBlank { dateFormatter.format(Date(now)) }
            )
            notesFlow.update { current ->
                (listOf(saved) + current).sortedWith(
                    compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt }
                )
            }
            count++
        }
        if (count > 0) persistToDisk()
        count
    }

    fun snapshotNotes(): List<Note> = notesFlow.value

    private suspend fun updateNotes(ids: List<Long>, transform: (Note, Long) -> Note) = synchronized(lock) {
        val target = ids.toSet()
        val now = System.currentTimeMillis()
        notesFlow.update { list ->
            list.map { if (it.id in target) transform(it, now) else it }
                .sortedWith(compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt })
        }
        persistToDisk()
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) = synchronized(lock) {
        settingsFlow.update(transform)
        persistToDisk()
    }

    private fun seedSampleData() {
        val now = System.currentTimeMillis()
        labelsFlow.value = listOf(
            Label(id = nextLabelId++, name = "Work", color = 0xFF1F4C68L),
            Label(id = nextLabelId++, name = "Personal", color = 0xFF2C5535L),
            Label(id = nextLabelId++, name = "Sync", color = 0xFF4B2354L)
        )
        notesFlow.value = listOf(
            Note(
                id = nextNoteId++,
                title = "Welcome to Elite Memo Pro Desktop",
                content = "Shared business logic powered by :domain (KMP/JVM).\nConsistent Material 3 theme with the Android app.\n\n- [x] Separate :desktopApp module\n- [x] Windows & Linux packaging ready\n- [ ] Pair with EliteMemoProAPI companion on LAN",
                date = dateFormatter.format(Date(now)),
                isPinned = true,
                colorIndex = 7,
                tags = listOf("Work", "Sync"),
                createdAt = now - 3_600_000L,
                updatedAt = now
            ),
            Note(
                id = nextNoteId++,
                title = "LAN Sync & Conflict Rule",
                content = "When a note differs between Desktop and Companion:\nThe confirmation popup opens on whichever device holds the most recent updatedAt timestamp before overwriting.",
                date = dateFormatter.format(Date(now - 7_200_000L)),
                isPinned = false,
                colorIndex = 8,
                tags = listOf("Sync"),
                createdAt = now - 7_200_000L,
                updatedAt = now - 1_800_000L
            ),
            Note(
                id = nextNoteId++,
                title = "Release Checklist",
                content = "- [x] Keep :app module untouched\n- [x] Match Android dark midnight palette\n- [ ] Verify Windows & Linux CI screenshots\n- [ ] Pair with companion HTTPS server",
                date = dateFormatter.format(Date(now - 14_400_000L)),
                isPinned = false,
                colorIndex = 4,
                tags = listOf("Personal", "Work"),
                createdAt = now - 14_400_000L,
                updatedAt = now - 3_600_000L
            )
        )
    }

    private fun persistToDisk() {
        val parent = storageFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val notesJson = notesFlow.value.joinToString(",") { note ->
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
        val labelsJson = labelsFlow.value.joinToString(",") { label ->
            buildString {
                append('{')
                append("\"id\":").append(label.id)
                append(",\"name\":").append(DesktopJsonCodec.quote(label.name))
                append(",\"color\":").append(label.color?.toString() ?: "null")
                append(",\"description\":").append(label.description?.let(DesktopJsonCodec::quote) ?: "null")
                append('}')
            }
        }
        val s = settingsFlow.value
        val c = companionConfigFlow.value
        val payload = buildString {
            append("{\"settings\":{")
            append("\"themeMode\":").append(DesktopJsonCodec.quote(s.themeMode))
            append(",\"isGridLayout\":").append(s.isGridLayout)
            append(",\"sortOption\":").append(DesktopJsonCodec.quote(s.sortOption))
            append(",\"appLanguage\":").append(DesktopJsonCodec.quote(appLanguageFlow.value))
            append(",\"wallpaperColorIndex\":").append(wallpaperColorIndexFlow.value)
            append(",\"wallpaperPath\":").append(DesktopJsonCodec.quote(wallpaperPathFlow.value))
            append("},\"companionSync\":{")
            append("\"enabled\":").append(c.enabled)
            append(",\"autoSync\":").append(c.autoSync)
            append(",\"connectionMode\":").append(DesktopJsonCodec.quote(c.connectionMode.name))
            append(",\"endpoint\":").append(DesktopJsonCodec.quote(c.endpoint))
            append(",\"deviceName\":").append(DesktopJsonCodec.quote(c.deviceName))
            append(",\"passwordSaltHex\":").append(DesktopJsonCodec.quote(c.passwordSaltHex))
            append(",\"passwordProofHex\":").append(DesktopJsonCodec.quote(c.passwordProofHex))
            val peersJson = c.savedPeers.joinToString(",") { peer ->
                buildString {
                    append('{')
                    append("\"id\":").append(DesktopJsonCodec.quote(peer.id))
                    append(",\"name\":").append(DesktopJsonCodec.quote(peer.name))
                    append(",\"endpoint\":").append(DesktopJsonCodec.quote(peer.endpoint))
                    append(",\"passwordSaltHex\":").append(DesktopJsonCodec.quote(peer.passwordSaltHex))
                    append(",\"passwordProofHex\":").append(DesktopJsonCodec.quote(peer.passwordProofHex))
                    append(",\"autoSync\":").append(peer.autoSync)
                    append(",\"lastPairedAt\":").append(peer.lastPairedAt)
                    append('}')
                }
            }
            append(",\"savedPeers\":[").append(peersJson).append(']')
            val l = appLockFlow.value
            append("},\"appLock\":{")
            append("\"enabled\":").append(l.enabled)
            append(",\"saltHex\":").append(DesktopJsonCodec.quote(l.saltHex))
            append(",\"proofHex\":").append(DesktopJsonCodec.quote(l.proofHex))
            val foldersJson = foldersFlow.value.joinToString(",") { f ->
                buildString {
                    append('{')
                    append("\"id\":").append(f.id)
                    append(",\"name\":").append(DesktopJsonCodec.quote(f.name))
                    if (f.parentFolderId != null) {
                        append(",\"parentFolderId\":").append(f.parentFolderId)
                    }
                    append(",\"colorIndex\":").append(f.colorIndex)
                    append(",\"createdAt\":").append(f.createdAt)
                    append(",\"updatedAt\":").append(f.updatedAt)
                    append('}')
                }
            }
            val noteFoldersJson = noteFoldersFlow.value.entries.joinToString(",") { (noteId, folderId) ->
                "\"$noteId\":$folderId"
            }
            append("},\"labels\":[").append(labelsJson).append(']')
            append(",\"folders\":[").append(foldersJson).append(']')
            append(",\"noteFolders\":{").append(noteFoldersJson).append('}')
            append(",\"notes\":[").append(notesJson).append(']')
            append('}')
        }
        val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        if (!tmp.renameTo(storageFile)) {
            storageFile.writeText(payload, Charsets.UTF_8)
            tmp.delete()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadFromDisk() {
        if (!storageFile.exists()) return
        val root = runCatching { DesktopJsonCodec.parseObject(storageFile.readText(Charsets.UTF_8)) }.getOrNull() ?: return
        val settingsMap = root["settings"] as? Map<String, Any?>
        if (settingsMap != null) {
            settingsFlow.value = AppSettings(
                themeMode = settingsMap["themeMode"] as? String ?: ThemeMode.DARK,
                isGridLayout = settingsMap["isGridLayout"] as? Boolean ?: true,
                sortOption = settingsMap["sortOption"] as? String ?: "LAST_MODIFIED"
            )
            appLanguageFlow.value = settingsMap["appLanguage"] as? String ?: "en"
            wallpaperColorIndexFlow.value = (settingsMap["wallpaperColorIndex"] as? Number)?.toInt() ?: 0
            wallpaperPathFlow.value = settingsMap["wallpaperPath"] as? String ?: ""
        }
        val rawFolders = root["folders"] as? List<Map<String, Any?>>
        if (rawFolders != null) {
            val loaded = rawFolders.mapNotNull { m ->
                val id = (m["id"] as? Number)?.toLong() ?: return@mapNotNull null
                val name = m["name"] as? String ?: return@mapNotNull null
                Folder(
                    id = id,
                    name = name,
                    parentFolderId = (m["parentFolderId"] as? Number)?.toLong(),
                    colorIndex = (m["colorIndex"] as? Number)?.toInt() ?: 0,
                    createdAt = (m["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                    updatedAt = (m["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
                )
            }
            foldersFlow.value = loaded
            nextFolderId = (loaded.maxOfOrNull { it.id } ?: 0L) + 1L
        }
        val rawNoteFolders = root["noteFolders"] as? Map<String, Any?>
        if (rawNoteFolders != null) {
            noteFoldersFlow.value = rawNoteFolders.entries.mapNotNull { (k, v) ->
                val noteId = k.toLongOrNull() ?: return@mapNotNull null
                val folderId = (v as? Number)?.toLong() ?: return@mapNotNull null
                noteId to folderId
            }.toMap()
        }
        val syncMap = root["companionSync"] as? Map<String, Any?>
        if (syncMap != null) {
            val modeName = syncMap["connectionMode"] as? String ?: CompanionConnectionMode.UNSAVED.name
            val mode = CompanionConnectionMode.entries.firstOrNull { it.name == modeName }
                ?: CompanionConnectionMode.UNSAVED
            companionConfigFlow.value = CompanionSyncConfig(
                enabled = syncMap["enabled"] as? Boolean ?: false,
                autoSync = syncMap["autoSync"] as? Boolean ?: false,
                connectionMode = mode,
                endpoint = syncMap["endpoint"] as? String ?: "https://192.168.1.25:8443",
                deviceName = syncMap["deviceName"] as? String ?: "Elite Memo Desktop",
                passwordSaltHex = syncMap["passwordSaltHex"] as? String ?: "",
                passwordProofHex = syncMap["passwordProofHex"] as? String ?: "",
                savedPeers = (syncMap["savedPeers"] as? List<Any?>).orEmpty().mapNotNull { item ->
                    val m = item as? Map<String, Any?> ?: return@mapNotNull null
                    SavedPeerDevice(
                        id = m["id"] as? String ?: return@mapNotNull null,
                        name = m["name"] as? String ?: "Peer Device",
                        endpoint = m["endpoint"] as? String ?: "",
                        passwordSaltHex = m["passwordSaltHex"] as? String ?: "",
                        passwordProofHex = m["passwordProofHex"] as? String ?: "",
                        autoSync = m["autoSync"] as? Boolean ?: true,
                        lastPairedAt = (m["lastPairedAt"] as? Number)?.toLong() ?: 0L
                    )
                }
            )
        }
        val lockMap = root["appLock"] as? Map<String, Any?>
        if (lockMap != null) {
            appLockFlow.value = AppLockConfig(
                enabled = lockMap["enabled"] as? Boolean ?: false,
                saltHex = lockMap["saltHex"] as? String ?: "",
                proofHex = lockMap["proofHex"] as? String ?: ""
            )
        }
        val labelsList = (root["labels"] as? List<Any?>).orEmpty().mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            val id = (m["id"] as? Number)?.toLong() ?: nextLabelId++
            nextLabelId = maxOf(nextLabelId, id + 1L)
            Label(
                id = id,
                name = m["name"] as? String ?: return@mapNotNull null,
                color = (m["color"] as? Number)?.toLong(),
                description = m["description"] as? String
            )
        }
        val notesList = (root["notes"] as? List<Any?>).orEmpty().mapNotNull { item ->
            val m = item as? Map<String, Any?> ?: return@mapNotNull null
            val id = (m["id"] as? Number)?.toLong() ?: nextNoteId++
            nextNoteId = maxOf(nextNoteId, id + 1L)
            val tags = (m["tags"] as? List<Any?>).orEmpty().mapNotNull { it as? String }
            Note(
                id = id,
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
        labelsFlow.value = labelsList
        notesFlow.value = notesList.sortedWith(
            compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt }
        )
    }

    companion object {
        fun defaultStorageFile(): File {
            val os = System.getProperty("os.name").lowercase(Locale.ROOT)
            val baseDir = when {
                os.contains("win") -> System.getenv("APPDATA")?.let { File(it, "EliteMemoPro") }
                    ?: File(System.getProperty("user.home"), "AppData/Roaming/EliteMemoPro")
                os.contains("mac") -> File(System.getProperty("user.home"), "Library/Application Support/EliteMemoPro")
                else -> System.getenv("XDG_DATA_HOME")?.let { File(it, "elitememopro") }
                    ?: File(System.getProperty("user.home"), ".local/share/elitememopro")
            }
            return File(baseDir, "notes-store.json")
        }
    }
}
