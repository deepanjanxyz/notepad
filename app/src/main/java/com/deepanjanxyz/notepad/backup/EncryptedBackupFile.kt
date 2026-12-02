package com.deepanjanxyz.notepad.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * Reading and writing encrypted backup files in the same Downloads folder as the
 * JSON backup.
 *
 * An export always asks for a new, timestamped name and creates it with
 * [DownloadsBackup.tryCreateBytes], which never replaces a file that is already
 * there. The existing JSON writer keeps its single, replaced file; this one adds
 * a new file for every export and leaves every earlier one alone.
 */
object EncryptedBackupFile {

    /** How large a picked encrypted file may be before it is refused. */
    const val MAX_BYTES: Int = 50_000_000

    private const val READ_CHUNK = 8192
    private const val MAX_NAME_ATTEMPTS = 20
    private const val FALLBACK_NAME = "encrypted-backup"

    /** What was read from the file the user picked. */
    sealed interface ReadResult {
        data class Success(val name: String, val bytes: ByteArray) : ReadResult
        object Empty : ReadResult
        object TooLarge : ReadResult
        object Unreadable : ReadResult
    }

    /**
     * Reads the picked file, refusing anything larger than [MAX_BYTES].
     *
     * `ReturnCount` and `SwallowedException` are suppressed because every early
     * return is a different, user-visible outcome - an unreadable file, an empty
     * one, one too large - and the picker's exceptions carry no extra detail the
     * message could show.
     */
    @Suppress("ReturnCount", "SwallowedException")
    fun read(context: Context, uri: Uri): ReadResult {
        val name = displayName(context, uri) ?: uri.lastPathSegment ?: FALLBACK_NAME
        val bytes: ByteArray? = try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return ReadResult.Unreadable
            stream.use { readBounded(it, MAX_BYTES) }
        } catch (error: IOException) {
            return ReadResult.Unreadable
        } catch (error: SecurityException) {
            return ReadResult.Unreadable
        }
        return when {
            bytes == null -> ReadResult.TooLarge
            bytes.isEmpty() -> ReadResult.Empty
            else -> ReadResult.Success(name, bytes)
        }
    }

    /**
     * Writes [bytes] to a brand-new file and returns its name.
     *
     * The timestamped name is only a starting point: if the folder already holds
     * that exact name, the next attempt gets a numbered suffix. The underlying
     * create call is exclusive, so a name is never reused and no earlier export is
     * overwritten.
     */
    fun writeNew(context: Context, bytes: ByteArray): String {
        DownloadsBackup.ensureFolder(context)
        repeat(MAX_NAME_ATTEMPTS) { attempt ->
            val name = EncryptedBackup.newFileName(index = attempt)
            if (DownloadsBackup.tryCreateBytes(context, bytes, name, EncryptedBackup.MIME_TYPE)) {
                return name
            }
        }
        throw IOException("Could not create a new encrypted backup file")
    }

    private fun readBounded(stream: InputStream, limit: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(READ_CHUNK)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun displayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
}
