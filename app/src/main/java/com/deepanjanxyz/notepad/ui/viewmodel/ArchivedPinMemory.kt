package com.deepanjanxyz.notepad.ui.viewmodel

/**
 * Remembers whether each archived note was pinned, so an Undo can put the pin back.
 *
 * Kept per note rather than per batch: two archives can be waiting for their own Undo at the
 * same time, and neither may overwrite or clear the other's snapshot. An entry lives until the
 * archive's Undo is taken or its snackbar closes, so nothing accumulates.
 */
internal class ArchivedPinMemory {

    private val pinnedByNote = mutableMapOf<Long, Boolean>()

    /** Records whether each of [notes] was pinned, just before it is archived. */
    fun remember(notes: List<Pair<Long, Boolean>>) {
        notes.forEach { (id, isPinned) -> pinnedByNote[id] = isPinned }
    }

    /** The notes among [ids] that were pinned before they were archived. */
    fun pinnedToRestore(ids: List<Long>): List<Long> =
        ids.filter { pinnedByNote[it] == true }

    /** Drops what is remembered about [ids], whether or not they were restored. */
    fun forget(ids: List<Long>) {
        ids.forEach { pinnedByNote.remove(it) }
    }

    /** How many notes still hold a remembered state. */
    val size: Int
        get() = pinnedByNote.size
}
