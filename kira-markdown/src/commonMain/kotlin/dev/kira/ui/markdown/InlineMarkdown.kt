package dev.kira.ui.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.sp

// Matches LTR numeric deltas/currencies/ratios inside Arabic RTL prose (e.g. +3,685 / -4,136, $44,788.24, -12.5%)
private val RTL_LTR_NUMERIC_SPAN_REGEX = Regex("""^[+\-$€£]\d[\d,./:%+\-\s]*(?:\d|%)""")

fun formatInlineMarkdown(
    text: String,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color,
    paragraphIsRtl: Boolean = isFirstStrongRtl(text),
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                    append(formatInlineMarkdown(text.substring(i + 2, end), codeBg, codeFg, linkColor, paragraphIsRtl))
                    pop()
                    i = end + 2
                } else {
                    append('*')
                    i++
                }
            }
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i + 2) {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    append(formatInlineMarkdown(text.substring(i + 2, end), codeBg, codeFg, linkColor, paragraphIsRtl))
                    pop()
                    i = end + 2
                } else {
                    append('~')
                    i++
                }
            }
            text[i] == '*' && (i + 1 < text.length && !text[i + 1].isWhitespace()) -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1 && !text[end - 1].isWhitespace()) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(formatInlineMarkdown(text.substring(i + 1, end), codeBg, codeFg, linkColor, paragraphIsRtl))
                    pop()
                    i = end + 1
                } else {
                    append('*')
                    i++
                }
            }
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = text.substring(closeBracket + 2, closeParen).trim()
                        if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
                            withLink(
                                LinkAnnotation.Url(
                                    url = url,
                                    styles = TextLinkStyles(
                                        style = SpanStyle(
                                            color = linkColor,
                                            textDecoration = TextDecoration.Underline,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    ),
                                ),
                            ) {
                                append(label)
                            }
                            i = closeParen + 1
                            continue
                        }
                    }
                }
                append('[')
                i++
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val codeText = text.substring(i + 1, end)
                    // Isolate inline code as LTR so technical identifiers & symbols never scramble
                    // surrounding RTL (Arabic) prose or flip parentheses.
                    append(LRI)
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.5.sp,
                            background = codeBg,
                            color = codeFg,
                        ),
                    )
                    append(NARROW_NBSP)
                    append(codeText)
                    append(NARROW_NBSP)
                    pop()
                    append(PDI)
                    i = end + 1
                } else {
                    append('`')
                    i++
                }
            }
            paragraphIsRtl && text[i] == '(' -> {
                val closeParen = text.indexOf(')', i + 1)
                if (closeParen > i + 1) {
                    val inner = text.substring(i + 1, closeParen)
                    val pureLtrInner = '\n' !in inner && '(' !in inner &&
                        (inner.any(::isStrongLtrChar) || inner.any(Char::isDigit)) && inner.none(::isStrongRtlChar)
                    if (pureLtrInner) {
                        append(LRI)
                        append('(')
                        append(formatInlineMarkdown(inner, codeBg, codeFg, linkColor, paragraphIsRtl = false))
                        append(')')
                        append(PDI)
                        i = closeParen + 1
                        continue
                    }
                }
                append('(')
                i++
            }
            paragraphIsRtl && (text[i] == '+' || text[i] == '-' || text[i] == '$' || text[i] == '€' || text[i] == '£') -> {
                val m = RTL_LTR_NUMERIC_SPAN_REGEX.find(text.substring(i))
                if (m != null && m.value.isNotEmpty()) {
                    append(LRI)
                    append(m.value)
                    append(PDI)
                    i += m.value.length
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when", "for", "while",
    "suspend", "private", "public", "internal", "override", "import", "package", "data", "sealed", "enum",
    "const", "let", "function", "async", "await", "export", "default", "type", "from", "true", "false", "null",
    "def", "lambda", "with", "yield", "try", "catch", "except", "finally", "throw", "raise", "new", "struct",
    "fn", "pub", "mut", "match", "impl", "use", "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE",
)

fun highlightCode(
    code: String,
    keywordColor: Color,
    stringColor: Color,
    commentColor: Color,
    numberColor: Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = code.length
    while (i < n) {
        when {
            code.startsWith("//", i) || (code[i] == '#' && (i == 0 || code[i - 1] == '\n' || code[i - 1] == ' ')) -> {
                val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                pushStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic))
                append(code.substring(i, end))
                pop()
                i = end
            }
            code[i] == '"' || code[i] == '\'' -> {
                val quote = code[i]
                var end = i + 1
                while (end < n && code[end] != quote && code[end] != '\n') {
                    if (code[end] == '\\' && end + 1 < n) end++
                    end++
                }
                if (end < n && code[end] == quote) end++
                pushStyle(SpanStyle(color = stringColor))
                append(code.substring(i, end))
                pop()
                i = end
            }
            code[i].isDigit() && (i == 0 || (!code[i - 1].isLetterOrDigit() && code[i - 1] != '_')) -> {
                var end = i
                while (end < n && (code[end].isDigit() || code[end] == '.' || code[end] == '_')) end++
                pushStyle(SpanStyle(color = numberColor))
                append(code.substring(i, end))
                pop()
                i = end
            }
            code[i].isLetter() || code[i] == '_' -> {
                var end = i
                while (end < n && (code[end].isLetterOrDigit() || code[end] == '_')) end++
                val word = code.substring(i, end)
                if (word in CODE_KEYWORDS) {
                    pushStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold))
                    append(word)
                    pop()
                } else {
                    append(word)
                }
                i = end
            }
            else -> {
                append(code[i])
                i++
            }
        }
    }
}
