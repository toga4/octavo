package dev.clomie.octavo.feature.run

/** 同じ後のジョブにつながる線の束。縦の部分を 1 本にまとめる。高さは、箱か通り道ごとに持つ */
internal class LineBundle(
    val starts: Map<GraphSlot, Int>,
    val ends: Map<GraphSlot, Int>,
) {
    /** 縦の部分の、上の端から下の端まで */
    val span: IntRange = (starts.values + ends.values).let { it.min()..it.max() }

    val isStraight: Boolean get() = span.first == span.last

    /** 縦の部分を [right] の左に置いたときに、2 つの束が交わる数 */
    fun crossings(right: LineBundle): Int {
        val leaving = ends.count { (slot, y) -> slot !in right.ends && y in right.span }
        val arriving = right.starts.values.count { it in span }
        return leaving + arriving
    }
}

/**
 * 縦の部分を置く位置を、左から 0・1・2 と数えて返す。まっすぐな束は含まない。
 *
 * 交わりが少なくなる順に並べ、縦の部分が [gap] より近ければ別の位置に分ける。
 */
internal fun List<LineBundle>.arrangeTurns(gap: Int): Map<LineBundle, Int> {
    val turns = mutableMapOf<LineBundle, Int>()
    filterNot { it.isStraight }.sortedByCrossings().forEach { bundle ->
        turns[bundle] =
            turns
                .filterKeys { it.span.first - gap < bundle.span.last && bundle.span.first - gap < it.span.last }
                .values
                .maxOfOrNull { it + 1 } ?: 0
    }
    return turns
}

/** 1 つずつ、交わりが最も少なくなる所へ動かす。動かしても減らなくなるまで繰り返す */
private fun List<LineBundle>.sortedByCrossings(): List<LineBundle> {
    val order = sortedBy { it.starts.values.average() }.toMutableList()
    val costs = associateWith { left -> associateWith { right -> left.crossings(right) } }
    do {
        var isChanged = false
        forEach { bundle ->
            val current = order.indexOf(bundle)
            order.removeAt(current)
            // 左の端から 1 つずつ右へ動かしたときの、交わりの増減
            val totals =
                order.runningFold(0) { total, other ->
                    total + costs.getValue(other).getValue(bundle) - costs.getValue(bundle).getValue(other)
                }
            val best = totals.indices.minBy { totals[it] }
            val isBetter = totals[best] < totals[current]
            order.add(if (isBetter) best else current, bundle)
            isChanged = isChanged || isBetter
        }
    } while (isChanged)
    return order
}
