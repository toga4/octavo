package dev.clomie.octavo.core.diff

/**
 * [before] と [after] の文を、行ごとに比べた差分。GitHub が返す差分と同じく、変わった行の前後 3 行も含める。
 *
 * 違う所が広すぎて比べきれなければ null を返す。
 */
fun diffTexts(
    before: String,
    after: String,
): List<Hunk>? {
    val old = before.toTextLines()
    val new = after.toTextLines()
    val common = commonIndices(old.map { it.key }, new.map { it.key }) ?: return null
    val lines = mutableListOf<DiffLine>()
    // まだ並べていない、初めの行
    var oldNext = 0
    var newNext = 0
    // 最後の組の後ろも同じように並べるため、両方の終わりを組として足す
    for ((oldIndex, newIndex) in common + (old.size to new.size)) {
        (oldNext until oldIndex).mapTo(lines) { old[it].toLine(DiffLine.Kind.Removed, it + 1, null) }
        (newNext until newIndex).mapTo(lines) { new[it].toLine(DiffLine.Kind.Added, null, it + 1) }
        if (oldIndex < old.size) lines += new[newIndex].toLine(DiffLine.Kind.Context, oldIndex + 1, newIndex + 1)
        oldNext = oldIndex + 1
        newNext = newIndex + 1
    }
    return lines.toHunks(oldStart = 1, newStart = 1)
}

/** 変わった行の近くだけを残し、近い所どうしは 1 つにまとめる。[oldStart] と [newStart] は、初めの行の番号 */
internal fun List<DiffLine>.toHunks(
    oldStart: Int,
    newStart: Int,
): List<Hunk> {
    val ranges = mutableListOf<IntRange>()
    forEachIndexed { index, line ->
        if (line.kind == DiffLine.Kind.Context) return@forEachIndexed
        val near = (index - CONTEXT).coerceAtLeast(0)..(index + CONTEXT).coerceAtMost(lastIndex)
        val last = ranges.lastOrNull()
        if (last != null && near.first <= last.last + 1) {
            ranges[ranges.lastIndex] = last.first..near.last
        } else {
            ranges += near
        }
    }
    return ranges.map { range ->
        val above = subList(0, range.first)
        Hunk(
            oldStart = above.count { it.oldNumber != null } + oldStart,
            newStart = above.count { it.newNumber != null } + newStart,
            lines = slice(range),
        )
    }
}

/** 行の終わりの文字も含めて比べる 1 行 */
private class TextLine(
    private val raw: String,
    private val hasNewline: Boolean,
) {
    /** 同じ行かどうかを見分ける文字列。最後の改行の有無だけが違う行も、違う行とみなす */
    val key = if (hasNewline) "$raw\n" else raw

    fun toLine(
        kind: DiffLine.Kind,
        oldNumber: Int?,
        newNumber: Int?,
    ) = DiffLine(kind, oldNumber, newNumber, raw.removeSuffix("\r"), hasNewline)
}

private fun String.toTextLines(): List<TextLine> {
    if (isEmpty()) return emptyList()
    val lines = removeSuffix("\n").split('\n')
    return lines.mapIndexed { index, line -> TextLine(line, hasNewline = index < lines.lastIndex || endsWith('\n')) }
}

private const val CONTEXT = 3
