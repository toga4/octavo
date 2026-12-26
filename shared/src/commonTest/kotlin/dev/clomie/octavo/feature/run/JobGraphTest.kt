package dev.clomie.octavo.feature.run

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.clomie.octavo.core.actions.RunState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JobGraphTest {
    /** 分かれたジョブの間に、合流するジョブを置く */
    @Test
    fun centersJobBetweenItsNeeds() {
        val placed = place(listOf(box("a")), listOf(box("b", "a"), box("c", "a")), listOf(box("d", "b", "c")))

        assertEquals(
            mapOf(
                "a" to IntOffset(0, 0),
                "b" to IntOffset(130, 0),
                "c" to IntOffset(130, 50),
                "d" to IntOffset(260, 25),
            ),
            placed.boxes,
        )
        assertEquals(IntSize(360, 90), placed.size)
        assertEquals(GraphLine(listOf(IntOffset(100, 20), IntOffset(130, 20))), placed.lines.first())
    }

    /** 列を飛ばす線は、間の列の箱に重ならない */
    @Test
    fun keepsLinesOffBoxes() {
        val placed =
            place(
                listOf(box("a"), box("lint")),
                listOf(box("b", "a"), box("c", "a")),
                listOf(box("d", "b", "c", "lint")),
            )

        val line = placed.lines.single { it.points.size > 2 }

        assertEquals(listOf(100, 130, 230, 260), line.points.map { it.x })
        assertEquals(line.points[1].y, line.points[2].y)
        assertTrue(
            placed.boxes
                .filterKeys { it in setOf("b", "c") }
                .values
                .none { line.points[1].y in it.y..it.y + BOX.height },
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

    @Test
    fun foldsLongBox() {
        val rows =
            List(30) { JobRow("$it", if (it == 20) RunState.Failed else RunState.Passed, job = null) } +
                JobRow("running", RunState.Running, job = null)
        val long = JobBox("test", "test", rows, needs = emptyList())
        val short = long.copy(rows = rows.take(6))

        assertEquals(listOf("20", "running"), long.mainRows.map { it.name })
        assertEquals(6, short.mainRows.size)
        assertEquals(listOf(true, false), listOf(long.isLong, short.isLong))
    }

    private fun place(vararg columns: List<JobBox>): PlacedGraph {
        val graph = JobGraph(columns.toList())
        return graph
            .place(
                graph.boxes.associate { it.id to BOX },
                GraphSpacing(betweenColumns = 30, betweenBoxes = 10, lane = 8),
            )
    }

    private fun box(
        id: String,
        vararg needs: String,
    ) = JobBox(id, title = null, listOf(JobRow(id, RunState.Passed, job = null)), needs.toList())

    private companion object {
        val BOX = IntSize(100, 40)
    }
}
