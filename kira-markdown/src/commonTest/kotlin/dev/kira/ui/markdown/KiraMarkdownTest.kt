package dev.kira.ui.markdown

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class KiraMarkdownTest {
    @Test
    fun parsesTablesCodeHeadingsAndStripsCitations() {
        val md = """
            # Release Summary [doc:spec.pdf#p1]

            | Name | Status |
            | --- | --- |
            | Auth | Ready |

            ```kotlin
            val ok = true
            ```
        """.trimIndent()
        val blocks = parseMarkdownBlocks(md)
        val h = assertIs<MarkdownBlock.Heading>(blocks[0])
        assertEquals("Release Summary", h.text)
        val table = assertIs<MarkdownBlock.Table>(blocks[1])
        assertEquals(listOf("Name", "Status"), table.headers)
        assertEquals(listOf(listOf("Auth", "Ready")), table.rows)
        val code = assertIs<MarkdownBlock.Code>(blocks[2])
        assertEquals("kotlin", code.language)
        assertEquals("val ok = true", code.content)
    }

    @Test
    fun parsesH5H6TildeFencesNestedFencesAndEscapedTablePipes() {
        val md = """
            ##### Level Five
            ###### Level Six

            ~~~python
            print("hello")
            ~~~

            ````markdown
            ```kotlin
            val nested = 1
            ```
            ````

            | Expr | Note |
            | - | :-: |
            | `a | b` | x \| y |
        """.trimIndent()
        val blocks = parseMarkdownBlocks(md)
        val h5 = assertIs<MarkdownBlock.Heading>(blocks[0])
        assertEquals(5, h5.level)
        assertEquals("Level Five", h5.text)

        val h6 = assertIs<MarkdownBlock.Heading>(blocks[1])
        assertEquals(6, h6.level)
        assertEquals("Level Six", h6.text)

        val tildeCode = assertIs<MarkdownBlock.Code>(blocks[2])
        assertEquals("python", tildeCode.language)
        assertEquals("""print("hello")""", tildeCode.content)

        val nestedCode = assertIs<MarkdownBlock.Code>(blocks[3])
        assertEquals("markdown", nestedCode.language)
        assertTrue("```kotlin" in nestedCode.content)

        val table = assertIs<MarkdownBlock.Table>(blocks[4])
        assertEquals(listOf("Expr", "Note"), table.headers)
        assertEquals(listOf(listOf("`a | b`", "x | y")), table.rows)
    }

    @Test
    fun citationStrippingPreservesInlineCodeVerbatim() {
        val input = "Check `a   b` and `[doc:keep]` here [doc:drop] [mem:ADR-020] [m:12]   done"
        val cleaned = stripInlineCitationWireMarkers(input)
        assertEquals("Check `a   b` and `[doc:keep]` here done", cleaned)
    }

    @Test
    fun detectsArabicRtlEvenWhenStartingWithInlineCode() {
        assertTrue(isFirstStrongRtl("`git status` يعرض حالة المستودع"))
        assertFalse(isFirstStrongRtl("Hello world"))
    }

    @Test
    fun bidiRejectsBomAndArabicIndicDigitsAndHandlesBackticksInLinearTime() {
        // UTF-8 BOM (\uFEFF) must not flip LTR text to RTL.
        assertFalse(isStrongRtlChar('\uFEFF'))
        assertFalse(isFirstStrongRtl("\uFEFFHello world"))
        assertEquals(false, firstStrongDirectionRtlOrNull("\uFEFFHello"))

        // Arabic-Indic digits and Arabic punctuation are not strong RTL letters.
        assertFalse(isStrongRtlChar('\u0660'))
        assertFalse(isStrongRtlChar('\u0669'))
        assertFalse(isStrongRtlChar('\u06F0'))
        assertFalse(isStrongRtlChar('\u061F'))
        assertFalse(isStrongRtlChar('\u060C'))
        assertFalse(isFirstStrongRtl("١٢٣٤٥ Hello"))
        assertFalse(isFirstStrongRtl("؟ Hello"))
        assertNull(firstStrongDirectionRtlOrNull("١٢٣٤٥ 67890"))

        // Fallback to strong direction inside inline code when no prose outside exists.
        assertEquals(false, firstStrongDirectionRtlOrNull("`hello`"))
        assertEquals(true, firstStrongDirectionRtlOrNull("`مرحبا`"))

        // Unclosed streaming backticks must scan in O(N), not O(N^2).
        val manyUnclosedBackticks = "`".repeat(15_000) + "12345"
        val unclosedBacktickTime = measureTime {
            assertNull(firstStrongDirectionRtlOrNull(manyUnclosedBackticks))
        }
        assertTrue(
            unclosedBacktickTime.inWholeMilliseconds < 2_000L,
            "Unclosed backtick scan took ${unclosedBacktickTime.inWholeMilliseconds}ms",
        )

        val streamingUnclosedPrefix = "`" + "12345 ".repeat(4_000) + "مرحبا"
        assertTrue(isFirstStrongRtl(streamingUnclosedPrefix))
    }

    @Test
    fun isolatesInlineCodeAndNumericDeltasInRtlProseViaZeroCopyMatchAt() {
        val text = "التغير هو +12.5% و -4,136 و \$44,788.24 و €99.50 و £10.00 - بدون رقم في `main`"
        val formatted = formatInlineMarkdown(
            text = text,
            codeBg = Color.LightGray,
            codeFg = Color.Black,
            linkColor = Color.Blue,
            paragraphIsRtl = true,
        )
        assertTrue("${LRI}+12.5%${PDI}" in formatted.text, "Expected +12.5% isolated: ${formatted.text}")
        assertTrue("${LRI}-4,136${PDI}" in formatted.text, "Expected -4,136 isolated: ${formatted.text}")
        assertTrue("${LRI}\$44,788.24${PDI}" in formatted.text, "Expected \$44,788.24 isolated: ${formatted.text}")
        assertTrue("${LRI}€99.50${PDI}" in formatted.text, "Expected €99.50 isolated: ${formatted.text}")
        assertTrue("${LRI}£10.00${PDI}" in formatted.text, "Expected £10.00 isolated: ${formatted.text}")
        assertTrue("${LRI}${NARROW_NBSP}main${NARROW_NBSP}${PDI}" in formatted.text)
        assertFalse("${LRI}-${PDI}" in formatted.text, "Plain hyphen must not be isolated")

        // Ensure many plain hyphens in long RTL prose stay O(N) without substring copies.
        val longRtlWithHyphens = "نص عربي - ".repeat(5_000) + "+42%"
        val rtlElapsed = measureTime {
            val out = formatInlineMarkdown(
                text = longRtlWithHyphens,
                codeBg = Color.LightGray,
                codeFg = Color.Black,
                linkColor = Color.Blue,
                paragraphIsRtl = true,
            )
            assertTrue("${LRI}+42%${PDI}" in out.text)
        }
        assertTrue(rtlElapsed.inWholeMilliseconds < 2_000L, "RTL matchAt took ${rtlElapsed.inWholeMilliseconds}ms")
    }

    @Test
    fun unclosedStreamingMarkersStayLinearTime() {
        val unclosedDelimiters = buildString {
            append("**").append("word ".repeat(1_000))
            append("~~").append("word ".repeat(1_000))
            append("*").append("word ".repeat(1_000))
            append("`").append("word ".repeat(1_000))
            repeat(5_000) { append('[') }
            append(']')
            repeat(3_000) { append("[x](http://a ") }
            repeat(3_000) { append('(') }
        }
        val elapsed = measureTime {
            val rendered = formatInlineMarkdown(
                text = unclosedDelimiters,
                codeBg = Color.LightGray,
                codeFg = Color.Black,
                linkColor = Color.Blue,
                paragraphIsRtl = true,
            )
            assertEquals(unclosedDelimiters, rendered.text)
        }
        assertTrue(
            elapsed.inWholeMilliseconds < 2_000L,
            "Unclosed streaming markers took ${elapsed.inWholeMilliseconds}ms",
        )
    }

    @Test
    fun formatsBoldItalicAndFormattedLinkLabels() {
        val rendered = formatInlineMarkdown(
            text = "***combo*** and [**bold link**](https://example.com) and 2*3*4",
            codeBg = Color.LightGray,
            codeFg = Color.Black,
            linkColor = Color.Blue,
            paragraphIsRtl = false,
        )
        assertEquals("combo and bold link and 2*3*4", rendered.text)
        assertTrue(
            rendered.spanStyles.any {
                it.start == 0 && it.end == 5 &&
                    it.item.fontWeight == FontWeight.SemiBold &&
                    it.item.fontStyle == FontStyle.Italic
            },
        )
        assertTrue(
            rendered.spanStyles.any {
                it.start == 10 && it.end == 19 && it.item.fontWeight == FontWeight.SemiBold
            },
        )
        // Multiplication `2*3*4` must not be italicized.
        assertFalse(rendered.spanStyles.any { it.start >= 24 && it.item.fontStyle == FontStyle.Italic })
    }

    @Test
    fun highlightCodeHandlesBlockCommentsAndDoesNotMisclassifyCssCOrRustHashTokens() {
        val commentColor = Color.Gray
        val keywordColor = Color.Blue
        val stringColor = Color.Green
        val numberColor = Color.Red

        val basic = highlightCode("fun main() = 42", keywordColor, stringColor, commentColor, numberColor)
        assertEquals("fun main() = 42", basic.text)
        assertTrue(basic.spanStyles.isNotEmpty())

        // CSS hex colors must not be highlighted as comments.
        val css = highlightCode(
            "color: #165DFC; background: #fff;",
            keywordColor, stringColor, commentColor, numberColor,
        )
        assertFalse(css.spanStyles.any { it.item.color == commentColor }, "CSS #hex must not be a comment")

        // C preprocessor directives must not be highlighted as comments; /* ... */ must be.
        val cCode = "#include <stdio.h>\n#define MAX 10\n/* don't break\n   multiline */ return 0;"
        val cHighlighted = highlightCode(cCode, keywordColor, stringColor, commentColor, numberColor)
        val commentSpans = cHighlighted.spanStyles.filter { it.item.color == commentColor }
        assertEquals(1, commentSpans.size, "Only /* ... */ should be a comment in C snippet")
        assertEquals(
            "/* don't break\n   multiline */",
            cCode.substring(commentSpans[0].start, commentSpans[0].end),
        )
        assertEquals(FontStyle.Italic, commentSpans[0].item.fontStyle)

        // Rust attributes and lifetimes must not be highlighted as comments/strings.
        val rustCode = "#[derive(Debug)]\n#![allow(dead_code)]\nfn id<'a>(x: &'a str) -> &'a str { x }"
        val rustHighlighted = highlightCode(rustCode, keywordColor, stringColor, commentColor, numberColor)
        assertFalse(rustHighlighted.spanStyles.any { it.item.color == commentColor }, "Rust #[derive] must not be a comment")
        assertFalse(rustHighlighted.spanStyles.any { it.item.color == stringColor }, "Rust lifetime 'a must not be a string")
        assertTrue(rustHighlighted.spanStyles.any { it.item.color == keywordColor })

        // Python hash comments still work.
        val pyCode = "# compute answer\ndef answer(): return 42"
        val pyHighlighted = highlightCode(pyCode, keywordColor, stringColor, commentColor, numberColor)
        val pyComments = pyHighlighted.spanStyles.filter { it.item.color == commentColor }
        assertEquals(1, pyComments.size)
        assertEquals("# compute answer", pyCode.substring(pyComments[0].start, pyComments[0].end))
    }
}
