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
// Unanchored for zero-copy Regex.matchAt(text, i); excludes newlines so spans stay single-line.
private val RTL_LTR_NUMERIC_SPAN_REGEX = Regex("""[+\-$€£]\d(?:[\d,./:%+\- \t]*(?:\d|%))?""")
private const val MAX_INLINE_DEPTH = 8
private const val UNKNOWN_INDEX = -2

private class DelimiterWatermarks {
    var boldItalicFailedAt: Int = Int.MAX_VALUE
    var boldFailedAt: Int = Int.MAX_VALUE
    var strikeFailedAt: Int = Int.MAX_VALUE
    var italicFailedAt: Int = Int.MAX_VALUE
    var closeBracketFailedAt: Int = Int.MAX_VALUE
    var closeParenLinkFailedAt: Int = Int.MAX_VALUE
    var backtickFailedAt: Int = Int.MAX_VALUE
    var closeParenRtlFailedAt: Int = Int.MAX_VALUE
}

fun formatInlineMarkdown(
    text: String,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color,
    paragraphIsRtl: Boolean = isFirstStrongRtl(text),
): AnnotatedString = buildAnnotatedString {
    appendInlineMarkdown(
        text = text,
        start = 0,
        endExclusive = text.length,
        codeBg = codeBg,
        codeFg = codeFg,
        linkColor = linkColor,
        paragraphIsRtl = paragraphIsRtl,
        depth = 0,
        watermarks = DelimiterWatermarks(),
    )
}

