package com.deepanjanxyz.notepad.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Every write uses the exclusive create, so no earlier export is replaced. */
object EncryptedBackupFile {

    const val MAX_BYTES: Int = 50_000_000

    private const val READ_CHUNK = 8192
    private const val MAX_NAME_ATTEMPTS = 20
    private const val FALLBACK_NAME = "encrypted-backup"

    sealed interface ReadResult {
        data class Success(val name: String, val bytes: ByteArray) : ReadResult
        object Empty : ReadResult
        object TooLarge : ReadResult
        object Unreadable : ReadResult
    }

    @Suppress("ReturnCount", "SwallowedException") // distinct user-visible outcomes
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

    /** A numbered suffix is used when the timestamped name is already taken. */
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
