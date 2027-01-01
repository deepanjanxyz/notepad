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

data class CompanionSyncConfig(
    val enabled: Boolean = false,
    val autoSync: Boolean = false,
    val connectionMode: CompanionConnectionMode = CompanionConnectionMode.UNSAVED,
    val endpoint: String = "https://192.168.1.25:8443",
    val passwordSaltHex: String = "",
    val passwordProofHex: String = ""
) {
    val hasSavedPassword: Boolean
        get() = passwordSaltHex.isNotBlank() && passwordProofHex.isNotBlank()

    /** Enforces mandatory password when saving a companion connection. */
    fun canSave(passwordInput: String): Boolean = when (connectionMode) {
        CompanionConnectionMode.SAVED ->
            hasSavedPassword || passwordInput.length >= SharedEncryptedBackup.MIN_PASSWORD_LENGTH
        CompanionConnectionMode.UNSAVED -> true
    }
}
