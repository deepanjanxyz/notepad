package com.deepanjanxyz.notepad.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deepanjanxyz.notepad.domain.util.MarkdownLineParser
import com.deepanjanxyz.notepad.domain.util.NoteLineBlock

/**
 * Compact Markdown/checklist/bullet renderer for note cards.
 * Eliminates raw `- [ ]` / clipped lines and renders clean Android-style ticks.
 */
@Composable
fun DesktopMarkdownCardPreview(
    content: String,
    textColor: Color,
    mutedColor: Color,
    accentColor: Color,
    maxBlocks: Int = 6,
    onToggleChecklist: ((lineIndex: Int) -> Unit)? = null
) {
    val blocks = remember(content) {
        MarkdownLineParser.parse(content).filterNot { it is NoteLineBlock.Blank }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        blocks.take(maxBlocks).forEach { block ->
            MarkdownBlockRow(
                block = block,
                textColor = textColor,
                mutedColor = mutedColor,
                accentColor = accentColor,
                compact = true,
                onToggleChecklist = onToggleChecklist
            )
        }
        if (blocks.size > maxBlocks) {
            Text(
                text = "+${blocks.size - maxBlocks} more lines…",
                style = MaterialTheme.typography.labelSmall,
                color = mutedColor.copy(alpha = 0.78f)
            )
        }
    }
}

/**
 * Full scrollable interactive Markdown, checklist, and bullet renderer for the editor pane.
 */
@Composable
fun DesktopMarkdownEditorPreview(
    content: String,
    textColor: Color,
    mutedColor: Color,
    accentColor: Color,
    onToggleChecklist: (lineIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val blocks = remember(content) { MarkdownLineParser.parse(content) }
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier.verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (blocks.isEmpty()) {
            Text(
                text = "Nothing to preview yet. Switch to Edit or tap a toolbar button below.",
                style = MaterialTheme.typography.bodyLarge,
                color = mutedColor.copy(alpha = 0.7f)
            )
        } else {
            blocks.forEach { block ->
                MarkdownBlockRow(
                    block = block,
                    textColor = textColor,
                    mutedColor = mutedColor,
                    accentColor = accentColor,
                    compact = false,
                    onToggleChecklist = onToggleChecklist
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MarkdownBlockRow(
    block: NoteLineBlock,
    textColor: Color,
    mutedColor: Color,
    accentColor: Color,
    compact: Boolean,
    onToggleChecklist: ((lineIndex: Int) -> Unit)?
) {
    val codeBg = textColor.copy(alpha = 0.11f)
    when (block) {
        is NoteLineBlock.Blank -> Spacer(Modifier.height(if (compact) 2.dp else 6.dp))

        is NoteLineBlock.Heading -> {
            val style = when (block.level) {
                1 -> if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.headlineSmall
                2 -> if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleLarge
                else -> MaterialTheme.typography.titleMedium
            }.copy(fontWeight = FontWeight.Bold, color = textColor)
            Text(
                text = parseInlineMarkdown(block.text, codeBg),
                style = style,
                maxLines = if (compact) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }

        is NoteLineBlock.Checklist -> {
            val boxSize = if (compact) 16.dp else 20.dp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .then(
                        if (onToggleChecklist != null) {
                            Modifier.clickable { onToggleChecklist(block.lineIndex) }
                        } else {
                            Modifier
                        }
                    )
                    .padding(vertical = if (compact) 1.dp else 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(boxSize)
                        .clip(RoundedCornerShape(if (compact) 4.dp else 5.dp))
                        .background(if (block.checked) accentColor else Color.Transparent)
                        .border(
                            width = 1.6.dp,
                            color = if (block.checked) accentColor else mutedColor.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(if (compact) 4.dp else 5.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (block.checked) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Checked",
                            tint = Color.White,
                            modifier = Modifier.size(if (compact) 12.dp else 14.dp)
                        )
                    }
                }
                Spacer(Modifier.width(if (compact) 8.dp else 10.dp))
                val baseStyle = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(
                    color = if (block.checked) mutedColor.copy(alpha = 0.78f) else textColor,
                    textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
                    lineHeight = if (compact) 18.sp else 24.sp
                )
                Text(
                    text = parseInlineMarkdown(block.text, codeBg),
                    style = baseStyle,
                    maxLines = if (compact) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is NoteLineBlock.Bullet -> {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 1.dp else 2.dp)
            ) {
                Text(
                    text = "•",
                    style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(end = if (compact) 6.dp else 8.dp, top = 0.dp)
                )
                Text(
                    text = parseInlineMarkdown(block.text, codeBg),
                    style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(
                        color = textColor,
                        lineHeight = if (compact) 18.sp else 24.sp
                    ),
                    maxLines = if (compact) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is NoteLineBlock.Numbered -> {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth().padding(vertical = if (compact) 1.dp else 2.dp)
            ) {
                Text(
                    text = block.marker,
                    style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.padding(end = if (compact) 6.dp else 8.dp)
                )
                Text(
                    text = parseInlineMarkdown(block.text, codeBg),
                    style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(
                        color = textColor,
                        lineHeight = if (compact) 18.sp else 24.sp
                    ),
                    maxLines = if (compact) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        is NoteLineBlock.Quote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(textColor.copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp, vertical = if (compact) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(if (compact) 16.dp else 22.dp)
                        .background(accentColor, RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = parseInlineMarkdown(block.text, codeBg),
                    style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(
                        color = mutedColor,
                        fontStyle = FontStyle.Italic
                    ),
                    maxLines = if (compact) 1 else Int.MAX_VALUE,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        is NoteLineBlock.Paragraph -> {
            Text(
                text = parseInlineMarkdown(block.text, codeBg),
                style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(
                    color = if (compact) mutedColor else textColor,
                    lineHeight = if (compact) 18.sp else 24.sp
                ),
                maxLines = if (compact) 2 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Lightweight inline Markdown parser supporting **bold**, *italic*, ~~strike~~, and `code`.
 */
private fun parseInlineMarkdown(raw: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < raw.length) {
        when {
            raw.startsWith("**", i) -> {
                val end = raw.indexOf("**", i + 2)
                if (end != -1) {
                    val inner = raw.substring(i + 2, end)
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(inner)
                    pop()
                    i = end + 2
                } else {
                    append('*')
                    i++
                }
            }
            raw.startsWith("~~", i) -> {
                val end = raw.indexOf("~~", i + 2)
                if (end != -1) {
                    val inner = raw.substring(i + 2, end)
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(inner)
                    pop()
                    i = end + 2
                } else {
                    append('~')
                    i++
                }
            }
            raw[i] == '`' -> {
                val end = raw.indexOf('`', i + 1)
                if (end != -1) {
                    val inner = raw.substring(i + 1, end)
                    pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg))
                    append(inner)
                    pop()
                    i = end + 1
                } else {
                    append('`')
                    i++
                }
            }
            raw[i] == '*' -> {
                val end = raw.indexOf('*', i + 1)
                if (end != -1) {
                    val inner = raw.substring(i + 1, end)
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(inner)
                    pop()
                    i = end + 1
                } else {
                    append('*')
                    i++
                }
            }
            else -> {
                append(raw[i])
                i++
            }
        }
    }
}
