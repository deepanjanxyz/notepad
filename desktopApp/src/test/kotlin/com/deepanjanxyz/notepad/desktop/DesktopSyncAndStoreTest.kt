package com.deepanjanxyz.notepad.desktop

import com.deepanjanxyz.notepad.desktop.data.DesktopJsonCodec
import com.deepanjanxyz.notepad.desktop.data.DesktopNoteStore
import com.deepanjanxyz.notepad.desktop.sync.CompanionSyncEngine
import com.deepanjanxyz.notepad.desktop.sync.ConflictPopupOwner
import com.deepanjanxyz.notepad.desktop.sync.RemoteNoteSnapshot
import com.deepanjanxyz.notepad.domain.model.Note
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSyncAndStoreTest {

    @Test
    fun desktopStorePersistsAndReloadsNotesAcrossInstances() = runBlocking {
        val tmp = File.createTempFile("elitememo-store-test-", ".json")
        tmp.delete()
        try {
            val store1 = DesktopNoteStore(storageFile = tmp, seedDemoIfEmpty = false)
            val id = store1.insertOrUpdate(
                Note(
                    title = "Sync Plan",
                    content = "Line 1\nLine 2 \"quoted\"",
                    colorIndex = 7,
                    tags = listOf("Work", "Sync")
                )
            )
            store1.togglePin(id, true)
            store1.insertLabel("Work")

            val store2 = DesktopNoteStore(storageFile = tmp, seedDemoIfEmpty = false)
            val loaded = store2.getAllNotes().first()
            assertEquals(1, loaded.size)
            assertEquals("Sync Plan", loaded.first().title)
            assertEquals("Line 1\nLine 2 \"quoted\"", loaded.first().content)
            assertEquals(7, loaded.first().colorIndex)
            assertTrue(loaded.first().isPinned)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun conflictPopupAppearsOnWhicheverSideHasNewestUpdate() {
        val newerLocal = Note(
            id = 1L,
            title = "Shopping List",
            content = "Milk, Eggs, Coffee",
            updatedAt = 2_000L
        )
        val olderRemote = RemoteNoteSnapshot(
            id = "r1",
            title = "Shopping List",
            content = "Milk",
            updatedAt = 1_000L,
            colorIndex = 0,
            pinned = false,
            archived = false,
            tags = emptyList()
        )
        val planDesktopNewer = CompanionSyncEngine.computeSyncPlan(listOf(newerLocal), listOf(olderRemote))
        assertEquals(1, planDesktopNewer.conflictsForDesktopPopup.size)
        assertEquals(ConflictPopupOwner.SHOW_ON_DESKTOP, planDesktopNewer.conflictsForDesktopPopup.first().popupOwner)
        assertTrue(planDesktopNewer.conflictsDeferredToCompanion.isEmpty())

        val olderLocal = newerLocal.copy(updatedAt = 1_000L)
        val newerRemote = olderRemote.copy(updatedAt = 3_000L)
        val planCompanionNewer = CompanionSyncEngine.computeSyncPlan(listOf(olderLocal), listOf(newerRemote))
        assertTrue(planCompanionNewer.conflictsForDesktopPopup.isEmpty())
        assertEquals(1, planCompanionNewer.conflictsDeferredToCompanion.size)
        assertEquals(ConflictPopupOwner.SHOW_ON_COMPANION, planCompanionNewer.conflictsDeferredToCompanion.first().popupOwner)
    }

    @Test
    fun parseRemoteNotesMatchesEliteMemoProApiDtoShape() {
        val json = """
            {
              "editable": true,
              "notes": [
                {
                  "id": "42",
                  "title": "LAN Note",
                  "label": "Work",
                  "updatedAt": 1735689600000,
                  "colorIndex": 5,
                  "pinned": true,
                  "archived": false,
                  "tags": "Work, Sync",
                  "preview": "Hello from Android companion"
                }
              ]
            }
        """.trimIndent()
        val parsed = CompanionSyncEngine.parseRemoteNotes(json)
        assertEquals(1, parsed.size)
        assertEquals("42", parsed.first().id)
        assertEquals("LAN Note", parsed.first().title)
        assertEquals(listOf("Work", "Sync"), parsed.first().tags)
        assertEquals(5, parsed.first().colorIndex)
        assertTrue(parsed.first().pinned)
    }

    @Test
    fun jsonCodecRoundTripsSpecialCharacters() {
        val raw = "Hello\n\"World\" \\ Tab:\tUnicode: বাংলা"
        val quoted = DesktopJsonCodec.quote(raw)
        assertEquals(raw, DesktopJsonCodec.parse(quoted))
    }
}
