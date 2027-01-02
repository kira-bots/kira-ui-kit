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

private fun findCharInRange(text: String, target: Char, from: Int, endExclusive: Int): Int {
    for (idx in from until endExclusive) {
        if (text[idx] == target) return idx
    }
    return -1
}

/**
 * Matches inline citation wire tokens (`[doc:Spec.pdf#p2]`, `[mem:ADR-020]`, `[m:12]`)
 * starting at [index] within `[0, endExclusive)`. Returns the exclusive end index after `]` or -1.
 */
private fun matchCitationMarkerEnd(text: String, index: Int, endExclusive: Int): Int {
    val prefixLen = when {
        index + 3 < endExclusive && text[index + 1] == 'm' && text[index + 2] == ':' -> 3
        index + 5 < endExclusive && text[index + 1] == 'm' && text[index + 2] == 'e' &&
            text[index + 3] == 'm' && text[index + 4] == ':' -> 5
        index + 5 < endExclusive && text[index + 1] == 'd' && text[index + 2] == 'o' &&
            text[index + 3] == 'c' && text[index + 4] == ':' -> 5
        else -> return -1
    }
    val payloadStart = index + prefixLen
    val close = findCharInRange(text, ']', payloadStart, endExclusive)
    return if (close > payloadStart) close + 1 else -1
}

private fun needsCitationOrSpaceNormalization(text: String): Boolean {
    val n = text.length
    if (n == 0) return false
    if (text[0].isWhitespace() || text[n - 1].isWhitespace()) return true
    var prevWasSpace = false
    for (i in 0 until n) {
        val c = text[i]
        when (c) {
            '\r', '\t' -> return true
            '\n' -> {
                if (prevWasSpace) return true
                prevWasSpace = false
            }
            ' ' -> {
                if (prevWasSpace) return true
                prevWasSpace = true
            }
            '[' -> {
                if (matchCitationMarkerEnd(text, i, n) > 0) return true
                prevWasSpace = false
            }
            else -> prevWasSpace = false
        }
    }
    return false
}

/**
 * Strips inline citation wire tokens (`[doc:Spec.pdf#p2]`, `[mem:ADR-020]`, `[m:12]`) and
 * normalizes redundant horizontal spaces outside inline `` `code` `` spans.
 * Inline code spans are preserved verbatim.
 */
fun stripInlineCitationWireMarkers(text: String): String {
    if (!needsCitationOrSpaceNormalization(text)) return text
    val n = text.length
    val out = StringBuilder(n)
    var lineStart = 0
    var firstLine = true

    while (lineStart <= n) {
        var lineEnd = lineStart
        while (lineEnd < n && text[lineEnd] != '\n' && text[lineEnd] != '\r') {
            lineEnd++
        }
        if (!firstLine) out.append('\n')
        firstLine = false

        val outLineStart = out.length
        var noMoreBackticks = false
        var i = lineStart
        while (i < lineEnd) {
            val c = text[i]
            if (c == '`' && !noMoreBackticks) {
                val closeTick = findCharInRange(text, '`', i + 1, lineEnd)
                if (closeTick > i) {
                    out.append(text, i, closeTick + 1)
                    i = closeTick + 1
                    continue
                } else {
                    noMoreBackticks = true
                }
            }
            if (c == '[') {
                val markerEnd = matchCitationMarkerEnd(text, i, lineEnd)
                if (markerEnd > 0) {
                    while (out.length > outLineStart &&
                        (out[out.length - 1] == ' ' || out[out.length - 1] == '\t')
                    ) {
                        out.setLength(out.length - 1)
                    }
                    i = markerEnd
                    continue
                }
            }
            if (c == ' ' || c == '\t') {
                while (i < lineEnd && (text[i] == ' ' || text[i] == '\t')) i++
                if (out.length == outLineStart || out[out.length - 1] != ' ') {
                    out.append(' ')
                }
                continue
            }
            out.append(c)
            i++
        }
        while (out.length > outLineStart && (out[out.length - 1] == ' ' || out[out.length - 1] == '\t')) {
            out.setLength(out.length - 1)
        }

        if (lineEnd >= n) break
        lineStart = if (text[lineEnd] == '\r' && lineEnd + 1 < n && text[lineEnd + 1] == '\n') {
            lineEnd + 2
        } else {
            lineEnd + 1
        }
    }
    return out.toString().trim()
}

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

