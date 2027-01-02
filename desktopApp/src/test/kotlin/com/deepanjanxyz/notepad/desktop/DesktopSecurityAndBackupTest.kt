package com.deepanjanxyz.notepad.desktop

import com.deepanjanxyz.notepad.desktop.data.DesktopBackupManager
import com.deepanjanxyz.notepad.desktop.sync.CompanionSyncEngine
import com.deepanjanxyz.notepad.desktop.sync.ConflictPopupOwner
import com.deepanjanxyz.notepad.desktop.sync.NoteSyncConflict
import com.deepanjanxyz.notepad.desktop.sync.RemoteNoteSnapshot
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.security.CompanionConnectionMode
import com.deepanjanxyz.notepad.desktop.data.AppLockConfig
import com.deepanjanxyz.notepad.domain.security.CompanionSyncConfig
import com.deepanjanxyz.notepad.domain.security.SavedPeerDevice
import com.deepanjanxyz.notepad.domain.security.SharedEncryptedBackup
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSecurityAndBackupTest {

    @Test
    fun encryptedBackupRoundTripAndWrongPassword() {
        val sampleJson = """{"format":"elite-memo-backup","notes":[{"id":1,"title":"Secret","content":"Locked note"}]}"""
        val encrypted = SharedEncryptedBackup.encrypt(sampleJson, "correct-horse-99")
        assertTrue(SharedEncryptedBackup.isEncrypted(encrypted))

        val ok = SharedEncryptedBackup.decrypt(encrypted, "correct-horse-99")
        assertTrue(ok is SharedEncryptedBackup.ReadResult.Success)
        assertEquals(sampleJson, (ok as SharedEncryptedBackup.ReadResult.Success).json)

        val wrong = SharedEncryptedBackup.decrypt(encrypted, "wrong-pass")
        assertTrue(wrong is SharedEncryptedBackup.ReadResult.WrongPassword)
    }

    @Test
    fun passwordProofVerificationWorksWithoutPlaintext() {
        val (saltHex, proofHex) = SharedEncryptedBackup.createPasswordProof("my-sync-pass")
        assertTrue(saltHex.isNotBlank())
        assertTrue(proofHex.isNotBlank())
        assertTrue(SharedEncryptedBackup.verifyPasswordProof("my-sync-pass", saltHex, proofHex))
        assertFalse(SharedEncryptedBackup.verifyPasswordProof("other-pass", saltHex, proofHex))
    }

    @Test
    fun savedConnectionRequiresPasswordWhileUnsavedCanSkip() {
        val savedEmpty = CompanionSyncConfig(connectionMode = CompanionConnectionMode.SAVED)
        assertFalse(savedEmpty.canSave(""))
        assertFalse(savedEmpty.canSave("123"))
        assertTrue(savedEmpty.canSave("1234"))

        val (salt, proof) = SharedEncryptedBackup.createPasswordProof("paired-pass")
        val savedWithProof = savedEmpty.copy(passwordSaltHex = salt, passwordProofHex = proof)
        assertTrue(savedWithProof.canSave(""))

        val unsaved = CompanionSyncConfig(connectionMode = CompanionConnectionMode.UNSAVED)
        assertTrue(unsaved.canSave(""))
    }

    @Test
    fun backupManagerExportsAndImportsPlainAndEncryptedFiles() {
        val tempDir = Files.createTempDirectory("emp-backup-test").toFile()
        val notes = listOf(
            Note(id = 7, title = "Alpha", content = "Hello desktop", colorIndex = 4, tags = listOf("Work"))
        )
        val plainFile = DesktopBackupManager.exportPlainJson(notes, tempDir.resolve(SharedEncryptedBackup.PLAIN_BACKUP_FILE_NAME))
        val restoredPlain = DesktopBackupManager.importBackup(plainFile, "").getOrThrow()
        assertEquals(1, restoredPlain.size)
        assertEquals("Alpha", restoredPlain.first().title)

        val encFile = DesktopBackupManager.exportEncryptedBackup(notes, "backup-1234", tempDir.resolve("test.empbackup"))
        assertTrue(DesktopBackupManager.importBackup(encFile, "bad-pass").isFailure)
        val restoredEnc = DesktopBackupManager.importBackup(encFile, "backup-1234").getOrThrow()
        assertEquals(1, restoredEnc.size)
        assertEquals("Hello desktop", restoredEnc.first().content)
        tempDir.deleteRecursively()
    }

    @Test
    fun keepBothCreatesPreservedConflictCopy() {
        val local = Note(id = 10, title = "Plan", content = "Desktop newer text", tags = listOf("Work"), updatedAt = 2000L)
        val remote = RemoteNoteSnapshot(
            id = "r1",
            title = "Plan",
            content = "Companion older text",
            updatedAt = 1000L,
            colorIndex = 3,
            pinned = false,
            archived = false,
            tags = listOf("Mobile")
        )
        val conflict = NoteSyncConflict(local, remote, ConflictPopupOwner.SHOW_ON_DESKTOP)
        val copy = CompanionSyncEngine.buildConflictCopyNote(conflict, now = 3000L)
        assertEquals(0L, copy.id)
        assertEquals("Plan (Conflict copy)", copy.title)
        assertEquals("Companion older text", copy.content)
        assertEquals(listOf("Work", "Mobile"), copy.tags)
    }

    @Test
    fun savedPeerDeviceRetainsProofUntilChangedAndAppLockVerifies() {
        val (salt, proof) = SharedEncryptedBackup.createPasswordProof("peer-secret-1")
        val peer = SavedPeerDevice(
            id = "https://192.168.1.50:8443",
            name = "Deepanjan Phone",
            endpoint = "https://192.168.1.50:8443",
            passwordSaltHex = salt,
            passwordProofHex = proof
        )
        val cfg = CompanionSyncConfig(enabled = true, connectionMode = CompanionConnectionMode.SAVED).upsertPeer(peer)
        assertEquals(1, cfg.savedPeers.size)
        assertTrue(cfg.savedPeers.first().matchesPassword("peer-secret-1"))
        assertFalse(cfg.savedPeers.first().matchesPassword("wrong-pass"))

        val (lockSalt, lockProof) = SharedEncryptedBackup.createPasswordProof("app-lock-99")
        val lock = AppLockConfig(enabled = true, saltHex = lockSalt, proofHex = lockProof)
        assertTrue(lock.matches("app-lock-99"))
        assertFalse(lock.matches("nope"))
    }
}
