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

    @Test
    fun legacyOffsetsMoveWithoutExposingStyleFooter() {
        val header = "[AUDIO_V1]voice/voice-123.wav\n"
        val start = header.length
        val doc = decodeAudioBody("${header}Text\n---RICH_STYLES_V1---\nB:$start,${start + 4}\nH1:1")
        assertEquals("Text", doc.text)
        assertEquals(0, doc.inlineSpans.single().start)
        assertEquals(4, doc.inlineSpans.single().end)
        assertEquals(0, doc.blockSpans.single().lineIndex)
    }

    @Test
    fun onlyRecordingsAfterEditedLinesMove() {
        val positions = mapOf("first" to 0, "last" to 2)
        val moved = adjustAudioLines(positions, "one\ntwo", "one\nnew\ntwo")
        assertEquals(mapOf("first" to 0, "last" to 3), moved)
        assertEquals(positions, adjustAudioLines(moved, "one\nnew\ntwo", "one\ntwo"))
    }
}
