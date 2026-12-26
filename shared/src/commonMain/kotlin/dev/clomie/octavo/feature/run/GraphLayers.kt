package dev.clomie.octavo.feature.run

/** 列の中に並べるもの。ジョブの箱か、列を飛ばす線の通り道 */
internal class GraphSlot(
    /** 箱のジョブ。通り道では、線が出るジョブ */
    val job: String,
    /** 通り道では null */
    val box: JobBox?,
) {
    fun follows(slot: GraphSlot): Boolean = if (box == null) job == slot.job else slot.job in box.needs
}

/** 列ごとに並べたものと、隣の列とのつながり */
internal class GraphLayers(
    val columns: List<List<GraphSlot>>,
    /** 右の列でつながるもの */
    val next: Map<GraphSlot, List<GraphSlot>>,
    /** 左の列でつながるもの */
    val previous: Map<GraphSlot, List<GraphSlot>>,
) {
    /** [slot] か、その先の列で線が着くジョブ */
    fun targetsOf(slot: GraphSlot): Set<String> =
        if (slot.box == null) next.getValue(slot).flatMap(::targetsOf).toSet() else setOf(slot.box.id)
}

/** 列を飛ばす線の通り道を足し、線の交わりが少なくなるように並べる */
internal fun JobGraph.toLayers(): GraphLayers {
    // ジョブごとの、そのジョブを待つ箱がある最後の列
    val last = mutableMapOf<String, Int>()
    columns.forEachIndexed { index, column -> column.flatMap { it.needs }.forEach { last[it] = index } }
    val slots =
        columns.mapIndexed { index, column ->
            val passing = columns.take(index).flatten().filter { (last[it.id] ?: 0) > index }
            column.map { GraphSlot(it.id, it) } + passing.map { GraphSlot(it.id, box = null) }
        }
    val pairs = slots.zipWithNext()
    val next = pairs.flatMap { (left, right) -> left.map { from -> from to right.filter { it.follows(from) } } }.toMap()
    val previous = pairs.flatMap { (left, right) -> right.map { to -> to to left.filter(to::follows) } }.toMap()
    return GraphLayers(SlotSorter(next, previous).sort(slots), next, previous)
}

/** 線の交わりが少なくなるように、列の中の順を選ぶ */
private class SlotSorter(
    private val next: Map<GraphSlot, List<GraphSlot>>,
    private val previous: Map<GraphSlot, List<GraphSlot>>,
) {
    /** 交わりの数が変わらなければ、[columns] の順を保つ */
    fun sort(columns: List<List<GraphSlot>>): List<List<GraphSlot>> {
        val candidates =
            generateSequence(0 to columns) { (round, current) ->
                val swept =
                    if (round % 2 == 0) {
                        current.sweep(previous)
                    } else {
                        current.asReversed().sweep(next).asReversed()
                    }
                round + 1 to swept
            }.take(ROUNDS).map { (_, current) -> swapNeighbors(current) }
        return (sequenceOf(columns) + candidates).minBy(::countCrossings)
    }

    /** 2 つ目の列から順に、[links] でつながる手前の列の位置に近い順に並べる。つながりが無ければ一番下に置く */
    private fun List<List<GraphSlot>>.sweep(links: Map<GraphSlot, List<GraphSlot>>): List<List<GraphSlot>> =
        drop(1).runningFold(first()) { near, column ->
            val places = near.places()
            column.sortedBy { slot ->
                val linked = links[slot].orEmpty()
                if (linked.isEmpty()) Double.MAX_VALUE else linked.map(places::getValue).average()
            }
        }

    /** 交わりが減る間、上下の隣どうしを入れ替える */
    private fun swapNeighbors(columns: List<List<GraphSlot>>): List<List<GraphSlot>> {
        val result = columns.toMutableList()
        do {
            var isChanged = false
            result.indices.forEach { index ->
                val swapped = swapInColumn(result, index)
                isChanged = isChanged || swapped != result[index]
                result[index] = swapped
            }
        } while (isChanged)
        return result
    }

    private fun swapInColumn(
        columns: List<List<GraphSlot>>,
        index: Int,
    ): List<GraphSlot> {
        val left = columns.getOrNull(index - 1).orEmpty().places()
        val right = columns.getOrNull(index + 1).orEmpty().places()
        val column = columns[index].toMutableList()

        fun crossings(
            upper: GraphSlot,
            lower: GraphSlot,
        ) = crossings(upper, lower, previous, left) + crossings(upper, lower, next, right)
        for (lower in 1..column.lastIndex) {
            val upper = lower - 1
            if (crossings(column[lower], column[upper]) < crossings(column[upper], column[lower])) {
                column[upper] = column[lower].also { column[lower] = column[upper] }
            }
        }
        return column
    }

    private fun countCrossings(columns: List<List<GraphSlot>>): Int =
        columns.zipWithNext().sumOf { (column, right) ->
            val places = right.places()
            column.indices.sumOf { upper ->
                (upper + 1..column.lastIndex).sumOf { crossings(column[upper], column[it], next, places) }
            }
        }

    /** [upper] を [lower] の上に置いたときに、2 つから出る線が交わる数 */
    private fun crossings(
        upper: GraphSlot,
        lower: GraphSlot,
        links: Map<GraphSlot, List<GraphSlot>>,
        places: Map<GraphSlot, Int>,
    ): Int {
        val lowerPlaces = links[lower].orEmpty().map(places::getValue)
        return links[upper].orEmpty().sumOf { end -> lowerPlaces.count { it < places.getValue(end) } }
    }

    private fun List<GraphSlot>.places(): Map<GraphSlot, Int> = withIndex().associate { (index, slot) -> slot to index }

    private companion object {
        const val ROUNDS = 8
    }
}
