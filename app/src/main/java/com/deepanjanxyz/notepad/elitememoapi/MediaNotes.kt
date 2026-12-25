package com.deepanjanxyz.notepad.elitememoapi

import android.content.Context
import android.net.Uri
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Represents an ordered block inside a note body so multiple voice notes coexist with text. */
sealed interface NoteContentBlock {
    data class TextBlock(val text: String) : NoteContentBlock
    data class AudioBlock(val reference: String) : NoteContentBlock
}

/**
 * Turns recordings made by the companion into inline note blocks.
 *
 * The companion hands back a content URI with a read grant rather than raw bytes because binder
 * replies are capped near 1 MB. Audio bytes and optional real waveform peaks are copied into this
 * app's own private storage — no storage or microphone permission is added to the main app.
 */
class MediaNotes(private val context: Context) {

    fun storeRecording(payloadJson: String): String? {
        val payload = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        val folder = File(context.filesDir, VOICE_FOLDER).apply { mkdirs() }
        val baseName = "voice-${System.currentTimeMillis()}"
        val target = File(folder, "$baseName.m4a")

        val stored = when {
            payload.optString("uri").isNotEmpty() -> copyFromUri(payload.optString("uri"), target)
            payload.optString("base64").isNotEmpty() -> writeInline(payload.optString("base64"), target)
            else -> null
        } ?: return null

        savePeaksSidecar(folder, baseName, payload.optJSONArray("peaks"))
        return reference(stored)
    }

    private fun savePeaksSidecar(folder: File, baseName: String, peaksArray: JSONArray?) {
        if (peaksArray == null || peaksArray.length() == 0) return
        val values = buildList {
            for (i in 0 until peaksArray.length()) {
                add(peaksArray.optInt(i, 0).coerceIn(0, 100))
            }
        }
        try {
            File(folder, "$baseName.peaks").writeText(values.joinToString(","))
        } catch (_: Exception) {}
    }

    /** Copies the companion's content URI into this app's files, keeping the original bytes. */
    private fun copyFromUri(uri: String, target: File): File? {
        val copied = runCatching {
            context.contentResolver.openInputStream(Uri.parse(uri)).use { input ->
                if (input == null) return@use false
                target.outputStream().use { output -> input.copyTo(output) }
                true
            }
        }.getOrDefault(false)
        return target.takeIf { copied && it.length() > 0L }
    }

    private fun writeInline(base64: String, target: File): File? {
        val bytes = runCatching {
            android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
        }.getOrNull() ?: return null
        return runCatching {
            target.writeBytes(bytes)
            target
        }.getOrNull()
    }

