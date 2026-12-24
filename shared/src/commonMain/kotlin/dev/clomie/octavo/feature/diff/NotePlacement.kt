package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.notes.Note
import kotlin.math.abs

/** 1 つのファイルのコメントを見せる場所 */
internal class NotePlacement(
    /** [DiffRow.Line] の名前ごとの、その行の下に見せるコメント */
    val byRow: Map<String, List<Note>>,
    /** 書いた行が今の差分に見つからず、ファイルの見出しの下に見せるコメント */
    val detached: List<Note>,
) {
    companion object {
        val Empty = NotePlacement(emptyMap(), emptyList())
    }
}

/**
 * [notes] を付けた行を探す。
 *
 * push で行がずれても追えるように、書いた時点のコードと同じ行のうち、元の行番号にいちばん近いものを選ぶ。
 */
internal fun DiffRowList.place(notes: List<Note>): NotePlacement {
    if (notes.isEmpty()) return NotePlacement.Empty
    val byRow = mutableMapOf<String, MutableList<Note>>()
    val detached = mutableListOf<Note>()
    for (note in notes) {
        val row = findRow(note)
        if (row == null) detached += note else byRow.getOrPut(row.key) { mutableListOf() } += note
    }
    return NotePlacement(byRow, detached)
}

/** [note] の最後の行 */
private fun DiffRowList.findRow(note: Note): DiffRow.Line? {
    val size = note.code.size
    return rows
        .filterIsInstance<DiffRow.Line>()
        .numberedIn(note.side)
        .windowed(size)
        .filter { lines ->
            // 省いた所をまたぐ並びは、続いた行ではない
            lines.last().number - lines.first().number == size - 1 &&
                lines.indices.all { lines[it].row.line.text == note.code[it] }
        }.minByOrNull { abs(it.first().number - note.start) }
        ?.last()
        ?.row
}
