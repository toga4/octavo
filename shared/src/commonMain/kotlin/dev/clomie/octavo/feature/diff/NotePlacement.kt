package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.notes.Note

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
    fun DiffRow.Line.number() = if (note.side == Note.Side.After) line.newNumber else line.oldNumber
    val lines = rows.filterIsInstance<DiffRow.Line>().filter { it.number() != null }
    val size = note.code.size
    return (0..lines.size - size)
        .filter { start ->
            (0 until size).all { lines[start + it].line.text == note.code[it] } &&
                // 省いた所をまたぐ並びは、続いた行ではない
                lines[start + size - 1].number()!! - lines[start].number()!! == size - 1
        }.minByOrNull { kotlin.math.abs(lines[it].number()!! - note.start) }
        ?.let { lines[it + size - 1] }
}
