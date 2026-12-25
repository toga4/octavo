package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.findIn

/** 1 つのファイルのコメントを見せる場所 */
internal class NotePlacement(
    /**
     * [DiffRow] の名前ごとの、その行の下に見せるコメント。
     *
     * 省いた所 ([DiffRow.Gap]) の下には、その中の行に書いたコメントを置く。
     */
    val byRow: Map<String, List<Note>>,
    /** 書いた行が今の差分に見つからず、ファイルの見出しの下に見せるコメント */
    val detached: List<Note>,
) {
    companion object {
        val Empty = NotePlacement(emptyMap(), emptyList())
    }
}

/**
 * [rows] のうち、[notes] を付けた行を探す。
 *
 * 省いた行を開いて書いたコメントは、読み直すと行が閉じるため、行番号が入る省いた所の下に置く。
 */
internal fun placeNotes(
    rows: List<DiffRow>,
    notes: List<Note>,
): NotePlacement {
    if (notes.isEmpty()) return NotePlacement.Empty
    val lines = rows.filterIsInstance<DiffRow.Line>()
    val sides = DiffSide.entries.associateWith { side -> SideLines(lines.filter { it.line.numberIn(side) != null }) }
    val gaps = DiffSide.entries.associateWith { lazy { rows.gapRanges(it) } }
    val byRow = mutableMapOf<String, MutableList<Note>>()
    val detached = mutableListOf<Note>()
    for (note in notes) {
        val key =
            sides
                .getValue(note.side)
                .keyOf(note) ?: gaps.getValue(note.side).value.keyOf(note)
        if (key == null) detached += note else byRow.getOrPut(key) { mutableListOf() } += note
    }
    return NotePlacement(byRow, detached)
}

/** 片方の版にある行 */
private class SideLines(
    private val rows: List<DiffRow.Line>,
) {
    private val lines = rows.map { it.line }

    /** [note] を付けた行のうち、最後の行の名前 */
    fun keyOf(note: Note): String? = note.findIn(lines)?.let { rows[it.last].key }
}

/** 省いた所の名前と、そこに入る [DiffSide] の版での行番号 */
private class GapRange(
    val key: String,
    var numbers: IntRange,
)

/** 行番号が [note] の行に重なる、省いた所の名前 */
private fun List<GapRange>.keyOf(note: Note): String? =
    firstOrNull { note.start <= it.numbers.last && note.end >= it.numbers.first }?.key

/** 前後の行の番号から、省いた所に入る行番号を求める。ファイルの終わりまでの長さが分からない所は、終わりを決めない */
private fun List<DiffRow>.gapRanges(side: DiffSide): List<GapRange> {
    val ranges = mutableListOf<GapRange>()
    var open = emptyList<GapRange>()
    var previous = 0
    for (row in this) {
        when (row) {
            is DiffRow.Gap -> {
                val range = GapRange(row.key, previous + 1..Int.MAX_VALUE)
                ranges += range
                open = open + range
            }

            is DiffRow.Line -> {
                val number = row.line.numberIn(side) ?: continue
                previous = number
                open.forEach { it.numbers = it.numbers.first until number }
                open = emptyList()
            }
        }
    }
    return ranges
}
