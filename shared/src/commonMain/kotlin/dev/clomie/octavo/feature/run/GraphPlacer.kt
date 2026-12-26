package dev.clomie.octavo.feature.run

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.roundToInt

/** 箱と線の間隔 (px) */
internal data class GraphSpacing(
    val betweenBoxes: Int,
    /** 列を飛ばす線が、間の列で通る高さ */
    val lane: Int,
    /** 箱の端から、線を縦に曲げる位置まで */
    val beforeTurn: Int,
    /** 線の縦の部分の間隔 */
    val betweenTurns: Int,
    /** つながらない線の、横の部分の間隔 */
    val betweenLines: Int,
    /** 線をまっすぐにするために、箱の真ん中からずらしてよい長さ */
    val reach: Int,
)

/** 位置を決めた流れ図 */
internal class PlacedGraph(
    val size: IntSize,
    /** 箱の左上の位置。[JobBox.id] ごとに持つ */
    val boxes: Map<String, IntOffset>,
    val lines: List<GraphLine>,
)

/** 前のジョブから出る線のうち、隣の列までの部分か、列を通り抜ける部分 */
internal data class GraphLine(
    /** 線が出るジョブ */
    val from: String,
    /** 線の先にあるジョブ。列を飛ばす線では、その先で分かれたすべてのジョブ */
    val to: Set<String>,
    val start: IntOffset,
    val end: IntOffset,
    /** 縦に曲がる位置。まっすぐな線では null */
    val turn: Int? = null,
    val startsAtBox: Boolean = false,
    val endsAtBox: Boolean = false,
)

/** 箱の大きさ [sizes] から、位置と線を決める。大きさは [JobBox.id] ごとに渡す */
internal fun GraphLayers.place(
    sizes: Map<String, IntSize>,
    spacing: GraphSpacing,
): PlacedGraph {
    val placer = GraphPlacer(this, sizes, spacing)
    columns.forEach(placer::add)
    return placer.toGraph()
}

