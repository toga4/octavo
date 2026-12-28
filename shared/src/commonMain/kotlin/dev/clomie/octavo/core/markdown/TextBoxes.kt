package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.laidOut

/** 文の一部の背景。文字の書式の背景は行の高さいっぱいに塗り、続く行の背景とくっつくため、文字の位置から描く */
internal class TextBoxes(
    private val find: TextLayoutResult.() -> List<Rect>,
) {
    private var boxes by mutableStateOf(emptyList<Rect>())

    fun update(layout: TextLayoutResult) {
        boxes = layout.find()
    }

    fun Modifier.drawBoxes(color: Color): Modifier =
        drawBehind {
            for (box in boxes) drawRoundRect(color, box.topLeft, box.size, CornerRadius(CORNER.toPx()))
        }
}

/** [tag] の印を付けた文字の範囲 */
internal fun TextLayoutResult.rangesOf(tag: String): List<IntRange> =
    layoutInput.text
        .getStringAnnotations(tag, 0, layoutInput.text.length)
        .map { laidOut(it.start)..<laidOut(it.end) }

/** [range] を、折り返した行ごとに分ける */
internal fun TextLayoutResult.splitByLine(range: IntRange): List<IntRange> =
    (getLineForOffset(range.first)..getLineForOffset(range.last)).map { line ->
        maxOf(range.first, getLineStart(line))..minOf(range.last, getLineEnd(line, visibleEnd = true) - 1)
    }

/** 1 行に並ぶ [range] の文字を囲み、[left] と [right] だけ広げた枠 */
internal fun TextLayoutResult.boxOf(
    range: IntRange,
    left: Float,
    right: Float,
): Rect {
    val fontSize = with(layoutInput.density) { layoutInput.style.fontSize.toPx() }
    val baseline = getLineBaseline(getLineForOffset(range.first))
    return Rect(
        left = getBoundingBox(range.first).left - left,
        top = baseline - ASCENT * fontSize,
        right = getBoundingBox(range.last).right + right,
        bottom = baseline + DESCENT * fontSize,
    )
}

/** 枠の上の端と下の端の、ベースラインからの距離。文字の大きさに対する倍率 */
private const val ASCENT = 0.95f
private const val DESCENT = 0.35f

private val CORNER = 4.dp
