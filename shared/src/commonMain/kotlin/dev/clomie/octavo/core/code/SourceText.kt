package dev.clomie.octavo.core.code

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString

/**
 * 画面に見せる文字から、元の文字を取り戻すための印。値は、その場所にある元の文字である。
 *
 * 画面の文字には、折り返しのための改行と字下げや、文の中のコードの余白を足している。長すぎる行は省いて「…」を付けている。
 * 選んだ文字をコピーしたり入力欄に入れたりするときは、この印を使って、画面に見せるために足した部分を取り除く。
 * `AnnotatedString.subSequence` は、選んだ範囲を切り出すとき、印も範囲に合わせて切り出す。
 */
private const val SKIPPED = "octavo.skipped"

/** タブ 1 つ分に広げた空白の印。値は行の中でのタブの順番で、折り返しで 2 つに分かれた空白が、タブ 1 つに戻るように使う */
private const val TAB = "octavo.tab"

/** 文の初めに付ける、前に並ぶ文との区切りの印 */
private const val SEPARATOR = "octavo.separator"

/** 文の初めに付ける、行頭の点や番号の印 */
private const val MARKER = "octavo.marker"

/** [range] は画面に見せるために足した文字で、元の文字では [original] である */
internal fun AnnotatedString.Builder.markSkipped(
    range: IntRange,
    original: String = "",
) = addStringAnnotation(SKIPPED, original, range.first, range.last + 1)

/** [range] は、[index] 番目のタブを広げた空白 */
internal fun AnnotatedString.Builder.markTab(
    range: IntRange,
    index: Int,
) = addStringAnnotation(TAB, index.toString(), range.first, range.last + 1)

/** 続けて選んだ文字をつなぐときに、前の文との間に [separator] を、行頭に [marker] を置く印を付ける */
internal fun AnnotatedString.leadBy(
    separator: String,
    marker: String,
): AnnotatedString =
    if (isEmpty()) {
        this
    } else {
        buildAnnotatedString {
            append(this@leadBy)
            addStringAnnotation(SEPARATOR, separator, 0, 1)
            addStringAnnotation(MARKER, marker, 0, 1)
        }
    }

/** 元の文字に無い文字の位置 */
internal fun AnnotatedString.skippedOffsets(): Set<Int> =
    getStringAnnotations(SKIPPED, 0, length)
        .filter { it.item.isEmpty() }
        .flatMapTo(mutableSetOf()) { it.start until it.end }

/** 印を使って、元の文字に戻す。印の範囲の一部だけを選んでいたタブは、タブ 1 つに戻す */
internal fun AnnotatedString.toSourceText(): String {
    val marks =
        getStringAnnotations(0, length)
            .filter { (it.tag == SKIPPED || it.tag == TAB) && it.start < it.end }
            .sortedBy { it.start }
    return buildString {
        var position = 0
        val tabs = mutableSetOf<String>()
        for (mark in marks) {
            append(text, position, mark.start)
            if (mark.tag == SKIPPED) append(mark.item)
            if (mark.tag == TAB && tabs.add(mark.item)) append('\t')
            position = mark.end
        }
        append(text, position, text.length)
    }
}

/**
 * 選んだ文ごとの文字を、元の文字に戻してつなぐ。[leadBy] の印の無い文は、コードの行として、改行でつなぐ。
 *
 * 1 つの文だけを選んだときは、文を取り出すためとみなし、行頭の点や番号を付けない。
 */
internal fun List<AnnotatedString>.toSourceText(): String =
    withIndex().joinToString("") { (index, text) ->
        val separator = if (index == 0) "" else text.markAtStart(SEPARATOR) ?: "\n"
        val marker = if (size == 1) "" else text.markAtStart(MARKER).orEmpty()
        separator + marker + text.toSourceText()
    }

private fun AnnotatedString.markAtStart(tag: String): String? = getStringAnnotations(tag, 0, 1).firstOrNull()?.item
