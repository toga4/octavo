package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

/** 指の動きと、見出しの位置。画素の密度は 1 で、dp と px が同じになる */
@OptIn(ExperimentalTestApi::class)
class CollapsingHeaderTest {
    private lateinit var header: CollapsingHeaderState
    private var shape by mutableStateOf(HeaderShape.Whole)
    private var headingHeight by mutableStateOf(HEADING.dp)
    private var rowCount = 50

    /** 下へ送るとタブだけを残し、少し戻すと戻るボタンの行を、いちばん上まで戻すと題名も出す */
    @Test
    fun foldsAndUnfolds() =
        runComposeUiTest {
            show()
            assertEquals(BAR + HEADING, tabsTop())

            drag(-60)
            assertEquals(BAR + HEADING - 60, tabsTop())
            assertEquals(false, header.isHeadingHidden)

            drag(-200)
            assertEquals(0, tabsTop())
            assertEquals(true, header.isHeadingHidden)

            drag(BAR)
            assertEquals(BAR, tabsTop())
            assertEquals(true, header.isHeadingHidden)

            drag(400)
            assertEquals(BAR + HEADING, tabsTop())
            assertEquals(false, header.isHeadingHidden)
        }

    /** 中身が 1 画面に収まっていても、見出しの上から指を動かしても、畳める */
    @Test
    fun foldsWithoutScrolling() =
        runComposeUiTest {
            rowCount = 1
            show()

            drag(-200)
            assertEquals(0, tabsTop())
            drag(200)
            assertEquals(BAR + HEADING, tabsTop())
            drag(-HEADING, from = "heading")
            assertEquals(BAR, tabsTop())
        }

    /** 書いている間はタブだけを残し、書き終えたら元の形に戻す */
    @Test
    fun restoresAfterWriting() =
        runComposeUiTest {
            show()
            shape = HeaderShape.Tabs
            waitForIdle()
            assertEquals(0, tabsTop())

            shape = HeaderShape.Whole
            waitForIdle()
            assertEquals(BAR + HEADING, tabsTop())
        }

    /** 探している間は、下へ送っていても、上のバーとタブを残す */
    @Test
    fun keepsBarWhileFinding() =
        runComposeUiTest {
            show()
            drag(-300)
            shape = HeaderShape.Bar
            waitForIdle()
            onNodeWithTag("heading").assertIsNotDisplayed()
            assertEquals(BAR, tabsTop())
            drag(-100)
            assertEquals(BAR, tabsTop())

            shape = HeaderShape.Whole
            waitForIdle()
            assertEquals(0, tabsTop())
        }

    /** 入力欄を広げている間は、中身だけを見せる */
    @Test
    fun hidesWhileExpanded() =
        runComposeUiTest {
            show()
            shape = HeaderShape.Hidden
            waitForIdle()
            onNodeWithTag("tabs").assertIsNotDisplayed()
            assertEquals(0, rowTop())

            shape = HeaderShape.Whole
            waitForIdle()
            assertEquals(BAR + HEADING, tabsTop())
        }

    /** 書いている間は、隠れている見出しの分も含めて、指の動きをすべて中身に渡す */
    @Test
    fun scrollsContentWhileWriting() =
        runComposeUiTest {
            show()
            shape = HeaderShape.Tabs
            waitForIdle()

            drag(-100)
            assertEquals(TABS - 100, rowTop())

            shape = HeaderShape.Whole
            waitForIdle()
            assertEquals(BAR + HEADING, tabsTop())
        }

    /** 中身の途中へ移ったときは、下へ送っていても、戻るボタンの行を出す */
    @Test
    fun showsBarWhenJumping() =
        runComposeUiTest {
            show()
            drag(-300)
            assertEquals(0, tabsTop())

            runOnIdle { header.foldHeading() }
            waitForIdle()

            assertEquals(BAR, tabsTop())
            assertEquals(true, header.isHeadingHidden)
        }

    /** 題名を読む前に隠しても、読んだ後に題名を出さない */
    @Test
    fun staysFoldedWhenHeadingArrives() =
        runComposeUiTest {
            headingHeight = 0.dp
            show()
            runOnIdle { header.foldHeading() }

            headingHeight = HEADING.dp
            waitForIdle()

            assertEquals(BAR, tabsTop())
            drag(HEADING)
            assertEquals(BAR + HEADING, tabsTop())
        }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                header = rememberCollapsingHeaderState()
                CollapsingHeader(
                    header,
                    bar = { Box(Modifier.fillMaxWidth().height(BAR.dp)) },
                    heading = { Box(Modifier.fillMaxWidth().height(headingHeight).testTag("heading")) },
                    tabs = { Box(Modifier.fillMaxWidth().height(TABS.dp).testTag("tabs")) },
                    Modifier.size(300.dp, 600.dp),
                    { shape },
                ) {
                    LazyColumn(Modifier.testTag("content")) {
                        items(List(rowCount) { it }) { Box(Modifier.fillMaxWidth().height(200.dp).testTag("row-$it")) }
                    }
                }
            }
        }

    /** 指を [distance] だけ下へ動かし、止めてから離す。負の値は、上へ動かす */
    private fun ComposeUiTest.drag(
        distance: Int,
        from: String = "content",
    ) {
        val _ = onNodeWithTag(from).performTouchInput { dragBy(distance.toFloat()) }
        waitForIdle()
    }

    private fun TouchInjectionScope.dragBy(distance: Float) {
        down(center)
        // 指を動かし始めたとみなすまでの距離は、送る量に入らない
        moveBy(center.copy(x = 0f, y = if (distance < 0) -viewConfiguration.touchSlop else viewConfiguration.touchSlop))
        repeat(STEPS) { moveBy(center.copy(x = 0f, y = distance / STEPS)) }
        advanceEventTime(REST_MILLIS)
        moveBy(center.copy(x = 0f, y = 0f))
        up()
    }

    private fun ComposeUiTest.tabsTop() =
        onNodeWithTag("tabs")
            .fetchSemanticsNode()
            .positionInRoot.y
            .roundToInt()

    private fun ComposeUiTest.rowTop() =
        onNodeWithTag("row-0")
            .fetchSemanticsNode()
            .positionOnScreen.y
            .roundToInt()

    private companion object {
        const val BAR = 40
        const val HEADING = 100
        const val TABS = 30
        const val STEPS = 10

        /** 離したときに、勢いで送り続けない長さ */
        const val REST_MILLIS = 500L
    }
}
