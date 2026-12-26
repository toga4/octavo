package dev.clomie.octavo.feature.run

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import kotlin.math.roundToInt

/** ジョブの流れ図。右の列のジョブは、線でつないだ左のジョブが終わるのを待つ */
internal data class JobGraph(
    val columns: List<List<JobBox>>,
) {
    val boxes: List<JobBox> get() = columns.flatten()
}

/** ワークフローのファイルに書いたジョブ 1 つ */
internal data class JobBox(
    val id: String,
    /** [rows] が 2 つ以上のときに、まとめて呼ぶ名前 */
    val title: String?,
    val rows: List<JobRow>,
    /** 線でつなぐ前のジョブ */
    val needs: List<String>,
) {
    val hasFailed: Boolean get() = rows.any { it.state == RunState.Failed }

    /** 箱が長くなりすぎるため、初めは一部の行だけを見せる */
    val isLong: Boolean get() = rows.size > MAX_ROWS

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

/** 箱と線の間隔 (px) */
internal data class GraphSpacing(
    val betweenColumns: Int,
    val betweenBoxes: Int,
    /** 列を飛ばす線が、間の列で通る高さ */
    val lane: Int,
)

/** 位置を決めた流れ図 */
internal class PlacedGraph(
    val size: IntSize,
    /** 箱の左上の位置。[JobBox.id] ごとに持つ */
    val boxes: Map<String, IntOffset>,
    val lines: List<GraphLine>,
)

/** 前のジョブの右の端から、後のジョブの左の端までの線。2 点ずつ、曲線とまっすぐな線を交互に続ける */
internal data class GraphLine(
    val points: List<IntOffset>,
)

/** 箱の大きさ [sizes] から、位置と線を決める。大きさは [JobBox.id] ごとに渡す */
internal fun JobGraph.place(
    sizes: Map<String, IntSize>,
    spacing: GraphSpacing,
): PlacedGraph {
    val placer = GraphPlacer(sizes, spacing)
    columns.forEachIndexed { index, column ->
        val later =
            columns
                .drop(index + 1)
                .flatten()
                .flatMap { it.needs }
                .toSet()
        placer.add(column, later)
    }
    return placer.toGraph()
}

/** 左の列から順に、箱を置く */
private class GraphPlacer(
    private val sizes: Map<String, IntSize>,
    private val spacing: GraphSpacing,
) {
    private val boxes = mutableMapOf<String, IntOffset>()
    private val lines = mutableListOf<GraphLine>()

    /** 前のジョブごとの、ここまで引いた線 */
    private val paths = mutableMapOf<String, List<IntOffset>>()
    private var left = 0
    private var bottom = 0

    /** [later] は、右の列にある箱が待つジョブ。この列に箱が無ければ、線だけを通す */
    fun add(
        column: List<JobBox>,
        later: Set<String>,
    ) {
        val boxSlots =
            column.map { Slot(it.id, sizes.getValue(it.id).height, it.needs.map(::endOf).averageOrNull(), it) }
        val laneSlots =
            paths.keys.filter { it in later }.map { Slot(it, spacing.lane, endOf(it), box = null) }
        // 前のジョブと同じ高さに近い順に並べると、線の交わりが減る
        val slots = (boxSlots + laneSlots).sortedBy { it.goal ?: 0.0 }
        val width = column.maxOf { sizes.getValue(it.id).width }
        val tops = slots.runningFold(0) { top, slot -> top + slot.height + spacing.betweenBoxes }
        // 列の全体を、前のジョブの高さに寄せる
        val distances = slots.mapIndexedNotNull { index, slot -> slot.goal?.minus(tops[index] + slot.height / 2) }
        val start = (distances.averageOrNull() ?: 0.0).roundToInt().coerceAtLeast(0)

        val nextPaths = mutableMapOf<String, List<IntOffset>>()
        slots.forEachIndexed { index, slot ->
            val y = start + tops[index]
            val entry = IntOffset(left, y + slot.height / 2)
            val exit = IntOffset(left + width, entry.y)
            if (slot.box == null) {
                nextPaths[slot.id] = paths.getValue(slot.id) + entry + exit
            } else {
                boxes[slot.id] = IntOffset(left, y)
                slot.box.needs.mapTo(lines) { GraphLine(paths.getValue(it) + entry) }
                nextPaths[slot.id] = listOf(exit)
            }
            bottom = maxOf(bottom, y + slot.height)
        }
        paths.clear()
        paths += nextPaths
        left += width + spacing.betweenColumns
    }

    fun toGraph() = PlacedGraph(IntSize((left - spacing.betweenColumns).coerceAtLeast(0), bottom), boxes, lines)

    private fun endOf(id: String): Double =
        paths
            .getValue(id)
            .last()
            .y
            .toDouble()

    /** 列の中の、箱か、線の通り道 */
    private class Slot(
        val id: String,
        val height: Int,
        /** 前のジョブの高さ。前のジョブが無ければ null */
        val goal: Double?,
        val box: JobBox?,
    )
}

private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()
