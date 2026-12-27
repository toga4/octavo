package dev.clomie.octavo.feature.diff

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 選んだ範囲の角のつまみを引いて、範囲を変える操作を確かめる */
@OptIn(ExperimentalTestApi::class)
class RangeHandlesTest : DiffScreenFixture() {
    @Test
    fun widensAndNarrowsRangeWithHandles() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            assertEquals(listOf(8), selectedItems())

            dragHandle("End of range", toItem = 11)
            assertEquals(listOf(8, 9, 10, 11), selectedItems())
            dragHandle("Start of range", toItem = 6)
            assertEquals((6..11).toList(), selectedItems())
            // 縮めるときは、指の下の行より外の行を外す
            dragHandle("End of range", toItem = 8)
            assertEquals(listOf(6, 7, 8), selectedItems())
            dragHandle("Start of range", toItem = 7)
            assertEquals(listOf(7, 8), selectedItems())
        }

    @Test
    fun stopsAtOneLineWhenHandleCrossesOtherEdge() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()

            dragHandle("Start of range", toItem = 10)
            assertEquals(listOf(8), selectedItems())
            dragHandle("End of range", toItem = 6)
            assertEquals(listOf(8), selectedItems())
        }

    @Test
    fun stopsAtGapAndOtherFile() =
        runComposeUiTest {
            showDiff()
            tap(row(1))
            waitForIdle()

            // 差分の先頭の行の上には、省いた行がある。それを越えて、見出しの方へ引く
            val handle = onNodeWithContentDescription("Start of range").fetchSemanticsNode().boundsInRoot.center
            onRoot().performTouchInput {
                down(handle)
                moveTo(Offset(handle.x, HEADER_TOP))
                up()
            }

            waitForIdle()
            assertEquals(listOf(1), selectedItems())
            assertEquals(listOf("gap-0"), moves.map { it.to })

            // 次のファイルの見出しまで引くと、このファイルの最後の行まで広がる
            moves.clear()
            val last = row(16).fetchSemanticsNode().boundsInRoot
            dragHandle("End of range", toY = last.bottom + last.height)
            assertEquals((1..16).toList(), selectedItems())
            assertEquals(
                state.files[0]
                    .content.rows
                    .last()
                    .key,
                moves.last().to,
            )
        }

    @Test
    fun grabsBothHandlesOfOneLine() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            val first = onNodeWithContentDescription("Start of range").fetchSemanticsNode().boundsInRoot
            val last = onNodeWithContentDescription("End of range").fetchSemanticsNode().boundsInRoot

            assertTrue(!first.overlaps(last), "$first と $last が重なっている")
            dragHandle("End of range", toItem = 9)
            assertEquals(listOf(8, 9), selectedItems())
            runOnIdle { perform(NoteAction.ClearSelection) }
            tap(row(8))
            waitForIdle()
            dragHandle("Start of range", toItem = 6)
            assertEquals(listOf(6, 7, 8), selectedItems())
        }

    @Test
    fun movesHandleByAccessibilityAction() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()

            assertTrue(performAction("End of range", "Down one line"))
            assertTrue(performAction("Start of range", "Up one line"))

            waitForIdle()
            assertEquals(listOf(7, 8, 9), selectedItems())
            // 1 行になったあとは、さらに縮められない
            assertTrue(performAction("Start of range", "Down one line"))
            assertTrue(performAction("Start of range", "Down one line"))
            assertTrue(!performAction("Start of range", "Down one line"))
        }

    @Test
    fun scrollsWhileHandleIsHeldAtEdge() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            tap(tallRow(3))
            waitForIdle()
            val list = list().fetchSemanticsNode().boundsInRoot
            val before = scrollOffset()

            mainClock.autoAdvance = false
            val from = onNodeWithContentDescription("End of range").fetchSemanticsNode().boundsInRoot.center
            onRoot().performTouchInput {
                down(from)
                moveTo(from + Offset(0f, SLOP))
                moveTo(Offset(from.x, list.bottom - 10f))
            }
            // 指を動かさずに 1 秒待つ
            mainClock.advanceTimeBy(1000)

            val lastItem = tallItems().last()
            assertTrue(scrollOffset() > before + 300, "一覧が送られていない: $before から ${scrollOffset()}")
            assertTrue(lastItem in 20..149, "範囲が指の下の行まで広がっていない: $lastItem")
            onRoot().performTouchInput { up() }
            mainClock.autoAdvance = true
            waitForIdle()
            // 引き終えた後は、送り続けない
            val stopped = scrollOffset()
            mainClock.advanceTimeBy(500)
            assertEquals(stopped, scrollOffset())
        }

    @Test
    fun keepsListWhileHandleMovesFirstEdge() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            // 範囲の終わりは画面の外にあり、始まりだけが見えている
            runOnIdle {
                val file = state.files.single()
                val rows = file.content.rows.filterIsInstance<DiffRow.Line>()
                perform(NoteAction.SelectLine(file.file.path, rows[59]))
                perform(NoteAction.SelectLine(file.file.path, rows[99]))
            }
            waitForIdle()
            list().performScrollToNode(hasText("val row55 = 55", substring = true))
            waitForIdle()
            val before = scrollOffset()
            val from = onNodeWithContentDescription("Start of range").fetchSemanticsNode().boundsInRoot.center

            mainClock.autoAdvance = false
            onRoot().performTouchInput {
                down(from)
                moveTo(from + Offset(0f, -SLOP))
                moveTo(from + Offset(0f, -2 * SLOP))
            }
            mainClock.advanceTimeBy(300)

            assertTrue(tallItems().first() < 60, "範囲の始まりが動いていない")
            assertEquals(100, tallItems().last())
            onRoot().performTouchInput { up() }
            mainClock.autoAdvance = true
            waitForIdle()
            assertTrue(scrollOffset() in before - 200..before + 200, "一覧が動いた: $before から ${scrollOffset()}")
        }

    @Test
    fun hidesHandleUnderStickyHeader() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            tap(tallRow(3))
            waitForIdle()
            val header = HEADER_TOP + 40f
            val top = tallRow(3).fetchSemanticsNode().boundsInRoot.top
            onNodeWithContentDescription("Start of range").assertExists()

            // 選んだ行の上の端が、ファイルの見出しの下に隠れるまで送る
            scrollBy(top - header + 8f)
            onNodeWithContentDescription("Start of range").assertDoesNotExist()

            scrollBy(-16f)
            onNodeWithContentDescription("Start of range").assertExists()
        }

    @Test
    fun passesTapOnHandleZoneToRow() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            val zone = onNodeWithContentDescription("Start of range").fetchSemanticsNode().boundsInRoot.center

            // 動かさずに離すと、つまみの下の行へのタップになる
            onRoot().performTouchInput { click(zone) }

            waitForIdle()
            assertEquals(listOf(7, 8), selectedItems())
        }

    @Test
    fun ignoresPinchWhileHandleIsDragged() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            val size = state.display.codeSize
            val handle = onNodeWithContentDescription("End of range").fetchSemanticsNode().boundsInRoot.center

            // つまみを引いているときは、2 本目の指を広げても、文字の大きさを変えない
            onRoot().performTouchInput {
                down(0, handle)
                moveTo(0, handle + Offset(0f, SLOP))
                down(1, Offset(300f, 300f))
                moveTo(1, Offset(300f, 500f))
                up(1)
                up(0)
            }
            assertEquals(size, state.display.codeSize)

            // つまみに触れていなければ、2 本指の拡大で文字の大きさが変わる
            onRoot().performTouchInput {
                down(0, Offset(300f, 300f))
                down(1, Offset(400f, 300f))
                moveTo(0, Offset(200f, 300f))
                moveTo(1, Offset(500f, 300f))
                up(1)
                up(0)
            }
            assertTrue(state.display.codeSize > size, "文字の大きさが ${state.display.codeSize}")
        }

    private fun ComposeUiTest.performAction(
        description: String,
        label: String,
    ): Boolean {
        val node = onNodeWithContentDescription(description).fetchSemanticsNode()
        val actions = node.config[SemanticsActions.CustomActions]
        return runOnIdle { actions.first { it.label == label }.action() }
    }

    private fun tallItems(): List<Int> {
        val selection = checkNotNull(state.selection)
        val file = checkNotNull(state.find(selection.path))
        return checkNotNull(file.content.indicesOf(selection)).map {
            (file.content.rows[it] as DiffRow.Line).line.newNumber!!
        }
    }

    private fun ComposeUiTest.scrollOffset() =
        list().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun ComposeUiTest.scrollBy(dy: Float) {
        val action = list().fetchSemanticsNode().config[SemanticsActions.ScrollBy].action
        runOnIdle { action?.invoke(0f, dy) }
        waitForIdle()
    }

    /** つまみ [description] を、[toItem] 番目の項目の行の真ん中まで引く */
    private fun ComposeUiTest.dragHandle(
        description: String,
        toItem: Int,
    ) = dragHandle(
        description,
        row(toItem)
            .fetchSemanticsNode()
            .boundsInRoot.center.y,
    )

    private fun ComposeUiTest.dragHandle(
        description: String,
        toY: Float,
    ) {
        val from = onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.center
        onRoot().performTouchInput {
            down(from)
            // タップではなく引く操作になるように、いったん指の動きが touch slop を超える所まで動かす
            moveTo(from + Offset(0f, if (toY > from.y) SLOP else -SLOP))
            moveTo(Offset(from.x, toY))
            up()
        }
        waitForIdle()
    }

    private companion object {
        /** touch slop より長い距離 */
        const val SLOP = 40f
    }
}
