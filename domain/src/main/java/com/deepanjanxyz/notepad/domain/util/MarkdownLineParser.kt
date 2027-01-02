package com.deepanjanxyz.notepad.domain.util

import kotlin.math.ceil

/**
 * Pure-JVM Markdown, checklist, and bullet-list line parser shared across
 * Android, Windows, Linux, and future macOS.
 */
sealed interface NoteLineBlock {
    val lineIndex: Int

    data class Heading(override val lineIndex: Int, val level: Int, val text: String) : NoteLineBlock
    data class Checklist(override val lineIndex: Int, val checked: Boolean, val text: String) : NoteLineBlock
    data class Bullet(override val lineIndex: Int, val text: String) : NoteLineBlock
    data class Numbered(override val lineIndex: Int, val marker: String, val text: String) : NoteLineBlock
    data class Quote(override val lineIndex: Int, val text: String) : NoteLineBlock
    data class Paragraph(override val lineIndex: Int, val text: String) : NoteLineBlock
    data class Blank(override val lineIndex: Int) : NoteLineBlock
}

data class NoteStats(
    val words: Int,
    val characters: Int,
    val lines: Int,
    val checklistTotal: Int,
    val checklistDone: Int,
    val readingMinutes: Int
)

object MarkdownLineParser {

    private val checklistCheckedRegex = Regex("""^\s*[-*•]\s*\[[xX]]\s*(.*)$""")
    private val checklistUncheckedRegex = Regex("""^\s*[-*•]\s*\[\s*]\s*(.*)$""")
    private val bulletRegex = Regex("""^\s*[-*•]\s+(.*)$""")
    private val numberedRegex = Regex("""^\s*(\d+[.)])\s+(.*)$""")
    private val headingRegex = Regex("""^(#{1,3})\s+(.*)$""")
    private val quoteRegex = Regex("""^\s*>\s?(.*)$""")

    fun parse(content: String): List<NoteLineBlock> {
        if (content.isEmpty()) return emptyList()
        return content.lines().mapIndexed { idx, rawLine ->
            when {
                rawLine.isBlank() -> NoteLineBlock.Blank(idx)
                checklistCheckedRegex.matches(rawLine) -> {
                    val text = checklistCheckedRegex.find(rawLine)!!.groupValues[1]
                    NoteLineBlock.Checklist(idx, checked = true, text = text)
                }
                checklistUncheckedRegex.matches(rawLine) -> {
                    val text = checklistUncheckedRegex.find(rawLine)!!.groupValues[1]
                    NoteLineBlock.Checklist(idx, checked = false, text = text)
                }
                headingRegex.matches(rawLine) -> {
                    val m = headingRegex.find(rawLine)!!
                    NoteLineBlock.Heading(idx, level = m.groupValues[1].length, text = m.groupValues[2])
                }
                numberedRegex.matches(rawLine) -> {
                    val m = numberedRegex.find(rawLine)!!
                    NoteLineBlock.Numbered(idx, marker = m.groupValues[1], text = m.groupValues[2])
                }
                bulletRegex.matches(rawLine) -> {
                    val text = bulletRegex.find(rawLine)!!.groupValues[1]
                    NoteLineBlock.Bullet(idx, text = text)
                }
                quoteRegex.matches(rawLine) -> {
                    val text = quoteRegex.find(rawLine)!!.groupValues[1]
                    NoteLineBlock.Quote(idx, text = text)
                }
                else -> NoteLineBlock.Paragraph(idx, rawLine)
            }
        }
    }

    /**
     * Toggles the checkbox state at [lineIndex] and optionally moves checked
     * items to the bottom of their contiguous checklist block without deleting them.
     */
    fun toggleChecklistAt(
        content: String,
        lineIndex: Int,
        moveCheckedToBottom: Boolean = true
    ): String {
        val lines = content.lines().toMutableList()
        if (lineIndex !in lines.indices) return content
        val line = lines[lineIndex]
        val checkedMatch = checklistCheckedRegex.find(line)
        val uncheckedMatch = checklistUncheckedRegex.find(line)
        lines[lineIndex] = when {
            checkedMatch != null -> "- [ ] ${checkedMatch.groupValues[1]}"
            uncheckedMatch != null -> "- [x] ${uncheckedMatch.groupValues[1]}"
            else -> line
        }
        val updated = lines.joinToString("\n")
        return if (moveCheckedToBottom) sortCheckedToBottom(updated) else updated
    }

