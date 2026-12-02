package com.deepanjanxyz.notepad.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class EncryptedBackupFileTest {

    @Test
    fun boundedReadAcceptsTheLimitAndRejectsTheNextByte() {
        assertEquals(
            4,
            EncryptedBackupFile.readBounded(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), 4)?.size
        )
        assertEquals(
            null,
            EncryptedBackupFile.readBounded(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), 3)
        )
    }

    @Test
    fun writesRejectFilesLargerThanTheImportLimit() {
        EncryptedBackupFile.validateWriteSize(EncryptedBackupFile.MAX_BYTES)
        assertThrows(IOException::class.java) {
            EncryptedBackupFile.validateWriteSize(EncryptedBackupFile.MAX_BYTES + 1)
        }
    }

    @Test
    fun aTakenTimestampNameRetriesWithNumberedSuffix() {
        var attempts = 0
        val name = EncryptedBackupFile.createWithUniqueName {
            attempts++
            attempts == 3
        }

        assertEquals(3, attempts)
        assertTrue(name.endsWith("-2${EncryptedBackup.FILE_SUFFIX}"))
    }
}
