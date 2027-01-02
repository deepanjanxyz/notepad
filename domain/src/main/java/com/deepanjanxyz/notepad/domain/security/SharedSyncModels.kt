package com.deepanjanxyz.notepad.domain.security

/**
 * Shared sync security & conflict resolution contract across Android, Windows,
 * Linux, and future macOS.
 */
enum class CompanionConnectionMode {
    /** Saved connection: password is mandatory and verified via encrypted proof. */
    SAVED,

    /** Unsaved connection: password can be skipped, always prompts before overwriting. */
    UNSAVED
}

/** Resolution chosen by the user on the device holding the newest version. */
enum class SyncConflictResolution {
    KEEP_LOCAL,
    USE_REMOTE,
    KEEP_BOTH
}

/**
 * Saved paired peer device (Android companion, Windows, Linux, or macOS).
 * Stores ONLY a non-reversible salted PBKDF2 proof — never a plaintext password.
 */
data class SavedPeerDevice(
    val id: String,
    val name: String,
    val endpoint: String,
    val passwordSaltHex: String,
    val passwordProofHex: String,
    val autoSync: Boolean = true,
    val lastPairedAt: Long = 0L
) {
    val hasSavedPassword: Boolean
        get() = passwordSaltHex.isNotBlank() && passwordProofHex.isNotBlank()

    fun matchesPassword(password: String): Boolean =
        SharedEncryptedBackup.verifyPasswordProof(password, passwordSaltHex, passwordProofHex)
}

data class CompanionSyncConfig(
    val enabled: Boolean = false,
    val autoSync: Boolean = false,
    val connectionMode: CompanionConnectionMode = CompanionConnectionMode.UNSAVED,
    val endpoint: String = "https://192.168.1.25:8443",
    val deviceName: String = "Elite Memo Desktop",
    val passwordSaltHex: String = "",
    val passwordProofHex: String = "",
    val savedPeers: List<SavedPeerDevice> = emptyList()
) {
    val hasSavedPassword: Boolean
        get() = passwordSaltHex.isNotBlank() && passwordProofHex.isNotBlank()

    /** Enforces mandatory password when saving a companion connection. */
    fun canSave(passwordInput: String): Boolean = when (connectionMode) {
        CompanionConnectionMode.SAVED ->
            hasSavedPassword || passwordInput.length >= SharedEncryptedBackup.MIN_PASSWORD_LENGTH
        CompanionConnectionMode.UNSAVED -> true
    }

    /** Upserts a saved peer device while keeping its password proof until changed. */
    fun upsertPeer(peer: SavedPeerDevice): CompanionSyncConfig {
        val updated = savedPeers.filterNot { it.id == peer.id || it.endpoint == peer.endpoint } + peer
        return copy(savedPeers = updated)
    }

    fun removePeer(peerId: String): CompanionSyncConfig =
        copy(savedPeers = savedPeers.filterNot { it.id == peerId })
}
