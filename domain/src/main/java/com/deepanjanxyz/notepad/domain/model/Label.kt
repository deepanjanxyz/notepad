package com.deepanjanxyz.notepad.domain.model

/**
 * A user-defined label attached to notes.
 *
 * [color] holds an optional 32-bit ARGB colour value, and [description] holds
 * an optional note displayed when a user long-presses a label chip.
 */
data class Label(
    val id: Long = 0,
    val name: String,
    val color: Long? = null,
    val description: String? = null
) {
    companion object {
        const val MAX_NAME_LENGTH = 30
        const val MAX_DESCRIPTION_LENGTH = 5_000

        /** Normalizes a label name by stripping `#` and commas, trimming, and capping length. */
        fun sanitizeName(raw: String): String =
            raw.replace("#", "").replace(",", "").trim().take(MAX_NAME_LENGTH).trim()

        /** Normalizes an optional label description, returning null when blank. */
        fun sanitizeDescription(raw: String?): String? =
            raw?.trim()?.take(MAX_DESCRIPTION_LENGTH)?.trim()?.ifEmpty { null }
    }
}