/** 左の列から順に、箱と線を置く */
private class GraphPlacer(
    private val layers: GraphLayers,
    private val sizes: Map<String, IntSize>,
    private val spacing: GraphSpacing,
) {
    private val boxes = mutableMapOf<String, IntOffset>()
    private val lines = mutableListOf<GraphLine>()

    /** 線が出入りする高さ */
    private val heights = mutableMapOf<GraphSlot, Int>()
    private var before = emptyList<GraphSlot>()
    private var right = 0
    private var bottom = 0

    fun add(column: List<GraphSlot>) {
        val tops = topsOf(column)
        column.forEachIndexed { index, slot -> heights[slot] = tops[index] + slot.height / 2 }
        val entries = column.filter { layers.previous[it].orEmpty().isNotEmpty() }.associateWith(::entryOf)
        // 通り道は箱を持たないため、線が入る高さのまま通り抜ける
        entries.filterKeys { it.box == null }.forEach { (slot, y) -> heights[slot] = y }

        val left = if (before.isEmpty()) 0 else connect(entries)
        val width = column.mapNotNull { it.box }.maxOf { sizes.getValue(it.id).width }
        column.forEachIndexed { index, slot ->
            if (slot.box == null) {
                val y = heights.getValue(slot)
                lines += GraphLine(slot.job, layers.targetsOf(slot), IntOffset(left, y), IntOffset(left + width, y))
            } else {
                boxes[slot.box.id] = IntOffset(left, tops[index])
            }
            bottom = maxOf(bottom, tops[index] + slot.height)
        }
        before = column
        right = left + width
    }

    fun toGraph() = PlacedGraph(IntSize(right, bottom), boxes, lines)

    private val GraphSlot.height: Int get() = if (box == null) spacing.lane else sizes.getValue(box.id).height

    /** 前のジョブの高さに近づける。前のジョブが無ければ、上の隣に続ける */
    private fun topsOf(column: List<GraphSlot>): List<Int> {
        val offsets = column.runningFold(0) { top, slot -> top + slot.height + spacing.betweenBoxes }
        val shifts =
            column.mapIndexed { index, slot ->
                val needs = layers.previous[slot].orEmpty().map(heights::getValue)
                if (needs.isEmpty()) null else needs.average() - slot.height / 2 - offsets[index]
            }
        return shifts.inOrder().mapIndexed { index, shift -> offsets[index] + shift.coerceAtLeast(0.0).roundToInt() }
    }

    /**
     * [slot] に線が入る高さ。
     *
     * 前のジョブと 1 対 1 でつながるか、前のジョブがほかへ分かれないときは、高さをそろえて線をまっすぐにする。
     * それ以外のジョブから出る線と同じ高さで入ると、別のジョブにつながって見えるため、間を空ける。
     */
    private fun entryOf(slot: GraphSlot): Int {
        val center = heights.getValue(slot)
        val needs = layers.previous.getValue(slot)
        val (direct, others) =
            before
                .filter { layers.next.getValue(it).isNotEmpty() }
                .partition { it in needs && (needs.size == 1 || layers.next.getValue(it).size == 1) }
                .let { (direct, others) -> direct.map(heights::getValue) to others.map(heights::getValue) }

        fun isFree(y: Int) = others.all { abs(it - y) >= spacing.betweenLines }
        val straight = direct.filter { slot.box != null && abs(it - center) <= spacing.reach && isFree(it) }
        val apart = others.flatMap { listOf(it - spacing.betweenLines, it + spacing.betweenLines) }
        return straight.minByOrNull { abs(it - center) }
            ?: (apart + center).filter(::isFree).minBy { abs(it - center) }
    }

    /** 前の列から [entries] まで線を引き、次の列の左の端を返す */
    private fun connect(entries: Map<GraphSlot, Int>): Int {
        val bundles =
            before
                .filter { layers.next.getValue(it).isNotEmpty() }
                .groupBy { layers.next.getValue(it).toSet() }
                .map { (ends, starts) ->
                    LineBundle(starts.associateWith(heights::getValue), ends.associateWith(entries::getValue))
                }
        val turns = bundles.arrangeTurns(spacing.betweenBoxes)
        val left = right + spacing.beforeTurn * 2 + (turns.values.maxOrNull() ?: 0) * spacing.betweenTurns
        bundles.forEach { bundle ->
            val turn = turns[bundle]?.let { right + spacing.beforeTurn + it * spacing.betweenTurns }
            bundle.starts.forEach { (start, startY) ->
                bundle.ends.mapTo(lines) { (end, endY) ->
                    GraphLine(
                        from = start.job,
                        to = layers.targetsOf(end),
                        start = IntOffset(right, startY),
                        end = IntOffset(left, endY),
                        turn = turn.takeIf { startY != endY },
                        startsAtBox = start.box != null,
                        endsAtBox = end.box != null,
                    )
                }
            }
        }
        return left
    }
}

/**
 * 上から順に並ぶものの、ずらす長さを、下ほど小さくならないように直す。
 *
 * 下のものが上のものより大きく上へ寄ると重なるため、2 つを同じ長さの平均にそろえる。null は、隣に合わせる。
 */
private fun List<Double?>.inOrder(): List<Double> {
    val blocks = mutableListOf<Block>()
    forEach { shift ->
        var block = Block(1, listOfNotNull(shift))
        while (blocks.isNotEmpty() && !blocks.last().isAbove(block)) {
            block = blocks.removeAt(blocks.lastIndex) + block
        }
        blocks += block
    }
    return blocks.flatMap { block -> List(block.size) { block.mean ?: 0.0 } }
}

/** 同じ長さだけずらす、隣り合うもの */
private class Block(
    val size: Int,
    private val shifts: List<Double>,
) {
    val mean: Double? = if (shifts.isEmpty()) null else shifts.average()

    fun isAbove(block: Block): Boolean = mean != null && block.mean != null && mean < block.mean

    operator fun plus(block: Block) = Block(size + block.size, shifts + block.shifts)
}