private fun isPureLtrParenRange(text: String, start: Int, endExclusive: Int): Boolean {
    var hasStrongLtrOrDigit = false
    for (k in start until endExclusive) {
        val c = text[k]
        if (c == '\n' || c == '(' || isStrongRtlChar(c)) return false
        if (isStrongLtrChar(c) || c.isDigit()) hasStrongLtrOrDigit = true
    }
    return hasStrongLtrOrDigit
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    start: Int,
    endExclusive: Int,
    codeBg: Color,
    codeFg: Color,
    linkColor: Color,
    paragraphIsRtl: Boolean,
    depth: Int,
    watermarks: DelimiterWatermarks,
) {
    if (start >= endExclusive) return
    if (depth >= MAX_INLINE_DEPTH) {
        append(text, start, endExclusive)
        return
    }

    var nextBoldItalic = UNKNOWN_INDEX
    var nextBold = UNKNOWN_INDEX
    var nextStrike = UNKNOWN_INDEX
    var nextItalic = UNKNOWN_INDEX
    var nextCloseBracket = UNKNOWN_INDEX
    var nextCloseParenLink = UNKNOWN_INDEX
    var nextBacktick = UNKNOWN_INDEX
    var nextCloseParenRtl = UNKNOWN_INDEX

    var plainStart = start
    fun flushPlain(upTo: Int) {
        if (upTo > plainStart) append(text, plainStart, upTo)
    }

    var i = start
    while (i < endExclusive) {
        val c = text[i]
        when {
            c == '*' && i + 2 < endExclusive && text[i + 1] == '*' && text[i + 2] == '*' -> {
                val searchFrom = i + 3
                if (nextBoldItalic != -1 && searchFrom < watermarks.boldItalicFailedAt) {
                    if (nextBoldItalic == UNKNOWN_INDEX || nextBoldItalic < searchFrom) {
                        val found = text.indexOf("***", searchFrom)
                        if (found < 0) {
                            watermarks.boldItalicFailedAt = minOf(watermarks.boldItalicFailedAt, searchFrom)
                            nextBoldItalic = -1
                        } else if (found + 3 > endExclusive) {
                            nextBoldItalic = -1
                        } else {
                            nextBoldItalic = found
                        }
                    }
                    if (nextBoldItalic > searchFrom) {
                        val end = nextBoldItalic
                        flushPlain(i)
                        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic))
                        appendInlineMarkdown(
                            text, searchFrom, end, codeBg, codeFg, linkColor, paragraphIsRtl, depth + 1, watermarks,
                        )
                        pop()
                        i = end + 3
                        plainStart = i
                        continue
                    }
                }
                // Fall through to check `**` when `***` did not close.
                val boldFrom = i + 2
                if (nextBold != -1 && boldFrom < watermarks.boldFailedAt) {
                    if (nextBold == UNKNOWN_INDEX || nextBold < boldFrom) {
                        val found = text.indexOf("**", boldFrom)
                        if (found < 0) {
                            watermarks.boldFailedAt = minOf(watermarks.boldFailedAt, boldFrom)
                            nextBold = -1
                        } else if (found + 2 > endExclusive) {
                            nextBold = -1
                        } else {
                            nextBold = found
                        }
                    }
                    if (nextBold > boldFrom) {
                        val end = nextBold
                        flushPlain(i)
                        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                        appendInlineMarkdown(
                            text, boldFrom, end, codeBg, codeFg, linkColor, paragraphIsRtl, depth + 1, watermarks,
                        )
                        pop()
                        i = end + 2
                        plainStart = i
                        continue
                    }
                }
                i++
            }
            c == '*' && i + 1 < endExclusive && text[i + 1] == '*' -> {
                val searchFrom = i + 2
                if (nextBold != -1 && searchFrom < watermarks.boldFailedAt) {
                    if (nextBold == UNKNOWN_INDEX || nextBold < searchFrom) {
                        val found = text.indexOf("**", searchFrom)
                        if (found < 0) {
                            watermarks.boldFailedAt = minOf(watermarks.boldFailedAt, searchFrom)
                            nextBold = -1
                        } else if (found + 2 > endExclusive) {
                            nextBold = -1
                        } else {
                            nextBold = found
                        }
                    }
                    if (nextBold > searchFrom) {
                        val end = nextBold
                        flushPlain(i)
                        pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
                        appendInlineMarkdown(
                            text, searchFrom, end, codeBg, codeFg, linkColor, paragraphIsRtl, depth + 1, watermarks,
                        )
                        pop()
                        i = end + 2
                        plainStart = i
                        continue
                    }
                }
                i++
            }
            c == '~' && i + 1 < endExclusive && text[i + 1] == '~' -> {
                val searchFrom = i + 2
                if (nextStrike != -1 && searchFrom < watermarks.strikeFailedAt) {
                    if (nextStrike == UNKNOWN_INDEX || nextStrike < searchFrom) {
                        val found = text.indexOf("~~", searchFrom)
                        if (found < 0) {
                            watermarks.strikeFailedAt = minOf(watermarks.strikeFailedAt, searchFrom)
                            nextStrike = -1
                        } else if (found + 2 > endExclusive) {
                            nextStrike = -1
                        } else {
                            nextStrike = found
                        }
                    }
                    if (nextStrike > searchFrom) {
                        val end = nextStrike
                        flushPlain(i)
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        appendInlineMarkdown(
                            text, searchFrom, end, codeBg, codeFg, linkColor, paragraphIsRtl, depth + 1, watermarks,
                        )
                        pop()
                        i = end + 2
                        plainStart = i
                        continue
                    }
                }
                i++
            }
            c == '*' &&
                i + 1 < endExclusive &&
                !text[i + 1].isWhitespace() &&
                !(i > start && text[i - 1].isDigit() && text[i + 1].isDigit()) -> {
                val searchFrom = i + 1
                if (nextItalic != -1 && searchFrom < watermarks.italicFailedAt) {
                    if (nextItalic == UNKNOWN_INDEX || nextItalic < searchFrom) {
                        val found = text.indexOf('*', searchFrom)
                        if (found < 0) {
                            watermarks.italicFailedAt = minOf(watermarks.italicFailedAt, searchFrom)
                            nextItalic = -1
                        } else if (found >= endExclusive) {
                            nextItalic = -1
                        } else {
                            nextItalic = found
                        }
                    }
                    if (nextItalic > searchFrom && !text[nextItalic - 1].isWhitespace()) {
                        val end = nextItalic
                        flushPlain(i)
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        appendInlineMarkdown(
                            text, searchFrom, end, codeBg, codeFg, linkColor, paragraphIsRtl, depth + 1, watermarks,
                        )
                        pop()
                        i = end + 1
                        plainStart = i
                        continue
                    }
                }
                i++
            }
            c == '[' -> {
                val searchFrom = i + 1
                if (nextCloseBracket != -1 && searchFrom < watermarks.closeBracketFailedAt) {
                    if (nextCloseBracket == UNKNOWN_INDEX || nextCloseBracket < searchFrom) {
                        val found = text.indexOf(']', searchFrom)
                        if (found < 0) {
                            watermarks.closeBracketFailedAt = minOf(watermarks.closeBracketFailedAt, searchFrom)
                            nextCloseBracket = -1
                        } else if (found >= endExclusive) {
                            nextCloseBracket = -1
                        } else {
                            nextCloseBracket = found
                        }
                    }
                    val closeBracket = nextCloseBracket
                    if (closeBracket > searchFrom && closeBracket + 1 < endExclusive && text[closeBracket + 1] == '(') {
                        val parenFrom = closeBracket + 2
                        if (nextCloseParenLink != -1 && parenFrom < watermarks.closeParenLinkFailedAt) {
                            if (nextCloseParenLink == UNKNOWN_INDEX || nextCloseParenLink < parenFrom) {
                                val found = text.indexOf(')', parenFrom)
                                if (found < 0) {
                                    watermarks.closeParenLinkFailedAt =
                                        minOf(watermarks.closeParenLinkFailedAt, parenFrom)
                                    nextCloseParenLink = -1
                                } else if (found >= endExclusive) {
                                    nextCloseParenLink = -1
                                } else {
                                    nextCloseParenLink = found
                                }
                            }
                            val closeParen = nextCloseParenLink
                            if (closeParen > parenFrom) {
                                val url = text.substring(parenFrom, closeParen).trim()
                                if (url.startsWith("https://", ignoreCase = true) ||
                                    url.startsWith("http://", ignoreCase = true)
                                ) {
                                    flushPlain(i)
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
                                        appendInlineMarkdown(
                                            text,
                                            searchFrom,
                                            closeBracket,
                                            codeBg,
                                            codeFg,
                                            linkColor,
                                            paragraphIsRtl,
                                            depth + 1,
                                            watermarks,
                                        )
                                    }
                                    i = closeParen + 1
                                    plainStart = i
                                    continue
                                }
                            }
                        }
                    }
                }
                i++
            }
            c == '`' -> {
                val searchFrom = i + 1
                if (nextBacktick != -1 && searchFrom < watermarks.backtickFailedAt) {
                    if (nextBacktick == UNKNOWN_INDEX || nextBacktick < searchFrom) {
                        val found = text.indexOf('`', searchFrom)
                        if (found < 0) {
                            watermarks.backtickFailedAt = minOf(watermarks.backtickFailedAt, searchFrom)
                            nextBacktick = -1
                        } else if (found >= endExclusive) {
                            nextBacktick = -1
                        } else {
                            nextBacktick = found
                        }
                    }
                    if (nextBacktick > searchFrom) {
                        val end = nextBacktick
                        flushPlain(i)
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
                        append(text, searchFrom, end)
                        append(NARROW_NBSP)
                        pop()
                        append(PDI)
                        i = end + 1
                        plainStart = i
                        continue
                    }
                }
                i++
            }
            paragraphIsRtl && c == '(' -> {
                val searchFrom = i + 1
                if (nextCloseParenRtl != -1 && searchFrom < watermarks.closeParenRtlFailedAt) {
                    if (nextCloseParenRtl == UNKNOWN_INDEX || nextCloseParenRtl < searchFrom) {
                        val found = text.indexOf(')', searchFrom)
                        if (found < 0) {
                            watermarks.closeParenRtlFailedAt = minOf(watermarks.closeParenRtlFailedAt, searchFrom)
                            nextCloseParenRtl = -1
                        } else if (found >= endExclusive) {
                            nextCloseParenRtl = -1
                        } else {
                            nextCloseParenRtl = found
                        }
                    }
                    val closeParen = nextCloseParenRtl
                    if (closeParen > searchFrom && isPureLtrParenRange(text, searchFrom, closeParen)) {
                        flushPlain(i)
                        append(LRI)
                        append('(')
                        appendInlineMarkdown(
                            text,
                            searchFrom,
                            closeParen,
                            codeBg,
                            codeFg,
                            linkColor,
                            paragraphIsRtl = false,
                            depth = depth + 1,
                            watermarks = watermarks,
                        )
                        append(')')
                        append(PDI)
                        i = closeParen + 1
                        plainStart = i
                        continue
                    }
                }
                i++
            }
            paragraphIsRtl && (c == '+' || c == '-' || c == '$' || c == '€' || c == '£') -> {
                if (i + 1 < endExclusive && text[i + 1].isDigit()) {
                    val m = RTL_LTR_NUMERIC_SPAN_REGEX.matchAt(text, i)
                    if (m != null) {
                        val matchEnd = minOf(m.range.last + 1, endExclusive)
                        if (matchEnd > i) {
                            flushPlain(i)
                            append(LRI)
                            append(text, i, matchEnd)
                            append(PDI)
                            i = matchEnd
                            plainStart = i
                            continue
                        }
                    }
                }
                i++
            }
            else -> {
                i++
            }
        }
    }
    flushPlain(endExclusive)
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when", "for", "while",
    "suspend", "private", "public", "internal", "override", "import", "package", "data", "sealed", "enum",
    "const", "let", "function", "async", "await", "export", "default", "type", "from", "true", "false", "null",
    "def", "lambda", "with", "yield", "try", "catch", "except", "finally", "throw", "raise", "new", "struct",
    "fn", "pub", "mut", "match", "impl", "use", "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE",
)

