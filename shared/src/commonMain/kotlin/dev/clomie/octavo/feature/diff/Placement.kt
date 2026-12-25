package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.findIn
import dev.clomie.octavo.core.talk.Talk

/** 1 つのファイルの、自分のコメントか会話を見せる場所 */
internal class Placement<T>(
    /**
     * [DiffRow] の名前ごとの、その行の下に見せるもの。
     *
     * 省いた所 ([DiffRow.Gap]) の下には、その中の行に書いたものを置く。
     */
    val byRow: Map<String, List<T>>,
    /** 書いた行が今の差分に見つからず、ファイルの見出しの下に見せるもの */
    val detached: List<T>,
)

/** [items] を、[keyOf] が返す名前の行の下に置く。null なら、ファイルの見出しの下に置く */
private fun <T> place(
    items: List<T>,
    keyOf: (T) -> String?,
): Placement<T> {
    val byRow = mutableMapOf<String, MutableList<T>>()
    val detached = mutableListOf<T>()
    for (item in items) {
        val key = keyOf(item)
        if (key == null) detached += item else byRow.getOrPut(key) { mutableListOf() } += item
    }
    return Placement(byRow, detached)
}

/**
 * [rows] のうち、[notes] を付けた行を探す。
 *
 * 省いた行を開いて書いたコメントは、読み直すと行が閉じるため、行番号が入る省いた所の下に置く。
 */
internal fun placeNotes(
    rows: List<DiffRow>,
    notes: List<Note>,
): Placement<Note> {
    val sides = RowSides(rows)
    return place(notes) { note ->
        val side = sides[note.side]
        note.findIn(side.lines)?.let { side.rows[it.last].key } ?: side.gapAt(note.start..note.end)
    }
}

/** [rows] のうち、[talks] の付いた行を探す。行は、GitHub が今の差分に合わせて返す番号で決める */
internal fun placeTalks(
    rows: List<DiffRow>,
    talks: List<Talk>,
): Placement<Talk> {
    val sides = RowSides(rows)
    return place(talks) { talk ->
        val position = talk.place?.position
        val number = position?.line ?: return@place null
        val side = sides[position.side]
        side.rows.find { it.line.numberIn(position.side) == number }?.key ?: side.gapAt(number..number)
    }
}

private class RowSides(
    rows: List<DiffRow>,
) {
    private val sides = DiffSide.entries.associateWith { lazy { RowSide(rows, it) } }

    operator fun get(side: DiffSide): RowSide = sides.getValue(side).value
}

/** [side] の版にある行と、省いた所 */
private class RowSide(
    all: List<DiffRow>,
    side: DiffSide,
) {
    val rows = all.filterIsInstance<DiffRow.Line>().filter { it.line.numberIn(side) != null }
    val lines = rows.map { it.line }
    private val gaps by lazy { all.gapRanges(side) }

    /** [numbers] の行番号に重なる、省いた所の名前 */
    fun gapAt(numbers: IntRange): String? =
        gaps.firstOrNull { numbers.first <= it.numbers.last && numbers.last >= it.numbers.first }?.key
}

/** 省いた所の名前と、そこに入る [DiffSide] の版での行番号 */
private class GapRange(
    val key: String,
    var numbers: IntRange,
)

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
