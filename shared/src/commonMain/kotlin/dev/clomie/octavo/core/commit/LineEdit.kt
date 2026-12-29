package dev.clomie.octavo.core.commit

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange

/** ファイルの続いた行を、[replacement] の行に置き換える変更 */
data class LineEdit(
    val place: CodePlace,
    /** [lines] の番号が合うコミット */
    val commit: String,
    val lines: LineRange,
    /** 置き換えた後の行。1 つも無ければ、行を消す */
    val replacement: List<String>,
    /** 利用者に見せた、置き換える前の行。[lines] の行がこれと違えば、コミットしない */
    val shown: String? = null,
)

/**
 * [lines] の行を [replacement] に置き換える。
 *
 * 置き換えない行は、改行の種類と、最後の改行の有無も含めて、1 文字も変えない。置き換えた行の改行は、元の行に合わせる。
 */
internal fun String.replaceLines(
    lines: LineRange,
    replacement: List<String>,
): String {
    val rows = rows()
    require(lines.first in 1..lines.last && lines.last <= rows.size) { "$lines is out of ${rows.size} lines" }
    val replaced = rows.subList(lines.first - 1, lines.last)
    val sample = (replaced + rows).firstOrNull { it.endsWith('\n') }.orEmpty()
    val lineBreak = if (sample.endsWith("\r\n")) "\r\n" else "\n"
    val end = if (replaced.last().endsWith('\n')) lineBreak else ""
    val written = if (replacement.isEmpty()) "" else replacement.joinToString(lineBreak) + end
    return rows.take(lines.first - 1).joinToString("") + written + rows.drop(lines.last).joinToString("")
}

/** [lines] の行が、空白と改行の違いを除いて [shown] と同じか */
internal fun String.hasLines(
    lines: LineRange,
    shown: String,
): Boolean =
    rows()
        .drop(lines.first - 1)
        .take(lines.last - lines.first + 1)
        .joinToString("")
        .isSameTextAs(shown)

/** GitHub は、コードを HTML にするときに空白と改行を変えるため、除いて比べる */
internal fun String.isSameTextAs(other: String): Boolean =
    filterNot { it.isWhitespace() } == other.filterNot { it.isWhitespace() }

/** 終わりの改行を残したまま、行に分ける。最後の改行の後ろを、空の行として数えない */
private fun String.rows(): List<String> {
    val ends = indices.filter { this[it] == '\n' }.map { it + 1 }
    val starts = listOf(0) + ends
    return starts.zip(ends + length) { start, end -> substring(start, end) }.let {
        if (it.size > 1 && it.last().isEmpty()) it.dropLast(1) else it
    }
}