private const val MIN_KEYWORD_LEN = 2
private const val MAX_KEYWORD_LEN = 9

private enum class HashCommentMode { ALWAYS, NEVER, AUTO }

private val HASH_COMMENT_LANGS = setOf(
    "py", "python", "sh", "bash", "zsh", "shell", "yaml", "yml", "toml",
    "rb", "ruby", "perl", "pl", "r", "dockerfile", "makefile", "ini",
    "conf", "properties", "nix", "elixir", "ex", "fish", "ps1", "powershell",
    "graphql", "gql",
)

private val NON_HASH_COMMENT_LANGS = setOf(
    "c", "cpp", "c++", "cc", "cxx", "h", "hpp", "cs", "csharp",
    "css", "scss", "sass", "less", "rust", "rs", "kotlin", "kt", "kts",
    "java", "js", "javascript", "ts", "typescript", "jsx", "tsx",
    "swift", "go", "dart", "json", "html", "htm", "xml", "svg", "sql", "zig",
)

private val C_PREPROCESSOR_DIRECTIVES = setOf(
    "include", "define", "undef", "ifdef", "ifndef", "if", "elif", "else",
    "endif", "pragma", "error", "warning", "line", "import", "region", "endregion",
)

private fun isHexDigit(c: Char): Boolean =
    c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

