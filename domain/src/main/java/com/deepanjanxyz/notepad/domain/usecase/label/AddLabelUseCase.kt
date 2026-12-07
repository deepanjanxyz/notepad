package com.deepanjanxyz.notepad.domain.usecase.label

import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.repository.NoteRepository

/** Creates a label with optional colour and description after normalizing its fields. */
class AddLabelUseCase(private val repository: NoteRepository) {
    suspend operator fun invoke(
        labelName: String,
        color: Long? = null,
        description: String? = null
    ) {
        val trimmed = Label.sanitizeName(labelName)
        if (trimmed.isNotBlank()) {
            val cleanDesc = Label.sanitizeDescription(description)
            if (color == null && cleanDesc == null) {
                repository.insertLabel(trimmed)
            } else {
                repository.insertLabel(trimmed, color, cleanDesc)
            }
        }
    }
}
