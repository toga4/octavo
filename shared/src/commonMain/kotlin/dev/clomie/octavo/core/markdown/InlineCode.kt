package dev.clomie.octavo.core.markdown

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

/**
 * 文の中のコードを、前後に余白を付けて [content] で書く。背景は [inlineCodeBoxes] の所に描く。
 *
 * 余白は、行の折り返しがコードと切り離さない空白で空ける。前の空白は、その前で折り返せないため、
 * [previous] (コードの前の文字) の後ろで折り返せるなら、見えない大きさの空白で、折り返せる所を足す。
 */
internal fun AnnotatedString.Builder.inlineCode(
    previous: Char?,
    font: FontFamily?,
    content: AnnotatedString.Builder.() -> Unit,
) {
    val space = SpanStyle(fontFamily = font, fontSize = SPACE_SIZE.em)
    if (previous != null && previous.allowsBreakAfter) {
        withStyle(space.copy(fontSize = BREAK_SIZE.em)) { append(THIN_SPACE) }
    }
    val _ = pushStringAnnotation(TAG, "")
    withStyle(space) { append(NO_BREAK_SPACE) }
    content()
    withStyle(space) { append(THIN_SPACE) }
    pop()
}

private val Char.allowsBreakAfter: Boolean
    get() = !isWhitespace() && !(code < FIRST_NON_ASCII && isLetterOrDigit()) && this !in OPENING_BRACKETS

/** 文の中のコードの背景を描く所 */
internal fun TextLayoutResult.inlineCodeBoxes(): List<Rect> =
    rangesOf(TAG).flatMap { code ->
        val space = getBoundingBox(code.first).width
        splitByLine(code)
            // 余白の空白だけの行には、描かない
            .filterNot { line -> line.all { it == code.first || it == code.last } }
            .map { line ->
                // 折り返した所には空白が無いため、文の端から同じ幅だけはみ出させる
                boxOf(
                    line,
                    left = if (line.first == code.first) 0f else space,
                    right = if (line.last == code.last) 0f else space,
                )
            }
    }

/** 文の中のコードの前後に足した余白の、[inlineCode] で書いた文の中での位置 */
internal fun AnnotatedString.inlineCodePaddings(): Set<Int> =
    getStringAnnotations(TAG, 0, length)
        .flatMap { code -> listOf(code.start - 1, code.start, code.end - 1) }
        .filterTo(mutableSetOf()) { it >= 0 && text[it] in PADDINGS }

private const val TAG = "inline-code"
private const val FIRST_NON_ASCII = 0x80
private const val OPENING_BRACKETS = "([{<\"'「『【〈《〔（［｛＜“‘"

/** 前でも後ろでも折り返さない空白 */
private const val NO_BREAK_SPACE = '\u00A0'

/** 前では折り返さず、後ろでは折り返せる空白。続く句読点とは切り離さない。HackGen では、ほかの空白と同じ幅である */
private const val THIN_SPACE = '\u2009'

private const val PADDINGS = "$NO_BREAK_SPACE$THIN_SPACE"

/** 余白にする空白の、文字に対する大きさ */
private const val SPACE_SIZE = 0.7f

/** 折り返せる所だけを足す空白の、文字に対する大きさ */
private const val BREAK_SIZE = 0.01f
