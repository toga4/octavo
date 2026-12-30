package dev.clomie.octavo.core.markdown

import androidx.compose.ui.text.AnnotatedString
import dev.clomie.octavo.core.code.skippedOffsets
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.find.FindMarks
import dev.clomie.octavo.core.find.addHighlight

/**
 * 書いた文のうち、画面に見えている文字。画面の中を探すときに使う。
 *
 * 文の中のコードの余白のように、書いた文に無い空白は除く。
 * 画像・数式・状態のアイコンを置く所は、続く文字とつながらないように、検索欄に打てない文字にする。
 */
internal class VisibleText(
    val text: String,
    /** [text] の文字ごとの、書いた文の中での位置 */
    private val offsets: List<Int>,
) {
    /** [range] の、書いた文の中での範囲 */
    fun rangeOf(range: IntRange): IntRange = offsets[range.first]..offsets[range.last]
}

internal fun AnnotatedString.visibleText(): VisibleText {
    val characters = text.replace(NO_BREAK_SPACE, ' ').toCharArray()
    for (picture in getStringAnnotations(PICTURE, 0, length)) characters.fill(HIDDEN, picture.start, picture.end)
    val skipped = skippedOffsets()
    val offsets = characters.indices.filter { characters[it] == HIDDEN || it !in skipped }
    return VisibleText(offsets.map { characters[it] }.toCharArray().concatToString(), offsets)
}

/** [start] から今までに書いた所に、文字の代わりに絵を置いたことを記す */
internal fun AnnotatedString.Builder.addPicture(start: Int) = addStringAnnotation(PICTURE, "", start, length)

/** [text] を、[marks] の色を付けて書く */
internal fun AnnotatedString.Builder.appendFound(
    text: AnnotatedString,
    marks: FindMarks?,
    colors: OctavoColors,
) {
    val start = length
    append(text)
    if (marks == null) return
    val visible = text.visibleText()
    for (highlight in marks.highlightsIn(visible.text, colors)) {
        val range = visible.rangeOf(highlight.range)
        addHighlight(highlight, start + range.first..start + range.last)
    }
}

private const val PICTURE = "octavo.picture"

/** 絵を置いた所の文字 */
private const val HIDDEN = '\uFFFC'

/** 参照のアイコンと題名の間のように、行を折り返さない空白 */
private const val NO_BREAK_SPACE = '\u00A0'
