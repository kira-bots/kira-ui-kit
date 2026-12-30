package dev.kira.ui.markdown

import androidx.compose.runtime.Immutable

@Immutable
sealed interface MarkdownBlock {
    @Immutable
    data class Paragraph(val text: String) : MarkdownBlock
    @Immutable
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    @Immutable
    data class Bullet(val text: String, val indentLevel: Int = 0) : MarkdownBlock
    @Immutable
    data class OrderedItem(val number: String, val text: String, val indentLevel: Int = 0) : MarkdownBlock
    @Immutable
    data class Quote(val text: String) : MarkdownBlock
    @Immutable
    data object HorizontalRule : MarkdownBlock
    @Immutable
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    @Immutable
    data class Code(val language: String, val content: String) : MarkdownBlock
}

val PREVIEWABLE_CODE_LANGS: Set<String> =
    setOf("html", "htm", "svg", "mermaid", "markdown", "md", "json", "xml", "csv")

private val ORDERED_ITEM_REGEX = Regex("""^(\d{1,3})\.\s+(.*)$""")
private val HR_REGEX = Regex("""^([-*_])(\s*\1){2,}$""")
private val TABLE_SEP_REGEX = Regex("""^\|?(\s*:?-{3,}:?\s*\|)+\s*:?-{3,}:?\s*\|?$""")
// Inline citation wire tokens (`[doc:Spec.pdf#p2]`, `[mem:ADR-020]`, `[m:12]`) stripped from prose outside fenced code blocks.
private val INLINE_CITATION_WIRE_REGEX = Regex("""[ \t]*\[(?:m|mem|doc):[^\]]+]""")
private val INLINE_MULTI_SPACE_REGEX = Regex("""[ \t]{2,}""")

fun stripInlineCitationWireMarkers(text: String): String = text
    .lines()
    .joinToString("\n") { line ->
        line.replace(INLINE_CITATION_WIRE_REGEX, "")
            .replace(INLINE_MULTI_SPACE_REGEX, " ")
            .trimEnd()
    }
    .trim()

private fun leadingIndentLevel(line: String): Int {
    var spaces = 0
    for (c in line) {
        when (c) {
            ' ' -> spaces++
            '\t' -> spaces += 2
            else -> break
        }
    }
    return (spaces / 2).coerceIn(0, 3)
}

private fun splitTableRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split("|").map { stripInlineCitationWireMarkers(it.trim()) }

fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = raw.lines()
    var i = 0
    val paraBuf = StringBuilder()

    fun flushPara() {
        val text = stripInlineCitationWireMarkers(paraBuf.toString())
        if (text.isNotEmpty()) blocks += MarkdownBlock.Paragraph(text)
        paraBuf.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            flushPara()
            val lang = trimmed.removePrefix("```").trim()
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            blocks += MarkdownBlock.Code(lang.ifBlank { "code" }, codeBuf.toString())
            if (i < lines.size) i++
        } else if (trimmed.startsWith("# ") || trimmed.startsWith("## ") || trimmed.startsWith("### ") || trimmed.startsWith("#### ")) {
            flushPara()
            val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 4)
            val headingText = stripInlineCitationWireMarkers(trimmed.drop(level).trim())
            if (headingText.isNotEmpty()) blocks += MarkdownBlock.Heading(level, headingText)
            i++
        } else if (HR_REGEX.matches(trimmed)) {
            flushPara()
            blocks += MarkdownBlock.HorizontalRule
            i++
        } else if (trimmed.startsWith(">")) {
            flushPara()
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines += stripInlineCitationWireMarkers(lines[i].trim().removePrefix(">").trimStart())
                i++
            }
            val quoteText = quoteLines.joinToString("\n").trim()
            if (quoteText.isNotEmpty()) blocks += MarkdownBlock.Quote(quoteText)
        } else if (trimmed.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
            flushPara()
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().contains("|") && lines[i].trim().isNotEmpty()) {
                rows += splitTableRow(lines[i])
                i++
            }
            blocks += MarkdownBlock.Table(headers, rows)
        } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
            flushPara()
            val bulletText = stripInlineCitationWireMarkers(trimmed.drop(2).trim())
            if (bulletText.isNotEmpty()) blocks += MarkdownBlock.Bullet(bulletText, indentLevel = leadingIndentLevel(line))
            i++
        } else if (ORDERED_ITEM_REGEX.matches(trimmed)) {
            flushPara()
            val match = ORDERED_ITEM_REGEX.matchEntire(trimmed)!!
            val itemText = stripInlineCitationWireMarkers(match.groupValues[2].trim())
            if (itemText.isNotEmpty()) {
                blocks += MarkdownBlock.OrderedItem(
                    number = match.groupValues[1],
                    text = itemText,
                    indentLevel = leadingIndentLevel(line),
                )
            }
            i++
        } else if (trimmed.isEmpty()) {
            flushPara()
            i++
        } else {
            if (paraBuf.isNotEmpty()) paraBuf.append('\n')
            paraBuf.append(line)
            i++
        }
    }
    flushPara()
    return blocks
}
