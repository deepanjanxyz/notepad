package com.deepanjanxyz.notepad.domain.usecase.label

import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.repository.NoteRepository
import kotlinx.coroutines.flow.Flow

/** Streams all stored labels with their optional colour and description metadata. */
class GetLabelDetailsUseCase(private val repository: NoteRepository) {
    operator fun invoke(): Flow<List<Label>> = repository.getLabelDetails()
}