/**
 * Checks for an opening code fence (3+ backticks or 3+ tildes).
 * Returns the fence length (> 0) if valid, or 0 otherwise.
 */
private fun openingFenceLength(trimmed: String): Int {
    if (trimmed.length < 3) return 0
    val marker = trimmed[0]
    if (marker != '`' && marker != '~') return 0
    var len = 0
    while (len < trimmed.length && trimmed[len] == marker) len++
    if (len < 3) return 0
    // Per CommonMark, backtick fence info strings cannot contain backticks (avoids misparsing ```` ```code``` ````).
    if (marker == '`') {
        for (k in len until trimmed.length) {
            if (trimmed[k] == '`') return 0
        }
    }
    return len
}

private fun isClosingFence(trimmed: String, marker: Char, minLength: Int): Boolean {
    if (trimmed.length < minLength || trimmed[0] != marker) return false
    for (i in 0 until trimmed.length) {
        if (trimmed[i] != marker) return false
    }
    return true
}

private fun parseHeadingLevel(trimmed: String): Int {
    if (trimmed.isEmpty() || trimmed[0] != '#') return 0
    var count = 0
    while (count < trimmed.length && count < 6 && trimmed[count] == '#') count++
    return if (count in 1..6 && count < trimmed.length && trimmed[count] == ' ') count else 0
}

private fun isHorizontalRule(trimmed: String): Boolean {
    if (trimmed.length < 3) return false
    val marker = trimmed[0]
    if (marker != '-' && marker != '*' && marker != '_') return false
    var count = 0
    for (i in 0 until trimmed.length) {
        val c = trimmed[i]
        when {
            c == marker -> count++
            c.isWhitespace() -> Unit
            else -> return false
        }
    }
    return count >= 3
}

/**
 * Checks whether [trimmed] is a GFM table delimiter row (e.g. `| --- | :---: |`, `--- | ---`, or `| - |`).
 */
private fun isTableSeparator(trimmed: String): Boolean {
    val n = trimmed.length
    if (n < 3) return false
    val start = if (trimmed[0] == '|') 1 else 0
    val end = if (trimmed[n - 1] == '|') n - 1 else n
    if (start >= end) return false

    var cellCount = 0
    var hasPipe = trimmed[0] == '|' || trimmed[n - 1] == '|'
    var i = start
    while (i <= end) {
        var cellEnd = i
        while (cellEnd < end && trimmed[cellEnd] != '|') cellEnd++
        if (cellEnd < end) hasPipe = true

        var cs = i
        var ce = cellEnd
        while (cs < ce && (trimmed[cs] == ' ' || trimmed[cs] == '\t')) cs++
        while (ce > cs && (trimmed[ce - 1] == ' ' || trimmed[ce - 1] == '\t')) ce--
        if (cs >= ce) return false
        if (trimmed[cs] == ':') cs++
        if (ce > cs && trimmed[ce - 1] == ':') ce--
        if (cs >= ce) return false
        for (k in cs until ce) {
            if (trimmed[k] != '-') return false
        }
        cellCount++
        i = cellEnd + 1
    }
    return hasPipe && cellCount >= 1
}

/**
 * Parses an ordered list item (`1. text`, up to 3 digits).
 * Returns the index where the item text starts (after `N.` and whitespace), or -1 if not an ordered item.
 */
