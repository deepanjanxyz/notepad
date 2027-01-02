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

    /** Toggles the checkbox state at [lineIndex] cleanly without disturbing other lines. */
    fun toggleChecklistAt(content: String, lineIndex: Int): String {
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
        return lines.joinToString("\n")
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
}
