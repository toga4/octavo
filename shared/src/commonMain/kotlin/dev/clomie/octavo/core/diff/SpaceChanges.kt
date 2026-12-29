package dev.clomie.octavo.core.diff

/**
 * 空白だけが違う行を、変わっていない行とみなした差分。そのような行が無ければ、同じものを返す。
 *
 * GitHub の API は、Web の `w=1` を付けても、空白の変更を含む差分を返す。
 * 受け取った差分だけから作るため、続けて並ぶ、消した行と足した行の中だけで組にする。
 */
fun List<Hunk>.withoutSpaceChanges(): List<Hunk> {
    val joined = map { it.lines.joinSpaceChanges() }
    if (indices.all { joined[it].size == this[it].lines.size }) return this
    return flatMapIndexed { index, hunk ->
        if (joined[index].size == hunk.lines.size) {
            listOf(hunk)
        } else {
            joined[index].toHunks(hunk.oldStart, hunk.newStart)
        }
    }
}

/** 続けて並ぶ消した行と足した行のうち、空白だけが違う組を、変わっていない 1 行にまとめる */
private fun List<DiffLine>.joinSpaceChanges(): List<DiffLine> {
    val joined = mutableListOf<DiffLine>()
    var index = 0
    while (index < size) {
        val middle = endOf(DiffLine.Kind.Removed, index)
        val end = endOf(DiffLine.Kind.Added, middle)
        if (end == index) {
            joined += this[index++]
        } else {
            joined += joinSpaceChanges(subList(index, middle), subList(middle, end))
            index = end
        }
    }
    return joined
}

/** [from] から続く [kind] の行の、次の位置 */
private fun List<DiffLine>.endOf(
    kind: DiffLine.Kind,
    from: Int,
): Int {
    var index = from
    while (index < size && this[index].kind == kind) index++
    return index
}

private fun joinSpaceChanges(
    removed: List<DiffLine>,
    added: List<DiffLine>,
): List<DiffLine> {
    val common = commonIndices(removed.map { it.withoutSpaces() }, added.map { it.withoutSpaces() }).orEmpty()
    return buildList {
        var oldNext = 0
        var newNext = 0
        // 最後の組の後ろも同じように並べるため、両方の終わりを組として足す
        for ((oldIndex, newIndex) in common + (removed.size to added.size)) {
            addAll(removed.subList(oldNext, oldIndex))
            addAll(added.subList(newNext, newIndex))
            if (oldIndex < removed.size) {
                val old = removed[oldIndex]
                val new = added[newIndex]
                add(new.copy(kind = DiffLine.Kind.Context, oldNumber = old.oldNumber, oldText = old.text))
            }
            oldNext = oldIndex + 1
            newNext = newIndex + 1
        }
    }
}

/** 最後の改行の有無だけが違う行は、違う行とみなす */
private fun DiffLine.withoutSpaces(): String = text.filterNot { it.isWhitespace() } + if (hasNewline) "\n" else ""
