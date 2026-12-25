package dev.clomie.octavo.core.diff

/** [before] と [after] で同じ順に並ぶ、同じ要素の位置の組。違う所が広すぎて比べきれなければ null */
internal fun commonIndices(
    before: List<String>,
    after: List<String>,
): List<Pair<Int, Int>>? {
    val start = commonPrefixLength(before, after)
    val oldRest = before.drop(start)
    val newRest = after.drop(start)
    val end = commonPrefixLength(oldRest.asReversed(), newRest.asReversed())
    val oldMiddle = oldRest.dropLast(end)
    val newMiddle = newRest.dropLast(end)
    if (oldMiddle.size.toLong() * newMiddle.size > MAX_CELLS) return null
    val middle = longestCommonSubsequence(oldMiddle, newMiddle)
    return List(start) { it to it } +
        middle.map { (old, new) -> start + old to start + new } +
        List(end) { before.size - end + it to after.size - end + it }
}

private fun commonPrefixLength(
    before: List<String>,
    after: List<String>,
): Int = before.zip(after).takeWhile { (old, new) -> old == new }.size

private fun longestCommonSubsequence(
    before: List<String>,
    after: List<String>,
): List<Pair<Int, Int>> {
    // before の row 番目からと、after の column 番目からに共通する要素の数
    val lengths = Array(before.size + 1) { IntArray(after.size + 1) }
    for (row in before.indices.reversed()) {
        for (column in after.indices.reversed()) {
            lengths[row][column] =
                if (before[row] == after[column]) {
                    lengths[row + 1][column + 1] + 1
                } else {
                    maxOf(lengths[row + 1][column], lengths[row][column + 1])
                }
        }
    }
    val pairs = mutableListOf<Pair<Int, Int>>()
    var row = 0
    var column = 0
    while (row < before.size && column < after.size) {
        when {
            before[row] == after[column] -> pairs += row++ to column++
            lengths[row + 1][column] >= lengths[row][column + 1] -> row++
            else -> column++
        }
    }
    return pairs
}

/** 比べる表の大きさの上限。1 つの数に 4 バイトを使うため、16 MB までに抑える */
private const val MAX_CELLS = 4_000_000L
