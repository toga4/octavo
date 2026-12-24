package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor

/**
 * コメントを付けるために選んだ、1 つのファイルの中で続く行。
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

/** 行を押したときの選び方。選んだ行から続く行なら範囲を広げ、離れた行なら選び直す */
internal fun DiffFileState.select(
    row: DiffRow.Line,
    current: LineSelection?,
): LineSelection {
    val tapped = content.rows.indexOf(row)
    val selected = current?.takeIf { it.path == file.path }?.let(content::indicesOf)
    if (selected == null || selected.first !in content.rows.linesAround(tapped)) {
        return LineSelection(file.path, row.key, row.key)
    }
    return selection(minOf(selected.first, tapped)..maxOf(selected.last, tapped))
}

/** 選んだ範囲の [edge] を [step] 行動かす。動かせなければ null を返す */
internal fun DiffFileState.move(
    current: LineSelection,
    edge: SelectionEdge,
    step: Int,
): LineSelection? {
    val selected = content.indicesOf(current) ?: return null
    val moved =
        when (edge) {
            SelectionEdge.First -> selected.first + step..selected.last
            SelectionEdge.Last -> selected.first..selected.last + step
        }
    val lines = content.rows.linesAround(selected.first)
    return if (!moved.isEmpty() && moved.first in lines && moved.last in lines) selection(moved) else null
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

/** 選んだ行を、コメントの場所に直す。変更後の行を 1 つでも含むなら、変更後の行番号で示す */
internal fun DiffRowList.anchorOf(selection: LineSelection): NoteAnchor? {
    val selected = indicesOf(selection)?.mapNotNull { rows[it] as? DiffRow.Line } ?: return null
    val side = if (selected.any { it.line.newNumber != null }) Note.Side.After else Note.Side.Before
    val lines = selected.numberedIn(side)
    return NoteAnchor(side, lines.first().number, lines.last().number, lines.map { it.row.line.text })
}

/** 変更前か変更後の片方の版での行番号を付けた行 */
internal class NumberedLine(
    val number: Int,
    val row: DiffRow.Line,
)

/** [side] の版にある行 */
internal fun List<DiffRow.Line>.numberedIn(side: Note.Side): List<NumberedLine> =
    mapNotNull { row ->
        val number = if (side == Note.Side.After) row.line.newNumber else row.line.oldNumber
        number?.let { NumberedLine(it, row) }
    }
