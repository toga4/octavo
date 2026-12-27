package dev.clomie.octavo.core.design

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReorderColumnTest {
    private var items by mutableStateOf(listOf("a", "b", "c", "d"))
    private val moves = mutableListOf<Pair<String, Int>>()
    private val opened = mutableListOf<String>()

    /** 長押ししてから引くと、離した所に入る */
    @Test
    fun movesAfterLongPress() =
        runComposeUiTest {
            show()

            drag("a", rows = 2f)
            assertEquals(listOf("a" to 2), moves)
            assertEquals(listOf("b", "c", "a", "d"), shownOrder())

            drag("d", rows = -1f)
            assertEquals("d" to 2, moves.last())
            assertEquals(listOf("b", "c", "d", "a"), shownOrder())
            assertEquals(emptyList(), opened)
        }

    /** 一覧の外まで引いても、端に入る。元の位置で離したら、動かさない */
    @Test
    fun staysInsideList() =
        runComposeUiTest {
            show()

            drag("b", rows = -5f)
            drag("c", rows = 0.3f)

            assertEquals(listOf("b" to 0), moves)
        }

    /** 初めに描いた後で行が減っても、今ある行の終わりまでに収まる */
    @Test
    fun staysInsideShortenedList() =
        runComposeUiTest {
            show()
            touch("a")
            items = listOf("a", "b")
            waitForIdle()

            drag("a", rows = 5f)

            assertEquals(listOf("a" to 1), moves)
        }

    /** 初めに描いた後で足した行より、下へも動かせる */
    @Test
    fun reachesAddedRow() =
        runComposeUiTest {
            show()
            touch("a")
            items = items + "e"
            waitForIdle()

            drag("a", rows = 5f)

            assertEquals(listOf("a" to 4), moves)
        }

    /** 長押ししなければ、行を開く操作と、画面を送る操作のままである */
    @Test
    fun opensWhenTapped() =
        runComposeUiTest {
            show()

            onNodeWithText("b").performClick()

            assertEquals(listOf("b"), opened)
            assertEquals(emptyList(), moves)
        }

    @Test
    fun cannotMoveWithoutPermission() =
        runComposeUiTest {
            show(canMove = false)

            drag("a", rows = 2f)

            assertEquals(emptyList(), moves)
        }

    /** 引けない利用者は、読み上げのメニューから動かす */
    @Test
    fun movesByAccessibilityAction() =
        runComposeUiTest {
            show()

            val actions = actionsOf("a")
            assertEquals(listOf("Move down"), actions.map { it.label })
            runOnIdle { actions.single().action() }

            assertEquals(listOf("a" to 1), moves)
            assertEquals(listOf("Move up", "Move down"), actionsOf("a").map { it.label })
        }

    private fun ComposeUiTest.actionsOf(item: String) =
        // 読み上げは、押せる行で止まる。その行に操作が付いていなければ、メニューに出ない
        onNode(hasText(item) and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]

    private fun ComposeUiTest.show(canMove: Boolean = true) =
        setContent {
            OctavoTheme {
                ReorderColumn(
                    items,
                    keyOf = { it },
                    canMove,
                    onMove = { item, to ->
                        moves += item to to
                        items = items.move(item, to)
                    },
                ) { item, moves ->
                    Box(moves.fillMaxWidth().height(40.dp).clickable { opened += item }) { Text(item) }
                }
            }
        }

    /** 引く操作は、行に初めて触れたときの値で始まる。一覧が変わる前に触れておき、古い値を使っていないことを確かめる */
    private fun ComposeUiTest.touch(item: String) {
        onNodeWithText(item).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.drag(
        item: String,
        rows: Float,
    ) {
        onNodeWithText(item).performTouchInput { longPressAndDrag(rows * 40.dp.toPx()) }
        waitForIdle()
    }

    private fun TouchInjectionScope.longPressAndDrag(distance: Float) {
        down(center)
        advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
        // 1 度に動かすと、引き始めの遊びに含まれる
        repeat(STEPS) { moveBy(Offset(0f, distance / STEPS)) }
        up()
    }

    private fun ComposeUiTest.shownOrder(): List<String> =
        items.sortedBy { onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }

    private companion object {
        const val STEPS = 10
    }
}
