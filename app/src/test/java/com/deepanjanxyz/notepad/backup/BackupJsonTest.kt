package com.deepanjanxyz.notepad.backup

import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.domain.model.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupJsonTest {

    @Test
    fun noteAndLabelMetadataRoundTrip() {
        val note = Note(title = "Project", content = "Details", tags = listOf("Work"))
        val labels = listOf(
            Label(name = "Work", color = 0xFF336699L, description = "Projects and tasks"),
            Label(name = "Work,Legacy", description = "Existing legacy name"),
            Label(name = "Personal")
        )

        val parsed = parseBackupJson(buildBackupJson(listOf(note), labels))

        assertTrue(parsed is BackupParseResult.Success)
        parsed as BackupParseResult.Success
        assertEquals(listOf("Project"), parsed.notes.map { it.title })
        assertEquals(labels, parsed.labels)
    }

    @Test
    fun legacyBackupsWithoutLabelsStillRestoreNotes() {
        val json = """
            {"app":"Elite Memo Pro","version":2,"notes":[
              {"title":"Older note","content":"kept","tags":["Work"]}
            ]}
        """.trimIndent()

        val parsed = parseBackupJson(json)

        assertTrue(parsed is BackupParseResult.Success)
        parsed as BackupParseResult.Success
        assertEquals("Older note", parsed.notes.single().title)
        assertTrue(parsed.labels.isEmpty())
    }

    @Test
    fun aBackupCanContainLabelsWithoutNotes() {
        val backup = buildBackupJson(
            notes = emptyList(),
            labels = listOf(Label(name = "Work", color = 0xFF123456L, description = "Keep this"))
        )

        val parsed = parseBackupJson(backup)

        assertTrue(parsed is BackupParseResult.Success)
        parsed as BackupParseResult.Success
        assertTrue(parsed.notes.isEmpty())
        assertEquals("Keep this", parsed.labels.single().description)
    }
}
