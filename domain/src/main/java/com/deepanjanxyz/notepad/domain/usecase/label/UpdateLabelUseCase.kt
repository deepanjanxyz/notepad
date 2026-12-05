package com.deepanjanxyz.notepad.domain.usecase.label

import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.repository.NoteRepository

/** Updates a label's name, optional colour, and optional description atomically. */
class UpdateLabelUseCase(private val repository: NoteRepository) {
    suspend operator fun invoke(
        oldName: String,
        newName: String,
        color: Long?,
        description: String?
    ) {
        val cleanName = Label.sanitizeName(newName)
        if (cleanName.isNotBlank()) {
            repository.updateLabel(
                oldName = oldName,
                newName = cleanName,
                color = color,
                description = Label.sanitizeDescription(description)
            )
        }
    }
}
