package com.deepanjanxyz.notepad.desktop

import com.deepanjanxyz.notepad.desktop.i18n.SharedStringTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedStringTableTest {

    @Test
    fun loadsSharedAndroidXmlForAllSupportedLanguagesIncludingLatinSpanish() {
        val tags = SharedStringTable.supportedLanguages.map { it.tag }
        assertTrue(tags.containsAll(listOf("en", "bn", "es", "es-419", "hi")))

        val enNotes = SharedStringTable.get("en", "drawer_notes", "Notes")
        val esLatamNotes = SharedStringTable.get("es-419", "drawer_notes", "Notes")
        val esLatamBackup = SharedStringTable.get("es-419", "backup_restore", "Backup & Restore")
        val fallback = SharedStringTable.get("es-419", "nonexistent_key_xyz", "Fallback Text")

        assertEquals("Notes", enNotes)
        assertEquals("Notas", esLatamNotes)
        assertTrue(esLatamBackup.contains("Respaldo", ignoreCase = true))
        assertEquals("Fallback Text", fallback)
    }
}
