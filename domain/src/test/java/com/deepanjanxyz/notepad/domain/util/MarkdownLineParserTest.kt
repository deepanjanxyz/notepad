package com.deepanjanxyz.notepad.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownLineParserTest {

    @Test
    fun parsesHeadingsChecklistsBulletsAndNumbers() {
        val sample = """
            # Main Title
            ## Sub Title
            - [x] Done task
            - [ ] Pending task
            - Bullet item
            1. First item
            > Quoted note
            Plain paragraph
        """.trimIndent()

        val blocks = MarkdownLineParser.parse(sample)
        assertTrue(blocks[0] is NoteLineBlock.Heading && (blocks[0] as NoteLineBlock.Heading).level == 1)
        assertTrue(blocks[1] is NoteLineBlock.Heading && (blocks[1] as NoteLineBlock.Heading).level == 2)
        assertTrue(blocks[2] is NoteLineBlock.Checklist && (blocks[2] as NoteLineBlock.Checklist).checked)
        assertTrue(blocks[3] is NoteLineBlock.Checklist && !(blocks[3] as NoteLineBlock.Checklist).checked)
        assertTrue(blocks[4] is NoteLineBlock.Bullet)
        assertTrue(blocks[5] is NoteLineBlock.Numbered)
        assertTrue(blocks[6] is NoteLineBlock.Quote)
        assertTrue(blocks[7] is NoteLineBlock.Paragraph)
    }

    @Test
    fun toggleChecklistFlipsTargetLineOnly() {
        val sample = "- [ ] First\n- [x] Second\nPlain"
        val afterFirst = MarkdownLineParser.toggleChecklistAt(sample, 0)
        assertEquals("- [x] First\n- [x] Second\nPlain", afterFirst)
        val afterSecond = MarkdownLineParser.toggleChecklistAt(afterFirst, 1)
        assertEquals("- [ ] Second\n- [x] First\nPlain", afterSecond)
    }

    @Test
    fun computesWordCharAndChecklistStats() {
        val sample = "- [x] Ship Windows UI\n- [ ] Test Linux sync\nHello world"
        val stats = MarkdownLineParser.computeStats(sample)
        assertEquals(2, stats.checklistTotal)
        assertEquals(1, stats.checklistDone)
        assertTrue(stats.words >= 8)
        assertEquals(1, stats.readingMinutes)
    }

    @Test
    fun toggleChecklistMovesCheckedItemToBottomOfBlock() {
        val input = "Morning notes\n- [ ] Task A\n- [ ] Task B\n- [ ] Task C\nEvening notes"
        val updated = MarkdownLineParser.toggleChecklistAt(input, 1, moveCheckedToBottom = true)
        assertEquals(
            "Morning notes\n- [ ] Task B\n- [ ] Task C\n- [x] Task A\nEvening notes",
            updated
        )
    }

    @Test
    fun toggleLineListMarkerConvertsOnlyTargetLine() {
        val input = "Intro paragraph\nBuy milk\nClosing thought"
        assertEquals(
            "Intro paragraph\n- [ ] Buy milk\nClosing thought",
            MarkdownLineParser.toggleLineListMarker(input, 1, "checklist")
        )
        assertEquals(
            "Intro paragraph\n- Buy milk\nClosing thought",
            MarkdownLineParser.toggleLineListMarker(input, 1, "bullet")
        )
        assertEquals(
            "Intro paragraph\n1. Buy milk\nClosing thought",
            MarkdownLineParser.toggleLineListMarker(input, 1, "numbered")
        )
    }

    @Test
    fun continueOrExitListOnEnterFollowsStandardUx() {
        assertEquals("- [ ] ", MarkdownLineParser.continueOrExitListOnEnter("- [ ] Buy milk"))
        assertEquals("", MarkdownLineParser.continueOrExitListOnEnter("- [ ] "))
        assertEquals("- ", MarkdownLineParser.continueOrExitListOnEnter("- Item"))
        assertEquals("", MarkdownLineParser.continueOrExitListOnEnter("- "))
        assertEquals("1. ", MarkdownLineParser.continueOrExitListOnEnter("1. First"))
        assertEquals("", MarkdownLineParser.continueOrExitListOnEnter("1. "))
        assertEquals("", MarkdownLineParser.continueOrExitListOnEnter("Normal paragraph"))
    }
}