private fun orderedItemTextStart(trimmed: String): Int {
    val n = trimmed.length
    if (n < 3 || trimmed[0] !in '0'..'9') return -1
    var digits = 0
    while (digits < n && digits < 3 && trimmed[digits] in '0'..'9') digits++
    if (digits == 0 || digits >= n || trimmed[digits] != '.') return -1
    var ws = digits + 1
    if (ws >= n || !trimmed[ws].isWhitespace()) return -1
    while (ws < n && trimmed[ws].isWhitespace()) ws++
    return ws
}

private fun splitTableRow(line: String): List<String> {
    val trimmed = line.trim()
    val start = if (trimmed.startsWith('|')) 1 else 0
    val end = if (trimmed.length > start && trimmed.endsWith('|') &&
        (trimmed.length < 2 || trimmed[trimmed.length - 2] != '\\')
    ) {
        trimmed.length - 1
    } else {
        trimmed.length
    }
    val cells = mutableListOf<String>()
    val cellBuf = StringBuilder()
    var inCode = false
    var i = start
    while (i < end) {
        val c = trimmed[i]
        when {
            c == '\\' && i + 1 < end && trimmed[i + 1] == '|' && !inCode -> {
                cellBuf.append('|')
                i += 2
            }
            c == '`' -> {
                inCode = !inCode
                cellBuf.append(c)
                i++
            }
            c == '|' && !inCode -> {
                cells += stripInlineCitationWireMarkers(cellBuf.toString().trim())
                cellBuf.clear()
                i++
            }
            else -> {
                cellBuf.append(c)
                i++
            }
        }
    }
    cells += stripInlineCitationWireMarkers(cellBuf.toString().trim())
    return cells
}

fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = raw.lines()
    var i = 0
    val paraBuf = StringBuilder()

    fun flushPara() {
        if (paraBuf.isEmpty()) return
        val text = stripInlineCitationWireMarkers(paraBuf.toString())
        if (text.isNotEmpty()) blocks += MarkdownBlock.Paragraph(text)
        paraBuf.clear()
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        val fenceLen = openingFenceLength(trimmed)
        if (fenceLen > 0) {
            flushPara()
            val fenceChar = trimmed[0]
            val lang = trimmed.substring(fenceLen).trim()
            val codeBuf = StringBuilder()
            i++
            while (i < lines.size && !isClosingFence(lines[i].trim(), fenceChar, fenceLen)) {
                if (codeBuf.isNotEmpty()) codeBuf.append('\n')
                codeBuf.append(lines[i])
                i++
            }
            blocks += MarkdownBlock.Code(lang.ifBlank { "code" }, codeBuf.toString())
            if (i < lines.size) i++
            continue
        }

        val headingLevel = parseHeadingLevel(trimmed)
        if (headingLevel > 0) {
            flushPara()
            val headingText = stripInlineCitationWireMarkers(trimmed.substring(headingLevel + 1).trim())
            if (headingText.isNotEmpty()) blocks += MarkdownBlock.Heading(headingLevel, headingText)
            i++
        } else if (isHorizontalRule(trimmed)) {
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
        } else if (trimmed.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim())) {
            flushPara()
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowTrimmed = lines[i].trim()
                if (rowTrimmed.isEmpty() || !rowTrimmed.contains('|')) break
                rows += splitTableRow(lines[i])
                i++
            }
            blocks += MarkdownBlock.Table(headers, rows.toList())
        } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
            flushPara()
            val bulletText = stripInlineCitationWireMarkers(trimmed.substring(2).trim())
            if (bulletText.isNotEmpty()) blocks += MarkdownBlock.Bullet(bulletText, indentLevel = leadingIndentLevel(line))
            i++
        } else {
            val orderedStart = orderedItemTextStart(trimmed)
            if (orderedStart > 0) {
                flushPara()
                val dotIndex = trimmed.indexOf('.')
                val number = trimmed.substring(0, dotIndex)
                val itemText = stripInlineCitationWireMarkers(trimmed.substring(orderedStart).trim())
                if (itemText.isNotEmpty()) {
                    blocks += MarkdownBlock.OrderedItem(
                        number = number,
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
    }
    flushPara()
    return blocks
}
