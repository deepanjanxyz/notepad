package com.deepanjanxyz.notepad.elitememoapi

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaNotesTest {
    @Test
    fun `valid references load with and without note text`() {
        val reference = "[AUDIO_V1]voice/voice-1760000000000.m4a"
        assertEquals(reference to "", MediaNotes.splitBody(reference))
        val text = "First line\nSecond line"
        assertEquals(reference to text, MediaNotes.splitBody("$reference\n\n$text"))
    }

    @Test
    fun `invalid references preserve the entire note body`() {
        val invalidHeaders = listOf(
            "[AUDIO_V1]",
            "[AUDIO_V1]voice/voice-123",
            "[AUDIO_V1]voice/voice-123.m4a trailing text",
            "[AUDIO_V1]other/voice-123.m4a"
        )
        for (header in invalidHeaders) {
            val body = "$header\nFirst line\n\nSecond paragraph"
            assertEquals(null to body, MediaNotes.splitBody(body))
        }
    }
}
