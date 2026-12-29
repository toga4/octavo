package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.diff.textIn
import dev.clomie.octavo.core.notes.NoteAnchor

/**
 * コメントを付けるために選んだか、リンクが指していた、1 つのファイルの中で続く行。
 *
 * 前後の行を開くと行の位置が変わるため、[DiffRow.Line] の名前で覚える。
 */
data class LineSelection(
    val path: String,
    val first: String,
    val last: String,
)

/** 選んだ範囲の、動かす端 */
enum class SelectionEdge { First, Last }

/** [selection] が指す行の位置 */
internal fun DiffRowList.indicesOf(selection: LineSelection): IntRange? {
    val first = rows.indexOfFirst { it.key == selection.first }
    val last = rows.indexOfFirst { it.key == selection.last }
    return if (first < 0 || last < 0) null else first..last
}

/** [anchor] が指す行。ファイルだけを指しているか、省いた所にあって並んでいなければ null */
internal fun DiffFileState.linesOf(anchor: DiffAnchor): LineSelection? {
    val (first, last) =
        listOf(anchor.first, anchor.last).map { line ->
            content.rows.find { it is DiffRow.Line && line != null && it.line.numberIn(line.side) == line.number }
        }
    if (first == null) return null
    return LineSelection(file.path, first.key, (last ?: first).key)
}

/** [selection] が指す行の位置。ほかのファイルの行なら null */
internal fun DiffFileState.indicesOf(selection: LineSelection?): IntRange? =
    selection?.takeIf { it.path == file.path }?.let(content::indicesOf)

/** 行を押したときの選び方。選んだ行と、省いた所をまたがない行なら、間の行も含めて範囲を広げ、またぐ行なら選び直す */
internal fun DiffFileState.select(
    row: DiffRow.Line,
    current: LineSelection?,
): LineSelection {
    val tapped = content.rows.indexOf(row)
    val selected = indicesOf(current)
    if (selected == null || selected.first !in content.rows.linesAround(tapped)) {
        return LineSelection(file.path, row.key, row.key)
    }
    return selection(minOf(selected.first, tapped)..maxOf(selected.last, tapped))
}

/**
 * 選んだ範囲の [edge] を、行 [to] まで動かす。動かせなければ null を返す。
 *
 * [to] が省いた所・別のファイルの行なら、範囲を広げられる端の行で止め、反対の端は追い越さずに 1 行で止める。
 */
internal fun DiffFileState.move(
    current: LineSelection,
    edge: SelectionEdge,
    to: String,
): LineSelection? {
    val selected = content.indicesOf(current) ?: return null
    val target = content.rows.indexOfFirst { it.key == to }
    if (target < 0) return null
    val lines = content.rows.linesAround(selected.first)
    val moved =
        when (edge) {
            SelectionEdge.First -> target.coerceIn(lines.first, selected.last)..selected.last
            SelectionEdge.Last -> selected.first..target.coerceIn(selected.first, lines.last)
        }
    return if (moved == selected) null else selection(moved)
}

/** 選んだ範囲の [edge] から [step] 行先の行。範囲の外なら null を返す */
internal fun DiffFileState.rowBeside(
    current: LineSelection,
    edge: SelectionEdge,
    step: Int,
): DiffRow? {
    val selected = content.indicesOf(current) ?: return null
    val index = (if (edge == SelectionEdge.First) selected.first else selected.last) + step
    return content.rows.getOrNull(index)
}

private fun DiffFileState.selection(range: IntRange) =
    LineSelection(file.path, content.rows[range.first].key, content.rows[range.last].key)

/** [index] の行を含み、省いた所をまたがずに続く行の範囲 */
private fun List<DiffRow>.linesAround(index: Int): IntRange {
    var first = index
    while (first > 0 && this[first - 1] is DiffRow.Line) first--
    var last = index
    while (last < lastIndex && this[last + 1] is DiffRow.Line) last++
    return first..last
}

/** この行だけに付けるコメントの、行番号の版 */
internal val DiffRow.Line.side: DiffSide get() = if (line.newNumber == null) DiffSide.Before else DiffSide.After

/** 選んだ行を、コメントの場所に直す。変更後の行を 1 つでも含むなら、変更後の行番号で示す */
internal fun DiffRowList.anchorOf(selection: LineSelection): NoteAnchor? {
    val selected = indicesOf(selection)?.mapNotNull { rows[it] as? DiffRow.Line } ?: return null
    val side = if (selected.any { it.side == DiffSide.After }) DiffSide.After else DiffSide.Before
    val lines = selected.numberedIn(side)
    return NoteAnchor(side, lines.first().number, lines.last().number, lines.map { it.row.line.textIn(side) })
}

/** 変更前か変更後の片方の版での行番号を付けた行 */
internal class NumberedLine(
    val number: Int,
    val row: DiffRow.Line,
)

/** [side] の版にある行 */
internal fun List<DiffRow.Line>.numberedIn(side: DiffSide): List<NumberedLine> =
    mapNotNull { row -> row.line.numberIn(side)?.let { NumberedLine(it, row) } }
