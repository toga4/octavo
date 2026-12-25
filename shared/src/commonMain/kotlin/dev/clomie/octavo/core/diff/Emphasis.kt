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
    val old = TokenizedLine(before)
    val new = TokenizedLine(after)
    val common = commonIndices(old.tokens, new.tokens) ?: return null
    val unchanged = common.count { (index, _) -> old.tokens[index].isNotBlank() }
    // 短い行の語は、無関係な長い行にも見つかりやすいため、両方の行の語の数の平均と比べ、3 分の 1 以上が同じかを見る
    val isSimilar = unchanged > 0 && unchanged * 6 >= old.wordCount + new.wordCount
    if (!isSimilar) return null
    val (oldCommon, newCommon) = common.unzip()
    return Pair(old.rangesExcept(oldCommon.toSet()), new.rangesExcept(newCommon.toSet()))
}

/** 比べる単位に分けた 1 行 */
private class TokenizedLine(
    private val text: String,
) {
    private val ranges = Token.findAll(text).map { it.range }.toList()
    val tokens = ranges.map(text::substring)
    val wordCount get() = tokens.count { it.isNotBlank() }

    /** [indices] を除いた単位の範囲。空白だけを挟んで続く範囲は 1 つにつなぐ */
    fun rangesExcept(indices: Set<Int>): List<IntRange> {
        val joined = mutableListOf<IntRange>()
        ranges.filterIndexed { index, _ -> index !in indices }.forEach { range ->
            val last = joined.lastOrNull()
            if (last != null && text.substring(last.last + 1, range.first).isBlank()) {
                joined[joined.lastIndex] = last.first..range.last
            } else {
                joined += range
            }
        }
        return joined
    }
}

/** 語・空白・記号 1 文字を、比べる単位にする。漢字やかなは 1 文字ずつ比べる */
private val Token = Regex("""[A-Za-z0-9_]+|\s+|[^A-Za-z0-9_\s]""")

/** これより長い行は、比べるのに時間がかかるため強調しない */
private const val MAX_LENGTH = 500
