package com.deepanjanxyz.notepad.backup

import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.model.Note
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class EncryptedBackupTest {

    private val payload = """
        {"app":"Elite Memo Pro","version":2,"notes":[
          {"title":"Private","content":"a secret note","tags":["work"],"reminderTime":123}
        ]}
    """.trimIndent()

    @Test
    fun anEncryptedFileRoundTripsWithTheRightPassword() {
        val encrypted = EncryptedBackup.encrypt(payload, "1234")

        assertTrue(EncryptedBackup.isEncrypted(encrypted))
        val result = EncryptedBackup.decrypt(encrypted, "1234")

        assertTrue(result is EncryptedBackup.ReadResult.Success)
        assertTrue((result as EncryptedBackup.ReadResult.Success).json == payload)
    }

    @Test
    fun anEncryptedBackupRestoresLabelAppearanceAndDescription() {
        val label = Label(name = "Work", color = 0xFF336699L, description = "Projects")
        val plaintext = buildBackupJson(listOf(Note(title = "Task", tags = listOf("Work"))), listOf(label))

        val decrypted = EncryptedBackup.decrypt(EncryptedBackup.encrypt(plaintext, "1234"), "1234")

        assertTrue(decrypted is EncryptedBackup.ReadResult.Success)
        val parsed = parseBackupJson((decrypted as EncryptedBackup.ReadResult.Success).json)
        assertTrue(parsed is BackupParseResult.Success)
        assertTrue((parsed as BackupParseResult.Success).labels.contains(label))
    }

    @Test
    fun thePlaintextIsNotVisibleInTheFile() {
        val encrypted = EncryptedBackup.encrypt(payload, "1234")

        assertFalse(encrypted.toString(Charsets.ISO_8859_1).contains("a secret note"))
        assertFalse(encrypted.toString(Charsets.ISO_8859_1).contains("\"Private\""))
    }

    @Test
    fun theWrongPasswordDoesNotOpenTheFile() {
        val encrypted = EncryptedBackup.encrypt(payload, "1234")

        assertSame(
            EncryptedBackup.ReadResult.WrongPassword,
            EncryptedBackup.decrypt(encrypted, "4321")
        )
    }

    @Test
    fun aNormalJsonBackupIsReportedAsNotEncrypted() {
        val normalBackup = "{\"app\":\"Elite Memo Pro\",\"version\":2,\"notes\":[]}"

        assertSame(
            EncryptedBackup.ReadResult.NotEncrypted,
            EncryptedBackup.decrypt(normalBackup.toByteArray(), "1234")
        )
    }

    @Test
    fun aTruncatedFileDoesNotOpen() {
        val encrypted = EncryptedBackup.encrypt(payload, "1234")
        val truncated = encrypted.copyOf(encrypted.size - 4)

        assertSame(
            EncryptedBackup.ReadResult.WrongPassword,
            EncryptedBackup.decrypt(truncated, "1234")
        )
    }

    @Test
    fun aChangedHeaderDoesNotOpen() {
        val encrypted = EncryptedBackup.encrypt(payload, "1234")
        val tampered = encrypted.copyOf()
        // The salt is inside the authenticated header, so changing it must invalidate the file.
        tampered[20] = (tampered[20] + 1).toByte()

        assertSame(
            EncryptedBackup.ReadResult.WrongPassword,
            EncryptedBackup.decrypt(tampered, "1234")
        )
    }

    @Test
    fun everyExportUsesAFreshSaltAndIv() {
        val first = EncryptedBackup.encrypt(payload, "1234")
        val second = EncryptedBackup.encrypt(payload, "1234")

        assertFalse(first.contentEquals(second))
    }

    @Test
    fun aPasswordShorterThanTheMinimumIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            EncryptedBackup.encrypt(payload, "123")
        }
    }

    @Test
    fun everyExportNameIsDifferent() {
        val first = EncryptedBackup.newFileName(now = 0L, index = 0)
        val second = EncryptedBackup.newFileName(now = 0L, index = 1)

        assertTrue(first.endsWith(EncryptedBackup.FILE_SUFFIX))
        assertTrue(second.endsWith(EncryptedBackup.FILE_SUFFIX))
        assertNotEquals(first, second)
        assertTrue(second.contains("-1"))
    }
}