    /** Stores browser-recorded audio handed off via a companion FileProvider content URI. */
    fun storeUploadedAudioFromUri(
        uriString: String,
        mimeHint: String = "",
        peaksArray: JSONArray? = null
    ): String? {
        if (uriString.isBlank()) return null
        val bytes = runCatching {
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use { it.readBytes() }
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        val ext = detectAudioExtension(bytes, mimeHint)
        val folder = File(context.filesDir, VOICE_FOLDER).apply { mkdirs() }
        val baseName = "voice-${System.currentTimeMillis()}"
        val target = File(folder, "$baseName.$ext")
        return runCatching {
            target.writeBytes(bytes)
            if (target.length() > 0L) {
                savePeaksSidecar(folder, baseName, peaksArray)
                reference(target)
            } else {
                null
            }
        }.getOrNull()
    }

    /** Stores browser-recorded audio bytes using the file's real container extension (.m4a/.webm/.ogg/.wav). */
    fun storeUploadedAudio(
        base64: String,
        mimeHint: String = "",
        peaksArray: JSONArray? = null
    ): String? {
        if (base64.isBlank()) return null
        val bytes = runCatching {
            android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        val ext = detectAudioExtension(bytes, mimeHint)
        val folder = File(context.filesDir, VOICE_FOLDER).apply { mkdirs() }
        val baseName = "voice-${System.currentTimeMillis()}"
        val target = File(folder, "$baseName.$ext")
        return runCatching {
            target.writeBytes(bytes)
            if (target.length() > 0L) {
                savePeaksSidecar(folder, baseName, peaksArray)
                reference(target)
            } else {
                null
            }
        }.getOrNull()
    }

    /** Returns the proper MIME type for a stored [AUDIO_V1] reference. */
    fun mimeTypeFor(audioRef: String): String = when {
        audioRef.endsWith(".wav", ignoreCase = true) -> "audio/wav"
        audioRef.endsWith(".webm", ignoreCase = true) -> "audio/webm"
        audioRef.endsWith(".ogg", ignoreCase = true) -> "audio/ogg"
        else -> "audio/mp4"
    }

    private fun detectAudioExtension(bytes: ByteArray, mimeHint: String): String {
        // RIFF / WAVE header: "RIFF....WAVE"
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
        ) {
            return "wav"
        }
        // EBML / WebM header: 0x1A 0x45 0xDF 0xA3
        if (bytes.size >= 4 &&
            bytes[0] == 0x1A.toByte() &&
            bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() &&
            bytes[3] == 0xA3.toByte()
        ) {
            return "webm"
        }
        // Ogg header: "OggS"
        if (bytes.size >= 4 &&
            bytes[0] == 'O'.code.toByte() &&
            bytes[1] == 'g'.code.toByte() &&
            bytes[2] == 'g'.code.toByte() &&
            bytes[3] == 'S'.code.toByte()
        ) {
            return "ogg"
        }
        // ISO BMFF / MP4 / M4A: "ftyp" at offset 4
        if (bytes.size >= 8 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) {
            return "m4a"
        }
        return when {
            mimeHint.contains("wav", ignoreCase = true) -> "wav"
            mimeHint.contains("webm", ignoreCase = true) -> "webm"
            mimeHint.contains("ogg", ignoreCase = true) -> "ogg"
            else -> "m4a"
        }
    }

    /** Reads a stored voice note as base64 for browser playback (capped below Binder limits). */
    fun readAudioBase64(audioRef: String, maxBytes: Int = 700_000): String? {
        val file = fileFor(context, audioRef) ?: return null
        if (!file.isFile || file.length() <= 0L || file.length() > maxBytes) return null
        return runCatching {
            android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun reference(file: File): String = "$PREFIX$VOICE_FOLDER/${file.name}"

    companion object {
        private const val COMPANION_PACKAGE = "com.deepanjanxyz.notepad.core"
        private const val CAPTURE_ACTIVITY =
            "com.deepanjanxyz.notepad.core.media.MediaPromptActivity"

        /** Starts the companion's capture screen from this app's foreground context. */
        fun captureIntent(kind: String): android.content.Intent =
            android.content.Intent().apply {
                setClassName(COMPANION_PACKAGE, CAPTURE_ACTIVITY)
                putExtra("kind", kind)
            }

        const val PREFIX = "[AUDIO_V1]"
        private const val VOICE_FOLDER = "voice"

        private val referencePattern = Regex(Regex.escape(PREFIX) + "$VOICE_FOLDER/voice-[0-9]+[.](m4a|webm|ogg|wav)")

        /** Splits a legacy leading audio reference from the note text, preserving non-audio bodies. */
        internal fun splitBody(content: String): Pair<String?, String> {
            val firstLine = content.substringBefore('\n')
            if (!referencePattern.matches(firstLine)) return null to content
            return firstLine to content.substringAfter('\n', "").removePrefix("\n")
        }

        /** Removes every inline audio reference line from a note body for clean preview rendering. */
        fun stripAudioMarkers(content: String): String {
            if (!content.contains(PREFIX)) return content
            val filtered = content
                .split('\n')
                .filterNot { referencePattern.matches(it.trim()) }
            return filtered.joinToString("\n").trimStart('\n')
        }

        /** Parses a note body into ordered text and inline audio blocks without losing text. */
        fun parseBlocks(content: String): List<NoteContentBlock> {
            if (content.isEmpty()) return emptyList()
            val blocks = mutableListOf<NoteContentBlock>()
            val textBuffer = mutableListOf<String>()
            fun flushText() {
                if (textBuffer.isNotEmpty()) {
                    blocks.add(NoteContentBlock.TextBlock(textBuffer.joinToString("\n")))
                    textBuffer.clear()
                }
            }
            content.split('\n').forEach { line ->
                val trimmed = line.trim()
                if (referencePattern.matches(trimmed)) {
                    flushText()
                    blocks.add(NoteContentBlock.AudioBlock(trimmed))
                } else {
                    textBuffer.add(line)
                }
            }
            flushText()
            return blocks
        }

        /** Serializes ordered text and inline audio blocks back into a lossless note body. */
        fun serializeBlocks(blocks: List<NoteContentBlock>): String =
            blocks.joinToString("\n") { block ->
                when (block) {
                    is NoteContentBlock.TextBlock -> block.text
                    is NoteContentBlock.AudioBlock -> block.reference
                }
            }

        /**
         * Repositions an audio block to [targetIndex] without splitting or losing existing text.
         */
        fun moveBlock(
            blocks: List<NoteContentBlock>,
            fromIndex: Int,
            targetIndex: Int
        ): List<NoteContentBlock> {
            if (fromIndex !in blocks.indices || targetIndex !in blocks.indices || fromIndex == targetIndex) {
                return blocks
            }
            val mutable = blocks.toMutableList()
            val moved = mutable.removeAt(fromIndex)
            mutable.add(targetIndex, moved)
            return mutable
        }

        /** Inserts an audio reference cleanly between lines without overwriting any text. */
        fun insertAudioAtLine(content: String, lineIndex: Int, audioRef: String): String {
            if (!referencePattern.matches(audioRef.trim())) return content
            val lines = if (content.isEmpty()) mutableListOf() else content.split('\n').toMutableList()
            val safeIndex = lineIndex.coerceIn(0, lines.size)
            lines.add(safeIndex, audioRef.trim())
            return lines.joinToString("\n")
        }

        /** Returns every independent audio reference stored inside a note body. */
        fun extractAllAudioRefs(content: String): List<String> =
            parseBlocks(content).mapNotNull { (it as? NoteContentBlock.AudioBlock)?.reference }

        fun isAudio(content: String): Boolean =
            content.startsWith(PREFIX) || extractAllAudioRefs(content).isNotEmpty()

        /** Loads saved normalized waveform peaks (0f..1f) recorded by the companion, if present. */
        fun loadPeaks(context: Context, audioRef: String): List<Float> {
            val file = fileFor(context, audioRef) ?: return emptyList()
            val sidecar = File(file.parentFile, file.nameWithoutExtension + ".peaks")
            if (!sidecar.isFile) return emptyList()
            return runCatching {
                sidecar.readText()
                    .split(',')
                    .mapNotNull { it.trim().toIntOrNull()?.coerceIn(0, 100)?.div(100f) }
            }.getOrDefault(emptyList())
        }

        /** The audio file a reference points at, or null when missing. */
        fun fileFor(context: Context, content: String): File? {
            val trimmed = content.trim()
            val ref = when {
                referencePattern.matches(trimmed) -> trimmed
                trimmed.startsWith(PREFIX) -> trimmed.substringBefore('\n').trim()
                else -> extractAllAudioRefs(trimmed).firstOrNull().orEmpty()
            }
            val relative = if (ref.startsWith(PREFIX)) ref.removePrefix(PREFIX).trim() else ""
            if (relative.isEmpty()) return null
            return File(context.filesDir, relative).takeIf { it.isFile }
        }
    }
}
