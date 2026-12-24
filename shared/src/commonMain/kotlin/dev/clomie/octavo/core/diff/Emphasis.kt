package dev.clomie.octavo.core.diff

/**
 * 削除した行と追加した行の組で、変わった文字の範囲を [lines] の位置ごとに返す。
 *
 * 続けて並ぶ削除と追加を、上から順に組にする。
 * 共通する部分が少ない組は書き換えとみなし、範囲を返さない。
 */
fun emphasize(lines: List<DiffLine>): Map<Int, List<IntRange>> {
    val ranges = mutableMapOf<Int, List<IntRange>>()
    var index = 0
    while (index < lines.size) {
        val removed = lines.takeKind(index, DiffLine.Kind.Removed)
        val added = lines.takeKind(index + removed.size, DiffLine.Kind.Added)
        for (pair in 0 until minOf(removed.size, added.size)) {
            val (old, new) = changedRanges(removed[pair].text, added[pair].text) ?: continue
            ranges[index + pair] = old
            ranges[index + removed.size + pair] = new
        }
        index += (removed.size + added.size).coerceAtLeast(1)
    }
    return ranges
}

private fun List<DiffLine>.takeKind(
    from: Int,
    kind: DiffLine.Kind,
): List<DiffLine> {
    var end = from
    while (end < size && this[end].kind == kind) end++
    return subList(from.coerceAtMost(size), end.coerceAtLeast(from).coerceAtMost(size))
}

/** 語の単位で比べ、変わった範囲を返す。似ていなければ null を返す */
internal fun changedRanges(
    before: String,
    after: String,
): Pair<List<IntRange>, List<IntRange>>? {
    if (before.length > MAX_LENGTH || after.length > MAX_LENGTH) return null
    val old = Token.findAll(before).map { it.range }.toList()
    val new = Token.findAll(after).map { it.range }.toList()

    fun same(
        oldIndex: Int,
        newIndex: Int,
    ) = before.regionMatches(
        old[oldIndex].first,
        after,
        new[newIndex].first,
        maxOf(old[oldIndex].length, new[newIndex].length),
    ) && old[oldIndex].length == new[newIndex].length

    var start = 0
    while (start < old.size && start < new.size && same(start, start)) start++
    var end = 0
    while (end < old.size - start && end < new.size - start && same(old.lastIndex - end, new.lastIndex - end)) end++

    // 前後の同じ部分を除いた残りで、最長の共通部分列を求める
    val rows = old.size - start - end
    val columns = new.size - start - end
    val lengths = Array(rows + 1) { IntArray(columns + 1) }
    for (row in rows - 1 downTo 0) {
        for (column in columns - 1 downTo 0) {
            lengths[row][column] =
                if (same(start + row, start + column)) {
                    lengths[row + 1][column + 1] + 1
                } else {
                    maxOf(lengths[row + 1][column], lengths[row][column + 1])
                }
        }
    }
    val oldChanged = BooleanArray(old.size) { it in start until old.size - end }
    val newChanged = BooleanArray(new.size) { it in start until new.size - end }
    var row = 0
    var column = 0
    while (row < rows && column < columns) {
        when {
            same(start + row, start + column) -> {
                oldChanged[start + row++] = false
                newChanged[start + column++] = false
            }

            lengths[row + 1][column] >= lengths[row][column + 1] -> {
                row++
            }

            else -> {
                column++
            }
        }
    }

    fun words(
        text: String,
        tokens: List<IntRange>,
    ) = tokens.indices.filterNot { text[tokens[it].first].isWhitespace() }

    val oldWords = words(before, old)
    val unchanged = oldWords.count { !oldChanged[it] }
    // 短い行の語は、無関係な長い行にも見つかりやすいため、両方の行の語の数の平均と比べ、3 分の 1 以上が同じかを見る
    val isSimilar = unchanged > 0 && unchanged * 6 >= oldWords.size + words(after, new).size
    return if (isSimilar) Pair(joinRanges(before, old, oldChanged), joinRanges(after, new, newChanged)) else null
}

/** 空白だけを挟んで続く範囲を 1 つにつなぐ */
private fun joinRanges(
    text: String,
    tokens: List<IntRange>,
    changed: BooleanArray,
): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    tokens.forEachIndexed { index, token ->
        if (!changed[index]) return@forEachIndexed
        val last = ranges.lastOrNull()
        if (last != null && text.substring(last.last + 1, token.first).isBlank()) {
            ranges[ranges.lastIndex] = last.first..token.last
        } else {
            ranges += token
        }
    }
    return ranges
}

private val IntRange.length get() = last - first + 1

/** 語・空白・記号 1 文字を、比べる単位にする。漢字やかなは 1 文字ずつ比べる */
private val Token = Regex("""[A-Za-z0-9_]+|\s+|[^A-Za-z0-9_\s]""")

/** これより長い行は、比べるのに時間がかかるため強調しない */
private const val MAX_LENGTH = 500
