package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.diff.expandTabs
import dev.clomie.octavo.core.github.toLines
import kotlinx.serialization.Serializable

/**
 * コードの検索で見つけた所。
 *
 * GitHub は行番号を返さない。開いたファイルの中から [spotOf] で探せるように、前後の行を覚えておく。
 */
@Serializable
data class CodeHit(
    /** 見つけた文字を含む行と、その前後の行 */
    val fragment: String,
    /** [fragment] の中の、見つけた文字の初めと、終わりの次の位置 */
    val start: Int,
    val end: Int,
) {
    internal val text: String get() = fragment.substring(start, end)
}

/** ファイルの [number] 行目の、[SourceLine.text] の [range] */
data class CodeSpot(
    val number: Int,
    val range: IntRange,
)

/** このファイルの行のうち、[hit] を見つけた所。前後の行が合う所が無ければ、同じ文字のある初めの行を返す */
fun List<SourceLine>.spotOf(hit: CodeHit): CodeSpot? {
    val fragment = hit.fragment.toLines()
    val before = hit.fragment.substring(0, hit.start)
    val row = before.count { it == '\n' }
    val column = before.length - (before.lastIndexOf('\n') + 1)
    for (first in 0..size - fragment.size) {
        val offset = offsetOf(fragment, first, row) ?: continue
        return this[first + row].spot(first + row + 1, offset + column, hit.text)
    }
    val index = indexOfFirst { hit.text in it.source }
    return if (index < 0) null else this[index].spot(index + 1, this[index].source.indexOf(hit.text), hit.text)
}

/**
 * [first] 行目からの行が [fragment] と合えば、その [row] 行目が始まる、行の中の位置を返す。
 *
 * GitHub は長い行を途中で切るため、初めの行は後ろが、終わりの行は前が合えばよい。
 */
private fun List<SourceLine>.offsetOf(
    fragment: List<String>,
    first: Int,
    row: Int,
): Int? {
    val offsets =
        fragment.mapIndexed { index, part ->
            val source = this[first + index].source
            val offset =
                when {
                    fragment.size == 1 -> source.indexOf(part)
                    index == 0 && source.endsWith(part) -> source.length - part.length
                    index == fragment.lastIndex && source.startsWith(part) -> 0
                    source == part -> 0
                    else -> -1
                }
            if (offset < 0) return null
            offset
        }
    return offsets.getOrNull(row)
}

/** 画面に見せる文字は、タブを空白に広げているため、[column] から始まる [found] の位置を、広げた後の位置に直す */
private fun SourceLine.spot(
    number: Int,
    column: Int,
    found: String,
): CodeSpot {
    // 改行をまたいで見つけたときは、初めの行の分だけを示す
    val end = minOf(column + found.substringBefore('\n').length, source.length)
    return CodeSpot(number, source.expandedLength(column)..<source.expandedLength(end))
}

/** この行の [length] 文字目までを、タブを空白に広げたときの長さ */
fun String.expandedLength(length: Int): Int = substring(0, length).expandTabs().length
