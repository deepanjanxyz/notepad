package com.deepanjanxyz.notepad.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchivedPinMemoryTest {

    @Test
    fun `undoing one batch leaves the other batch's snapshot alone`() {
        val memory = ArchivedPinMemory()
        memory.remember(listOf(1L to true))
        memory.remember(listOf(2L to false))

        assertEquals(listOf(1L), memory.pinnedToRestore(listOf(1L)))
        assertEquals(emptyList<Long>(), memory.pinnedToRestore(listOf(2L)))

        memory.forget(listOf(2L))

        assertEquals(listOf(1L), memory.pinnedToRestore(listOf(1L)))
    }

    @Test
    fun `undoing the older batch first still re-pins only that note`() {
        val memory = ArchivedPinMemory()
        memory.remember(listOf(1L to true))
        memory.remember(listOf(2L to true))

        assertEquals(listOf(1L), memory.pinnedToRestore(listOf(1L)))
        memory.forget(listOf(1L))
        assertEquals(listOf(2L), memory.pinnedToRestore(listOf(2L)))
    }

    @Test
    fun `an unpinned note is not re-pinned by undo`() {
        val memory = ArchivedPinMemory()
        memory.remember(listOf(7L to false))

        assertTrue(memory.pinnedToRestore(listOf(7L)).isEmpty())
    }

    @Test
    fun `forgetting a batch drops only that batch`() {
        val memory = ArchivedPinMemory()
        memory.remember(listOf(1L to true, 2L to true, 3L to true))

        memory.forget(listOf(2L))

        assertEquals(2, memory.size)
        assertEquals(listOf(1L, 3L), memory.pinnedToRestore(listOf(1L, 2L, 3L)))
    }

    @Test
    fun `archiving the same note again keeps the newer state`() {
        val memory = ArchivedPinMemory()
        memory.remember(listOf(5L to true))
        memory.remember(listOf(5L to false))

        assertTrue(memory.pinnedToRestore(listOf(5L)).isEmpty())
    }
}