    /**
     * Keeps unchecked checklist items above checked items inside each contiguous
     * checklist block, preserving surrounding normal text, headings, and item order.
     */
    fun sortCheckedToBottom(content: String): String {
        if (content.isEmpty()) return content
        val lines = content.lines()
        val result = ArrayList<String>(lines.size)
        var i = 0
        while (i < lines.size) {
            if (isChecklistLine(lines[i])) {
                val unchecked = mutableListOf<String>()
                val checked = mutableListOf<String>()
                while (i < lines.size && isChecklistLine(lines[i])) {
                    if (checklistCheckedRegex.matches(lines[i])) {
                        checked.add(lines[i])
                    } else {
                        unchecked.add(lines[i])
                    }
                    i++
                }
                result.addAll(unchecked)
                result.addAll(checked)
            } else {
                result.add(lines[i])
                i++
            }
        }
        return result.joinToString("\n")
    }

    /** Returns true when [line] is either a checked or unchecked checklist item. */
    fun isChecklistLine(line: String): Boolean =
        checklistCheckedRegex.matches(line) || checklistUncheckedRegex.matches(line)

    /**
     * Toggles a single line between plain text and a list marker (`checklist`, `bullet`, `numbered`)
     * so users can freely mix normal text with checklists and lists in one note.
     */
    fun toggleLineListMarker(content: String, lineIndex: Int, mode: String): String {
        val lines = content.lines().toMutableList()
        if (lines.isEmpty()) return when (mode) {
            "checklist" -> "- [ ] "
            "bullet" -> "- "
            "numbered" -> "1. "
            else -> ""
        }
        if (lineIndex !in lines.indices) return content
        val line = lines[lineIndex]
        val plain = stripListPrefix(line)
        lines[lineIndex] = when (mode) {
            "checklist" -> if (isChecklistLine(line)) plain else "- [ ] $plain"
            "bullet" -> if (bulletRegex.matches(line) && !isChecklistLine(line)) plain else "- $plain"
            "numbered" -> if (numberedRegex.matches(line)) plain else "1. $plain"
            else -> plain
        }
        return lines.joinToString("\n")
    }

    private fun stripListPrefix(line: String): String = when {
        checklistCheckedRegex.matches(line) -> checklistCheckedRegex.find(line)!!.groupValues[1]
        checklistUncheckedRegex.matches(line) -> checklistUncheckedRegex.find(line)!!.groupValues[1]
        numberedRegex.matches(line) -> numberedRegex.find(line)!!.groupValues[2]
        bulletRegex.matches(line) -> bulletRegex.find(line)!!.groupValues[1]
        else -> line
    }

    /** Computes editor footer metrics (word count, chars, checklist progress, reading time). */
    fun computeStats(content: String): NoteStats {
        val blocks = parse(content)
        val words = if (content.isBlank()) 0 else content.trim().split(Regex("""\s+""")).size
        val checklistBlocks = blocks.filterIsInstance<NoteLineBlock.Checklist>()
        val done = checklistBlocks.count { it.checked }
        val readingMinutes = if (words == 0) 0 else maxOf(1, ceil(words / 200.0).toInt())
        return NoteStats(
            words = words,
            characters = content.length,
            lines = if (content.isEmpty()) 0 else content.lines().size,
            checklistTotal = checklistBlocks.size,
            checklistDone = done,
            readingMinutes = readingMinutes
        )
    }

    /** Appends a markdown snippet on a new line when non-empty. */
    fun appendLineSnippet(content: String, snippet: String): String =
        if (content.isBlank()) snippet else "$content\n$snippet"

    /**
     * Standard Notion / Apple Notes / Obsidian Enter behavior:
     * - Empty list item exits back to plain text (`""`).
     * - Non-empty list item continues with a new empty marker of the same kind.
     * - Plain text stays plain text (`""`).
     */
    fun continueOrExitListOnEnter(currentLine: String): String = when {
        checklistCheckedRegex.matches(currentLine) -> {
            if (checklistCheckedRegex.find(currentLine)!!.groupValues[1].isBlank()) "" else "- [ ] "
        }
        checklistUncheckedRegex.matches(currentLine) -> {
            if (checklistUncheckedRegex.find(currentLine)!!.groupValues[1].isBlank()) "" else "- [ ] "
        }
        numberedRegex.matches(currentLine) -> {
            val m = numberedRegex.find(currentLine)!!
            if (m.groupValues[2].isBlank()) "" else "1. "
        }
        bulletRegex.matches(currentLine) -> {
            if (bulletRegex.find(currentLine)!!.groupValues[1].isBlank()) "" else "- "
        }
        else -> ""
    }
}