private fun isHashCommentAt(code: String, i: Int, mode: HashCommentMode): Boolean {
    if (mode == HashCommentMode.NEVER) return false
    val validPrefix = i == 0 || code[i - 1] == '\n' || code[i - 1] == ' ' || code[i - 1] == '\t'
    if (!validPrefix) return false
    if (mode == HashCommentMode.ALWAYS) return true

    val n = code.length
    if (i + 1 >= n) return true
    val next = code[i + 1]
    if (next == ' ' || next == '\t' || next == '\n' || next == '\r') return true
    // Rust outer attribute `#[derive(...)]`
    if (next == '[') return false
    // Rust inner attribute `#![allow(...)]` vs Unix shebang `#!/...`
    if (next == '!') return !(i + 2 < n && code[i + 2] == '[')

    // CSS hex color (`#fff`, `#ffff`, `#165DFC`, `#11131888`)
    var hexEnd = i + 1
    while (hexEnd < n && isHexDigit(code[hexEnd])) hexEnd++
    val hexLen = hexEnd - (i + 1)
    if ((hexLen == 3 || hexLen == 4 || hexLen == 6 || hexLen == 8) &&
        (hexEnd == n || (!code[hexEnd].isLetterOrDigit() && code[hexEnd] != '_'))
    ) {
        return false
    }

    // C / C++ / C# preprocessor directives (`#include`, `#define`, `#pragma`, ...)
    var wordEnd = i + 1
    while (wordEnd < n && code[wordEnd].isLetter()) wordEnd++
    val wordLen = wordEnd - (i + 1)
    if (wordLen in 2..9 &&
        (wordEnd == n || (!code[wordEnd].isLetterOrDigit() && code[wordEnd] != '_'))
    ) {
        val directive = code.substring(i + 1, wordEnd)
        if (directive in C_PREPROCESSOR_DIRECTIVES) return false
    }

    return true
}

