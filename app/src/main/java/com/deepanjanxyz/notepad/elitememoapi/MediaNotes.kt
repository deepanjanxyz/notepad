package com.deepanjanxyz.notepad.elitememoapi

import android.content.Context
import android.net.Uri
import java.io.File
import org.json.JSONObject

/**
 * Turns a recording made by the companion into a note body.
 *
 * The companion hands back a content URI with a read grant rather than the bytes, because a
 * binder reply is capped near 1 MB. The stream is copied here unchanged, so the recording keeps
 * its original quality, and it is stored in this app's own files - no storage permission needed.
 */
class MediaNotes(private val context: Context) {

    fun storeRecording(payloadJson: String): String? {
        val payload = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        val folder = File(context.filesDir, VOICE_FOLDER).apply { mkdirs() }
        val target = File(folder, "voice-${System.currentTimeMillis()}.m4a")

        val stored = when {
            payload.optString("uri").isNotEmpty() -> copyFromUri(payload.optString("uri"), target)
            payload.optString("base64").isNotEmpty() -> writeInline(payload.optString("base64"), target)
            else -> null
        }
        return stored?.let { reference(it) }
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

    private fun reference(file: File): String = "$PREFIX${VOICE_FOLDER}/${file.name}"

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

        private val referencePattern = Regex(Regex.escape(PREFIX) + "$VOICE_FOLDER/voice-[0-9]+[.]m4a")

        /** Splits a stored audio reference from the note text, preserving non-audio bodies. */
        internal fun splitBody(content: String): Pair<String?, String> {
            val firstLine = content.substringBefore('\n')
            if (!referencePattern.matches(firstLine)) return null to content
            return firstLine to content.substringAfter('\n', "").removePrefix("\n")
        }

        fun isAudio(content: String): Boolean = content.startsWith(PREFIX)

        /** The file a note body points at, or null when it is not an audio note. */
        fun fileFor(context: Context, content: String): File? {
            val relative = if (isAudio(content)) {
                content.removePrefix(PREFIX).substringBefore('\n').trim()
            } else {
                ""
            }
            if (relative.isEmpty()) return null
            return File(context.filesDir, relative).takeIf { it.isFile }
        }
    }
}
