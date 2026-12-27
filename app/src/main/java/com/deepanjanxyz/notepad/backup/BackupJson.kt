package com.deepanjanxyz.notepad.backup

import android.content.Context
import android.util.Base64
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.elitememoapi.MediaNotes
import java.io.File
import java.io.IOException
import com.deepanjanxyz.notepad.domain.model.Note
import org.json.JSONArray
import org.json.JSONObject

/**
 * A note is worth backing up only if it actually carries something: either a
 * title or body text. A drawing is stored inside [Note.content], so a note that
 * holds only a drawing still counts. This keeps empty notes out of the backup.
 */
fun Note.isBackupWorthy(): Boolean = title.isNotBlank() || content.isNotBlank()

/**
 * Version of the backup format written by this build.
 *
 * 1 - the original format (title, content, date, colour, flags, tags, reminder).
 * 2 - adds the createdAt/updatedAt timestamps, so a restore keeps the original
 *     ordering as well as the original creation date.
 * 3 - adds label names, colours, and descriptions.
 *
 * The parser accepts every version up to this one, so a backup taken with an
 * older build still restores.
 */
private const val KEY_NAME = "name"
private const val KEY_COLOR = "color"
private const val KEY_DESCRIPTION = "description"

const val BACKUP_VERSION = 4
private const val LABELS_BACKUP_VERSION = 3
private const val MAX_BACKUP_TAG_LENGTH = 30

private const val APP_NAME = "Elite Memo Pro"

private sealed interface LabelsParseResult {
    data class Success(val labels: List<Label>) : LabelsParseResult
    data class Failure(val reason: String) : LabelsParseResult
}

private sealed interface LabelParseResult {
    data class Success(val label: Label) : LabelParseResult
    data class Failure(val reason: String) : LabelParseResult
}

/**
 * Outcome of reading a backup document.
 *
 * A malformed file is reported as a [Failure] with a reason that can be shown to
 * the user, rather than silently becoming an empty list: "nothing was restored"
 * and "this file is not a backup" are very different things to someone trying to
 * get their notes back.
 */
sealed interface BackupParseResult {
    data class Success(val notes: List<Note>, val labels: List<Label> = emptyList()) : BackupParseResult
    data class Failure(val reason: String) : BackupParseResult
}

/**
 * Serializes the given notes into a portable JSON backup document.
 *
 * Shared by the manual export and the automatic backup so both write exactly
 * the same format. Notes with no title and no body are skipped so the file is
 * never padded with empty entries, and an empty document is returned when there
 * is nothing to store at all, which the writer treats as "write nothing".
 */
fun buildBackupJson(
    notes: List<Note>,
    labels: List<Label> = emptyList(),
    context: Context? = null
): String {
    val worthBackingUp = notes.filter { it.isBackupWorthy() }
    if (worthBackingUp.isEmpty() && labels.isEmpty()) return ""
    val array = JSONArray()
    worthBackingUp.forEach { note ->
        val obj = JSONObject()
        obj.put("title", note.title)
        obj.put("content", note.content)
        obj.put("date", note.date)
        obj.put("colorIndex", note.colorIndex)
        obj.put("isPinned", note.isPinned)
        obj.put("inArchive", note.inArchive)
        obj.put("reminderTime", note.reminderTime ?: JSONObject.NULL)
        obj.put("createdAt", note.createdAt)
        obj.put("updatedAt", note.updatedAt)
        val tagArray = JSONArray()
        note.tags.forEach { tagArray.put(it) }
        obj.put("tags", tagArray)
        array.put(obj)
    }
    val root = JSONObject()
    root.put("app", APP_NAME)
    root.put("version", BACKUP_VERSION)
    root.put("notes", array)
    val labelArray = JSONArray()
    labels.forEach { label ->
        labelArray.put(
            JSONObject()
                .put(KEY_NAME, label.name)
                .put(KEY_COLOR, label.color ?: JSONObject.NULL)
                .put(KEY_DESCRIPTION, label.description ?: JSONObject.NULL)
        )
    }
    root.put("labels", labelArray)
    if (context != null) {
        val audioMap = JSONObject()
        val seenRefs = mutableSetOf<String>()
        worthBackingUp.forEach { note ->
            MediaNotes.extractAllAudioRefs(note.content).forEach { ref ->
                if (seenRefs.add(ref)) {
                    val file = MediaNotes.fileFor(context, ref)
                    if (file != null && file.isFile && file.length() > 0L) {
                        val encoded = runCatching {
                            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                        }.getOrNull()
                        if (!encoded.isNullOrEmpty()) {
                            val entry = JSONObject().put("base64", encoded)
                            val sidecar = File(file.parentFile, file.nameWithoutExtension + ".peaks")
                            if (sidecar.isFile) {
                                runCatching { sidecar.readText() }.getOrNull()
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { entry.put("peaks", it) }
                            }
                            audioMap.put(ref, entry)
                        }
                    }
                }
            }
        }
        if (audioMap.length() > 0) {
            root.put("audio", audioMap)
        }
    }
    return root.toString(2)
}

