package dev.clomie.octavo.core.find

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import dev.clomie.octavo.core.design.OctavoColors

/** 文の [range] に付ける色 */
data class Highlight(
    val range: IntRange,
    val style: SpanStyle,
    /** 今見せている所なら、[Finding.serial]。[FindScroll] が、ここまで送る */
    val serial: Int? = null,
) {
    constructor(range: IntRange, background: Color) : this(range, SpanStyle(background = background))
}

/** 1 つの文の中の、探している言葉と、今見せている所 */
@Immutable
data class FindMarks(
    val word: String,
    val shown: IntRange?,
    val serial: Int,
) {
    /**
     * [text] に付ける色。今見せている所は、差分の色の上でも見分けられるように、濃く塗る。
     *
     * 文が変わってから探し直すまでの間は、[shown] が前の文の位置を指すことがある。言葉が無い所には、色を付けない。
     */
    fun highlightsIn(
        text: String,
        colors: OctavoColors,
    ): List<Highlight> {
        val found = text.occurrencesOf(word)
        val here = shown?.takeIf { word.isEmpty() || it in found }
        return found.filter { it != here }.map { Highlight(it, colors.nameBackground) } +
            listOfNotNull(here?.let { Highlight(it, shownStyle(colors), serial) })
    }

    /** 言葉を探さずに移る所は、色を付けずに、行を見せるだけにする */
    private fun shownStyle(colors: OctavoColors) =
        if (word.isEmpty()) SpanStyle() else SpanStyle(color = colors.background, background = colors.accent)
}

/** [highlight] を、書いた文の [range] に付ける */
fun AnnotatedString.Builder.addHighlight(
    highlight: Highlight,
    range: IntRange = highlight.range,
) {
    val end = range.last + 1
    if (highlight.style != SpanStyle()) addStyle(highlight.style, range.first, end)
    highlight.serial?.let { addStringAnnotation(SHOWN, "$it", range.first, end) }
}

/** 今見せている所。折り返しで分かれていれば、その初め。空の行のエラーのように、文字が無ければ null */
internal fun AnnotatedString.shownMark(): AnnotatedString.Range<String>? =
    getStringAnnotations(SHOWN, 0, length).firstOrNull { it.start < it.end }

private const val SHOWN = "octavo.shown"
