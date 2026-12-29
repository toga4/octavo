package dev.clomie.octavo.core.notes

import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.diff.textIn
import kotlin.math.abs

/**
 * このコメントを付けた行が、[lines] の何番目から何番目にあるか。見つからなければ null。
 *
 * [lines] には、[Note.side] の版にある行だけを渡す。
 * push で行がずれても追えるように、書いた時点のコードと同じ行のうち、元の行番号にいちばん近いものを選ぶ。
 */
fun Note.findIn(lines: List<DiffLine>): IntRange? {
    if (code.isEmpty()) return null
    val last = code.size - 1
    val starts =
        (0..lines.size - code.size).filter { start ->
            // 最初の行が合う所だけを調べる。省いた所をまたぐ並びは、続いた行ではない
            lines[start].textIn(side) == code.first() &&
                lines.numberAt(start + last, this) - lines.numberAt(start, this) == last &&
                (1..last).all { lines[start + it].textIn(side) == code[it] }
        }
    val start =
        if (code.hasWord()) {
            starts.minByOrNull { abs(lines.numberAt(it, this) - this.start) }
        } else {
            // 閉じ括弧や空行は同じ行が多く、遠くの別の行に付いてしまうため、場所が確かなときだけ付ける
            starts.firstOrNull { lines.numberAt(it, this) == this.start } ?: starts.singleOrNull()
        }
    return start?.let { it..it + last }
}

private fun List<DiffLine>.numberAt(
    index: Int,
    note: Note,
): Int = checkNotNull(this[index].numberIn(note.side)) { "Line not in the ${note.side} version" }

/** 文字か数字を含むコードかどうか */
private fun List<String>.hasWord(): Boolean = any { line -> line.any { it.isLetterOrDigit() } }
