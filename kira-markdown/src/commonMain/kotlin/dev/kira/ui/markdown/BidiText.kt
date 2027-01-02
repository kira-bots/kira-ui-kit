package dev.kira.ui.markdown

const val LRI: Char = '\u2066' // Unicode Left-to-Right Isolate
const val PDI: Char = '\u2069' // Unicode Pop Directional Isolate
const val NARROW_NBSP: Char = '\u202F'

/**
 * True for strong RTL letters (Hebrew, Arabic, Syriac, Thaana, NKo, Arabic/Hebrew presentation forms).
 * Excludes UTF-8 BOM (`\uFEFF`), Arabic-Indic digits (`\u0660..\u0669`, `\u06F0..\u06F9`),
 * combining marks, and punctuation so neutral/numeric characters never flip LTR text to RTL.
 */
fun isStrongRtlChar(c: Char): Boolean {
    if (!c.isLetter()) return false
    val code = c.code
    return code in 0x0590..0x08FF ||
        code in 0xFB1D..0xFDFF ||
        code in 0xFE70..0xFEFC
}

fun isStrongLtrChar(c: Char): Boolean = !isStrongRtlChar(c) && c.isLetter()

/**
 * Determines whether a markdown line/paragraph is naturally RTL.
 * Skips matched inline backtick code spans first so an Arabic sentence starting with `` `code` ``
 * is still laid out right-to-left instead of flipping to LTR.
 *
 * Runs in a single O(N) zero-allocation pass even with unclosed streaming backticks.
 */
fun firstStrongDirectionRtlOrNull(text: String): Boolean? {
    var fallbackInsideCode: Boolean? = null
    var noMoreBackticks = false
    var i = 0
    val n = text.length
    while (i < n) {
        val c = text[i]
        if (c == '`' && !noMoreBackticks) {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                if (fallbackInsideCode == null) {
                    var j = i + 1
                    while (j < end) {
                        val inner = text[j]
                        if (isStrongRtlChar(inner)) {
                            fallbackInsideCode = true
                            break
                        }
                        if (isStrongLtrChar(inner)) {
                            fallbackInsideCode = false
                            break
                        }
                        j++
                    }
                }
                i = end + 1
                continue
            } else if (end < 0) {
                noMoreBackticks = true
            }
        } else {
            if (isStrongRtlChar(c)) return true
            if (isStrongLtrChar(c)) return false
        }
        i++
    }
    return fallbackInsideCode
}

fun isFirstStrongRtl(text: String): Boolean = firstStrongDirectionRtlOrNull(text) ?: false
