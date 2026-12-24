package dev.clomie.octavo.core.diff

/** タブを、4 文字ごとの位置までの空白に直す */
fun String.expandTabs(): String {
    if ('\t' !in this) return this
    return buildString {
        for (char in this@expandTabs) {
            if (char == '\t') repeat(tabWidthAt(length)) { append(' ') } else append(char)
        }
    }
}

/**
 * [expandTabs] で直した文字列の中で、タブ 1 つ分の空白の範囲。タブの順に返す。
 *
 * 画面に見せた文字から、元のタブを取り戻すために使う。
 */
fun String.tabRuns(): List<IntRange> {
    if ('\t' !in this) return emptyList()
    val runs = mutableListOf<IntRange>()
    var length = 0
    for (char in this) {
        val width = if (char == '\t') tabWidthAt(length) else 1
        if (char == '\t') runs += length until length + width
        length += width
    }
    return runs
}

/** 文字列の [column] 文字目にあるタブが、次の位置まで空ける空白の数 */
internal fun tabWidthAt(column: Int) = TAB_WIDTH - column % TAB_WIDTH

private const val TAB_WIDTH = 4
