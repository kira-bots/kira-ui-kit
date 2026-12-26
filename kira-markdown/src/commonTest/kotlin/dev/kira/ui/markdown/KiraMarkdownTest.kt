package dev.kira.ui.markdown

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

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
    fun detectsArabicRtlEvenWhenStartingWithInlineCode() {
        assertTrue(isFirstStrongRtl("`git status` يعرض حالة المستودع"))
        assertFalse(isFirstStrongRtl("Hello world"))
    }

    @Test
    fun isolatesInlineCodeAndNumericDeltasInRtlProse() {
        val formatted = formatInlineMarkdown(
            text = "التغير هو +12.5% في `main`",
            codeBg = Color.LightGray,
            codeFg = Color.Black,
            linkColor = Color.Blue,
            paragraphIsRtl = true,
        )
        assertTrue(LRI in formatted.text && PDI in formatted.text)
        val highlighted = highlightCode("fun main() = 42", Color.Blue, Color.Green, Color.Gray, Color.Red)
        assertEquals("fun main() = 42", highlighted.text)
        assertTrue(highlighted.spanStyles.isNotEmpty())
    }
}