private fun isRustLifetimeAt(code: String, i: Int, isRustLang: Boolean): Boolean {
    val n = code.length
    if (i + 1 >= n || !(code[i + 1].isLetter() || code[i + 1] == '_')) return false
    var end = i + 2
    while (end < n && (code[end].isLetterOrDigit() || code[end] == '_')) end++
    // Char literal like `'a'` has a closing quote immediately after the identifier.
    if (end < n && code[end] == '\'') return false
    if (isRustLang) return true
    // In language-agnostic mode, `&'a` and `<'a` unambiguously indicate Rust lifetimes.
    return i > 0 && (code[i - 1] == '&' || code[i - 1] == '<')
}

fun highlightCode(
    code: String,
    keywordColor: Color,
    stringColor: Color,
    commentColor: Color,
    numberColor: Color,
    language: String = "",
): AnnotatedString = buildAnnotatedString {
    val normLang = language.trim().lowercase()
    val isRustLang = normLang == "rust" || normLang == "rs"
    val hashMode = when {
        normLang in HASH_COMMENT_LANGS -> HashCommentMode.ALWAYS
        normLang in NON_HASH_COMMENT_LANGS -> HashCommentMode.NEVER
        else -> HashCommentMode.AUTO
    }

    var plainStart = 0
    fun flushPlain(upTo: Int) {
        if (upTo > plainStart) append(code, plainStart, upTo)
    }

    var i = 0
    val n = code.length
    while (i < n) {
        val c = code[i]
        when {
            c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                val closeIdx = code.indexOf("*/", i + 2)
                val end = if (closeIdx < 0) n else closeIdx + 2
                flushPlain(i)
                pushStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic))
                append(code, i, end)
                pop()
                i = end
                plainStart = i
            }
            (c == '/' && i + 1 < n && code[i + 1] == '/') ||
                (c == '#' && isHashCommentAt(code, i, hashMode)) -> {
                val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                flushPlain(i)
                pushStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic))
                append(code, i, end)
                pop()
                i = end
                plainStart = i
            }
            c == '"' && i + 2 < n && code[i + 1] == '"' && code[i + 2] == '"' -> {
                val closeIdx = code.indexOf("\"\"\"", i + 3)
                val end = if (closeIdx < 0) n else closeIdx + 3
                flushPlain(i)
                pushStyle(SpanStyle(color = stringColor))
                append(code, i, end)
                pop()
                i = end
                plainStart = i
            }
            c == '"' || c == '\'' -> {
                if (c == '\'' && isRustLifetimeAt(code, i, isRustLang)) {
                    i++
                } else {
                    var end = i + 1
                    while (end < n && code[end] != '\n') {
                        if (code[end] == '\\' && end + 1 < n) {
                            end += 2
                            continue
                        }
                        if (code[end] == c) {
                            end++
                            break
                        }
                        end++
                    }
                    flushPlain(i)
                    pushStyle(SpanStyle(color = stringColor))
                    append(code, i, end)
                    pop()
                    i = end
                    plainStart = i
                }
            }
            c.isDigit() && (i == 0 || (!code[i - 1].isLetterOrDigit() && code[i - 1] != '_')) -> {
                var end = i
                while (end < n && (code[end].isDigit() || code[end] == '.' || code[end] == '_')) end++
                flushPlain(i)
                pushStyle(SpanStyle(color = numberColor))
                append(code, i, end)
                pop()
                i = end
                plainStart = i
            }
            c.isLetter() || c == '_' -> {
                var end = i
                while (end < n && (code[end].isLetterOrDigit() || code[end] == '_')) end++
                val len = end - i
                if (len in MIN_KEYWORD_LEN..MAX_KEYWORD_LEN && code.substring(i, end) in CODE_KEYWORDS) {
                    flushPlain(i)
                    pushStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold))
                    append(code, i, end)
                    pop()
                    i = end
                    plainStart = i
                } else {
                    i = end
                }
            }
            else -> {
                i++
            }
        }
    }
    flushPlain(n)
}
