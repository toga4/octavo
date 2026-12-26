package dev.clomie.octavo.feature.run

import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState

/** ジョブの流れ図。右の列のジョブは、線でつないだ左のジョブが終わるのを待つ */
internal data class JobGraph(
    val columns: List<List<JobBox>>,
) {
    val boxes: List<JobBox> get() = columns.flatten()
}

/** ワークフローのファイルに書いたジョブ 1 つか、[merged] でまとめたジョブ */
internal data class JobBox(
    val id: String,
    /** 1 つのジョブから GitHub が作った [rows] を、まとめて呼ぶ名前。ほかの箱では null */
    val title: String?,
    val rows: List<JobRow>,
    /** 線でつなぐ前のジョブ */
    val needs: List<String>,
) {
    val hasFailed: Boolean get() = rows.any { it.state == RunState.Failed }

    /** 箱が長くなりすぎるため、初めは一部の行だけを見せる。別々のジョブをまとめた箱では、すべての行を見せる */
    val isLong: Boolean get() = title != null && rows.size > MAX_ROWS

    /** 畳んだときに見せる行。失敗したものと、動いているものを選ぶ */
    val mainRows: List<JobRow>
        get() =
            if (isLong) {
                rows.filter { it.state in MainStates }.sortedBy { MainStates.indexOf(it.state) }.take(MAX_ROWS)
            } else {
                rows
            }

    private companion object {
        const val MAX_ROWS = 6
        val MainStates = listOf(RunState.Failed, RunState.Waiting, RunState.Running)
    }
}

internal data class JobRow(
    val name: String,
    val state: RunState,
    /** GitHub がまだ作っていないか、作らずに終わったジョブは null */
    val job: Job?,
)

/** 前と後のつながりがどちらも同じジョブを、1 つの箱にまとめ、線を減らす */
internal fun JobGraph.merged(): JobGraph {
    val after = boxes.flatMap { box -> box.needs.map { it to box.id } }.groupBy({ it.first }, { it.second })
    val groups =
        columns.map { column ->
            // 行列のように、もう 2 つ以上の行を持つ箱は、ほかのジョブとまとめない
            column
                .groupBy { if (it.title == null) it.needs.toSet() to after[it.id].orEmpty().toSet() else it.id }
                .values
        }
    val ids = groups.flatten().flatMap { group -> group.map { it.id to group.first().id } }.toMap()
    return JobGraph(
        groups.map { column ->
            column.map { group ->
                val needs =
                    group
                        .first()
                        .needs
                        .map(ids::getValue)
                        .distinct()
                group.first().copy(rows = group.flatMap { it.rows }, needs = needs)
            }
        },
    )
}

/** 1 つのジョブの前と後に、直接か間接につながるジョブ */
internal class JobRelatives(
    private val id: String,
    private val before: Set<String>,
    private val after: Set<String>,
) {
    operator fun contains(box: JobBox): Boolean = box.id == id || box.id in before || box.id in after

    /** 前のジョブからこのジョブまでか、このジョブから後のジョブまでを通る線 */
    operator fun contains(line: GraphLine): Boolean {
        val leadsHere = line.from in before && line.to.any { it == id || it in before }
        val leavesHere = (line.from == id || line.from in after) && line.to.any { it in after }
        return leadsHere || leavesHere
    }
}

internal fun JobGraph.relativesOf(id: String): JobRelatives {
    val needs = boxes.associate { it.id to it.needs }
    val after = boxes.flatMap { box -> box.needs.map { it to box.id } }.groupBy({ it.first }, { it.second })
    return JobRelatives(id, reach(id, needs), reach(id, after))
}

/** [links] をたどって、[start] から届くジョブ */
private fun reach(
    start: String,
    links: Map<String, List<String>>,
): Set<String> =
    buildSet {
        val rest = ArrayDeque(links[start].orEmpty())
        while (rest.isNotEmpty()) {
            val id = rest.removeFirst()
            if (add(id)) rest += links[id].orEmpty()
        }
    }