/**
 * Parses a JSON backup document produced by [buildBackupJson].
 *
 * The document is validated before anything is read out of it: it has to be
 * valid JSON, carry a version this build understands, and contain a `notes`
 * array. Anything else is reported as a [BackupParseResult.Failure] explaining
 * what is wrong.
 *
 * `ReturnCount` is suppressed here. Each guard returns on its own line because the
 * failure it reports is a different one every time - the file is empty, it is not
 * JSON, it is not an object, it carries no notes array - and folding them into one
 * expression would lose which of them failed.
 */
@Suppress("ReturnCount", "CyclomaticComplexMethod")
fun parseBackupJson(text: String, context: Context? = null): BackupParseResult {
    if (text.isBlank()) return BackupParseResult.Failure("That file is empty")

    val root = runCatching { JSONObject(text) }.getOrElse {
        return BackupParseResult.Failure("That file is not a JSON backup")
    }

    // A missing version means this is not one of our documents at all; a version
    // above ours means it was written by a newer build whose fields we cannot be
    // sure we understand.
    val version = root.optInt("version", 0)
    if (version <= 0) {
        return BackupParseResult.Failure("That file is not an Elite Memo Pro backup")
    }
    if (version > BACKUP_VERSION) {
        return BackupParseResult.Failure(
            "That backup was written by a newer version of the app"
        )
    }

    val array = root.optJSONArray("notes")
        ?: return BackupParseResult.Failure("That backup has no notes section")

    val labels = when (val parsed = parseBackupLabels(root, version)) {
        is LabelsParseResult.Success -> parsed.labels
        is LabelsParseResult.Failure -> return BackupParseResult.Failure(parsed.reason)
    }

    val audioRefMap = if (context != null) {
        when (val audioResult = restoreBackupAudio(root.optJSONObject("audio"), context)) {
            is AudioRestoreResult.Success -> audioResult.refMap
            is AudioRestoreResult.Failure -> return BackupParseResult.Failure(audioResult.reason)
        }
    } else {
        emptyMap()
    }

    val parsedNotes = parseBackupNotes(array)
    val result = if (audioRefMap.isEmpty()) {
        parsedNotes
    } else {
        parsedNotes.map { note ->
            var updated = note.content
            audioRefMap.forEach { (oldRef, newRef) -> updated = updated.replace(oldRef, newRef) }
            if (updated == note.content) note else note.copy(content = updated)
        }
    }
    if (result.isEmpty() && labels.isEmpty()) {
        return BackupParseResult.Failure("That backup contains no notes")
    }
    return BackupParseResult.Success(result, labels)
}

@Suppress("ReturnCount") // Fail without dropping any label metadata.
private fun parseBackupLabels(root: JSONObject, version: Int): LabelsParseResult {
    val labelArray = root.optJSONArray("labels")
    if (labelArray == null && (root.has("labels") || version >= LABELS_BACKUP_VERSION)) {
        return LabelsParseResult.Failure("That backup has an invalid labels section")
    }
    val labels = mutableListOf<Label>()
    if (labelArray == null) return LabelsParseResult.Success(labels)

    for (i in 0 until labelArray.length()) {
        when (val parsed = parseBackupLabel(labelArray.optJSONObject(i), labels)) {
            is LabelParseResult.Success -> labels.add(parsed.label)
            is LabelParseResult.Failure -> return LabelsParseResult.Failure(parsed.reason)
        }
    }
    return LabelsParseResult.Success(labels)
}

@Suppress("ReturnCount") // Report invalid fields rather than silently accepting a partial label.
private fun parseBackupLabel(obj: JSONObject?, existing: List<Label>): LabelParseResult {
    if (obj == null) return LabelParseResult.Failure("That backup contains invalid label data")
    val rawName = obj.optString("name", "")
    val name = rawName
    if (name.isBlank() || name != name.trim() || name.length > Label.MAX_NAME_LENGTH) {
        return LabelParseResult.Failure("That backup contains an invalid label name")
    }
    if (existing.any { it.name.equals(name, ignoreCase = true) }) {
        return LabelParseResult.Failure("That backup contains duplicate labels")
    }
    val color = when (val rawColor = obj.opt("color")) {
        null, JSONObject.NULL -> null
        is Number -> rawColor.toLong()
        else -> return LabelParseResult.Failure("That backup contains an invalid label color")
    }
    val description = when (val rawDescription = obj.opt("description")) {
        null, JSONObject.NULL -> null
        is String -> rawDescription
        else -> return LabelParseResult.Failure("That backup contains an invalid label description")
    }
    if (description != null && description.length > Label.MAX_DESCRIPTION_LENGTH) {
        return LabelParseResult.Failure("That backup contains an oversized label description")
    }
    return LabelParseResult.Success(
        Label(name = name, color = color, description = Label.sanitizeDescription(description))
    )
}

