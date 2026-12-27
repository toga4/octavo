package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.clomie.octavo.core.design.laidOut

/**
 * 文の中のコードを、前後に余白を付けて [content] で書く。背景は [InlineCodeBoxes] が描く。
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

/** 文の中のコードの背景。文字の書式の背景は行の高さいっぱいに塗り、続く行の背景とくっつくため、文字の位置から描く */
internal class InlineCodeBoxes {
    private var boxes by mutableStateOf(emptyList<Rect>())

    fun update(layout: TextLayoutResult) {
        boxes = layout.inlineCodeBoxes()
    }

    fun Modifier.drawBoxes(color: Color): Modifier =
        drawBehind {
            for (box in boxes) drawRoundRect(color, box.topLeft, box.size, CornerRadius(CORNER.toPx()))
        }
}

@Composable
internal fun rememberInlineCodeBoxes(): InlineCodeBoxes = remember { InlineCodeBoxes() }

private fun TextLayoutResult.inlineCodeBoxes(): List<Rect> {
    val text = layoutInput.text
    val fontSize = with(layoutInput.density) { layoutInput.style.fontSize.toPx() }
    return text.getStringAnnotations(TAG, 0, text.length).map { laidOut(it.start)..<laidOut(it.end) }.flatMap { code ->
        val space = getBoundingBox(code.first).width
        (getLineForOffset(code.first)..getLineForOffset(code.last)).mapNotNull { line ->
            val start = maxOf(code.first, getLineStart(line))
            val last = minOf(code.last, getLineEnd(line, visibleEnd = true) - 1)
            // 余白の空白だけの行には、描かない
            if ((start..last).all { it == code.first || it == code.last }) return@mapNotNull null
            val baseline = getLineBaseline(line)
            Rect(
                // 折り返した所には空白が無いため、文の端から同じ幅だけはみ出させる
                left = getBoundingBox(start).left - if (start == code.first) 0f else space,
                top = baseline - ASCENT * fontSize,
                right = getBoundingBox(last).right + if (last == code.last) 0f else space,
                bottom = baseline + DESCENT * fontSize,
            )
        }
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

/** 背景の上の端と下の端の、ベースラインからの距離。文字の大きさに対する倍率 */
private const val ASCENT = 0.95f
private const val DESCENT = 0.35f

private val CORNER = 4.dp
