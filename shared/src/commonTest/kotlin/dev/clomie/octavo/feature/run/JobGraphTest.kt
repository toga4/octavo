package dev.clomie.octavo.feature.run

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.clomie.octavo.core.actions.RunState
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JobGraphTest {
    /** 分かれたジョブの間に、合流するジョブを置く */
    @Test
    fun centersJobBetweenItsNeeds() {
        val placed =
            place(listOf(box("a")), listOf(box("b", "a"), box("c", "a")), listOf(box("d", "b", "c"), box("e", "c")))

        assertEquals(
            mapOf(
                "a" to IntOffset(0, 0),
                "b" to IntOffset(120, 0),
                "c" to IntOffset(120, 50),
                "d" to IntOffset(248, 13),
                "e" to IntOffset(248, 63),
            ),
            placed.boxes,
        )
        assertEquals(IntSize(348, 103), placed.size)
        val straight =
            GraphLine("a", setOf("b"), IntOffset(100, 20), IntOffset(120, 20), startsAtBox = true, endsAtBox = true)
        assertEquals(straight, placed.lines.first())
        // 1 つのジョブから出る線は、同じ位置で曲げる
        assertEquals(110, placed.lines[1].turn)
    }

    /** 列を飛ばす線は、間の列の箱に重ならない */
    @Test
    fun keepsLinesOffBoxes() {
        val placed =
            place(
                listOf(box("a"), box("lint")),
                listOf(box("b", "a"), box("c", "a"), box("doc", "a")),
                listOf(box("d", "b", "c", "lint"), box("e", "b", "doc")),
            )

        val lane = placed.lines.single { !it.startsAtBox && !it.endsAtBox }

        assertEquals("lint", lane.from)
        assertEquals(setOf("d"), lane.to)
        assertEquals(placed.boxes.getValue("b").x, lane.start.x)
        assertTrue(
            listOf("b", "c", "doc").none {
                lane.start.y in
                    placed.boxes
                        .getValue(it)
                        .y
                        .let { y -> y..y + BOX.height }
            },
        )
    }

    /** 大きいワークフローでも、箱が重ならない */
    @Test
    fun placesManyBoxesWithoutOverlap() {
        val first = (1..10).map { box("a$it") }
        val second = (1..40).map { box("b$it", "a${it % 10 + 1}") }
        val third = (1..40).map { box("c$it", "b$it", "a${it % 7 + 1}") }

        val placed = place(first, second, third)

        listOf(first, second, third).forEach { column ->
            val tops = column.map { placed.boxes.getValue(it.id).y }.sorted()
            assertTrue(tops.zipWithNext().all { (upper, lower) -> lower - upper >= BOX.height + 10 })
            assertTrue(tops.first() >= 0 && tops.last() + BOX.height <= placed.size.height)
        }
    }

    /** つながらないジョブの線が同じ所を通ると、つながって見える */
    @Test
    fun keepsUnrelatedLinesApart() {
        repeat(200) { seed ->
            val placed = JobGraph(randomColumns(Random(seed))).merged().place()

            val segments = placed.lines.flatMap { line -> line.segments().map { line to it } }
            segments.forEachIndexed { index, (line, segment) ->
                segments.drop(index + 1).forEach { (other, otherSegment) ->
                    assertTrue(
                        !segment.overlaps(otherSegment) || placed.areRelated(line, other),
                        "$seed: $line と $other が重なる",
                    )
                }
            }
        }
    }

    /** ファイルに書いた順では交わる線を、並べ替えてほどく */
    @Test
    fun untanglesLines() {
        val first = listOf(box("a"), box("b"), box("c"))
        val second = listOf(box("z", "c"), box("y", "b"), box("x", "a", "b"))

        val placed = place(first, second)

        assertEquals(listOf("x", "y", "z"), second.map { it.id }.sortedBy { placed.boxes.getValue(it).y })
    }

    /** 前と後のつながりが同じジョブをまとめる。行列の箱は、ほかのジョブとまとめない */
    @Test
    fun mergesJobsWithSameNeighbors() {
        val matrix = box("test", "a").copy(title = "test")
        val graph =
            JobGraph(
                listOf(
                    listOf(box("a"), box("b")),
                    listOf(box("c", "a"), box("d", "a"), box("e", "b"), matrix),
                    listOf(box("f", "c", "d", "test"), box("g", "e")),
                ),
            )

        val merged = graph.merged()

        assertEquals(listOf(listOf("a", "b"), listOf("c", "e", "test"), listOf("f", "g")), merged.ids())
        assertEquals(
            listOf("c", "d"),
            merged.columns[1]
                .first()
                .rows
                .map { it.name },
        )
        assertEquals(listOf("c", "test"), merged.columns[2].first().needs)
    }

    /** 選んだジョブの前と後だけを、離れた列まで目立たせる */
    @Test
    fun findsRelatives() {
        val graph =
            JobGraph(
                listOf(
                    listOf(box("a"), box("b")),
                    listOf(box("c", "a"), box("d", "b")),
                    listOf(box("e", "c", "b"), box("f", "d")),
                    listOf(box("g", "e"), box("h", "f")),
                ),
            )

        val relatives = graph.relativesOf("c")

        assertEquals(listOf("a", "c", "e", "g"), graph.boxes.filter { it in relatives }.map { it.id })
        assertEquals(
            setOf("a" to setOf("c"), "c" to setOf("e"), "e" to setOf("g")),
            graph
                .place()
                .lines
                .filter { it in relatives }
                .map { it.from to it.to }
                .toSet(),
        )
        // e が待つ b の線は、c を通らない
        val upper = graph.relativesOf("e")
        assertTrue(
            graph
                .place()
                .lines
                .filter { it.from == "b" }
                .any { it in upper },
        )
        assertTrue(
            graph
                .place()
                .lines
                .filter { it.from == "b" && it.to == setOf("d") }
                .none { it in upper },
        )
    }

    @Test
    fun foldsLongBox() {
        val rows =
            List(30) { JobRow("$it", if (it == 20) RunState.Failed else RunState.Passed, job = null) } +
                JobRow("running", RunState.Running, job = null)
        val long = JobBox("test", "test", rows, needs = emptyList())
        val short = long.copy(rows = rows.take(6))
        val merged = long.copy(title = null)

        assertEquals(listOf("20", "running"), long.mainRows.map { it.name })
        assertEquals(6, short.mainRows.size)
        assertEquals(listOf(true, false, false), listOf(long.isLong, short.isLong, merged.isLong))
    }

    private fun place(vararg columns: List<JobBox>): PlacedGraph = JobGraph(columns.toList()).place()

    private fun JobGraph.place(): PlacedGraph =
        toLayers().place(
            boxes.associate { it.id to IntSize(BOX.width, BOX.height * it.rows.size) },
            GraphSpacing(betweenBoxes = 10, lane = 8, beforeTurn = 10, betweenTurns = 8, betweenLines = 7, reach = 8),
        )

    private fun JobGraph.ids() = columns.map { column -> column.map { it.id } }

    private fun randomColumns(random: Random): List<List<JobBox>> =
        (0..<random.nextInt(2, 6)).runningFold(listOf(box("0-0"), box("0-1"), box("0-2"))) { before, column ->
            List(random.nextInt(1, 9)) { index ->
                box(
                    "${column + 1}-$index",
                    *before
                        .shuffled(random)
                        .take(random.nextInt(1, 4))
                        .map { it.id }
                        .toTypedArray(),
                )
            }
        }

    private fun GraphLine.segments(): List<Pair<IntOffset, IntOffset>> {
        if (turn == null) return listOf(start to end)
        val upper = IntOffset(turn, start.y)
        val lower = IntOffset(turn, end.y)
        return listOf(start to upper, upper to lower, lower to end)
    }

    /** 同じ向きの線が、近すぎる所を並んで通る */
    private fun Pair<IntOffset, IntOffset>.overlaps(other: Pair<IntOffset, IntOffset>): Boolean {
        val isLevel = first.y == second.y
        if (isLevel != (other.first.y == other.second.y)) return false

        fun Pair<IntOffset, IntOffset>.along() =
            if (isLevel) first.x..second.x else minOf(first.y, second.y)..maxOf(first.y, second.y)

        fun Pair<IntOffset, IntOffset>.across() = if (isLevel) first.y else first.x
        val shared = minOf(along().last, other.along().last) - maxOf(along().first, other.along().first)
        return shared > 0 && abs(across() - other.across()) < MIN_DISTANCE
    }

    /** 同じジョブから出るか、同じジョブに着くか、同じ後のジョブだけにつながる 2 つのジョブから出る線は、重ねてよい */
    private fun PlacedGraph.areRelated(
        line: GraphLine,
        other: GraphLine,
    ): Boolean {
        fun endsOf(target: GraphLine) =
            lines.filter { it.from == target.from && it.start == target.start }.map { it.end }.toSet()
        return line.from == other.from || line.end == other.end || endsOf(line) == endsOf(other)
    }

    private fun box(
        id: String,
        vararg needs: String,
    ) = JobBox(id, title = null, listOf(JobRow(id, RunState.Passed, job = null)), needs.toList())

    private companion object {
        const val MIN_DISTANCE = 5
        val BOX = IntSize(100, 40)
    }
}
