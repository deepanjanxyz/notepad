package com.deepanjanxyz.notepad.ui.components

import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.model.Note

internal fun associatedLabelDescriptionsForNote(note: Note, labelDetails: List<Label>): List<Label> =
    note.tags.distinct().mapNotNull { tag ->
        labelDetails.firstOrNull { it.name.equals(tag, ignoreCase = true) }
            ?.takeIf { !it.description.isNullOrBlank() }
    }
