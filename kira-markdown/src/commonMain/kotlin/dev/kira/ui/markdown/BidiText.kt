package dev.kira.ui.markdown

const val LRI: Char = '\u2066' // Unicode Left-to-Right Isolate
const val PDI: Char = '\u2069' // Unicode Pop Directional Isolate
const val NARROW_NBSP: Char = '\u202F'

fun isStrongRtlChar(c: Char): Boolean {
    val code = c.code
    return code in 0x0590..0x08FF ||
        code in 0xFB1D..0xFDFF ||
        code in 0xFE70..0xFEFF
}

fun isStrongLtrChar(c: Char): Boolean = !isStrongRtlChar(c) && c.isLetter()

/**
 * Determines whether a markdown line/paragraph is naturally RTL.
 * Skips inline backtick code spans first so an Arabic sentence starting with `` `code` ``
 * is still laid out right-to-left instead of flipping to LTR.
 */
fun firstStrongDirectionRtlOrNull(text: String): Boolean? {
    fun scan(s: String): Boolean? {
        for (c in s) {
            if (isStrongRtlChar(c)) return true
            if (isStrongLtrChar(c)) return false
        }
        return null
    }
    val withoutInlineCode = buildString(text.length) {
        var i = 0
        while (i < text.length) {
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    i = end + 1
                    continue
                }
            }
            append(text[i])
            i++
        }
    }
    return scan(withoutInlineCode) ?: scan(text)
}

fun isFirstStrongRtl(text: String): Boolean = firstStrongDirectionRtlOrNull(text) ?: false