private fun parseBackupNotes(array: JSONArray): List<Note> =
    (0 until array.length()).mapNotNull { index ->
        array.optJSONObject(index)?.let(::parseBackupNote)
    }

private fun parseBackupNote(obj: JSONObject): Note =
    Note(
        title = obj.optString("title"),
        content = obj.optString("content"),
        date = obj.optString("date"),
        colorIndex = obj.optInt("colorIndex"),
        isPinned = obj.optBoolean("isPinned"),
        inArchive = obj.optBoolean("inArchive"),
        tags = parseBackupTags(obj),
        reminderTime = if (obj.isNull("reminderTime")) null else obj.optLong("reminderTime"),
        createdAt = obj.optLong("createdAt"),
        updatedAt = obj.optLong("updatedAt")
    )

private fun parseBackupTags(obj: JSONObject): List<String> {
    val tagArray = obj.optJSONArray("tags") ?: return emptyList()
    // Keep the existing normalization order so long tags are not truncated into another label.
    return (0 until tagArray.length())
        .map { index -> tagArray.optString(index) }
        .map { it.replace("#", "").trim().take(MAX_BACKUP_TAG_LENGTH).trim() }
        .filter { it.isNotBlank() }
}

private sealed interface AudioRestoreResult {
    data class Success(val refMap: Map<String, String>) : AudioRestoreResult
    data class Failure(val reason: String) : AudioRestoreResult
}

private val BACKUP_VOICE_NAME_REGEX = Regex("voice-[0-9]+[.](m4a|webm|ogg|wav)")

private fun allocateUniqueVoiceFile(voiceFolder: File, existing: File): File {
    val ext = existing.extension.ifBlank { "m4a" }
    var stamp = System.currentTimeMillis()
    var candidate = File(voiceFolder, "voice-$stamp.$ext")
    while (candidate.exists()) {
        stamp++
        candidate = File(voiceFolder, "voice-$stamp.$ext")
    }
    return candidate
}

@Suppress("ReturnCount")
private fun restoreSingleAudioEntry(
    ref: String,
    entry: JSONObject,
    voiceFolder: File,
    refMap: MutableMap<String, String>
): String? {
    val relative = ref.removePrefix(MediaNotes.PREFIX).trim()
    val fileName = File(relative).name
    if (!fileName.matches(BACKUP_VOICE_NAME_REGEX)) return null
    val base64 = entry.optString("base64")
    if (base64.isBlank()) return null

    val bytes = try {
        Base64.decode(base64, Base64.DEFAULT)
    } catch (_: IllegalArgumentException) {
        return "Failed to decode backup audio: $fileName"
    }
    if (bytes.isEmpty()) return null

    val existing = File(voiceFolder, fileName)
    if (existing.isFile && runCatching { existing.readBytes().contentEquals(bytes) }.getOrDefault(false)) {
        return null
    }
    val target = if (!existing.exists()) {
        existing
    } else {
        allocateUniqueVoiceFile(voiceFolder, existing).also {
            refMap[ref] = "${MediaNotes.PREFIX}voice/${it.name}"
        }
    }
    return try {
        target.writeBytes(bytes)
        val peaks = entry.optString("peaks")
        if (peaks.isNotBlank()) {
            File(voiceFolder, target.nameWithoutExtension + ".peaks").writeText(peaks)
        }
        null
    } catch (_: IOException) {
        target.delete()
        "Failed to restore backup audio: $fileName"
    }
}

private fun restoreBackupAudio(audioObj: JSONObject?, context: Context): AudioRestoreResult {
    if (audioObj == null || audioObj.length() == 0) return AudioRestoreResult.Success(emptyMap())
    val voiceFolder = File(context.filesDir, "voice").apply { mkdirs() }
    val refMap = mutableMapOf<String, String>()
    var failure: String? = null
    val keys = audioObj.keys()
    while (keys.hasNext() && failure == null) {
        val ref = keys.next()
        if (!ref.startsWith(MediaNotes.PREFIX)) continue
        val entry = audioObj.optJSONObject(ref) ?: continue
        failure = restoreSingleAudioEntry(ref, entry, voiceFolder, refMap)
    }
    return failure?.let { AudioRestoreResult.Failure(it) } ?: AudioRestoreResult.Success(refMap)
}
