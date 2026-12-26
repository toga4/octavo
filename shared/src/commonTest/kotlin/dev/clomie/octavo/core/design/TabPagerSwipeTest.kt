package dev.clomie.octavo.core.design

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 左右のスライドと、中身の横スクロールの見分け方。画素の密度は 1 で、dp と px が同じになる。
 *
 * 払った後に送り続ける量は JVM と Android で違うため、AppTest と同じく両方で動かす。
 */
@OptIn(ExperimentalTestApi::class)
abstract class TabPagerSwipeTest {
    private lateinit var state: TabPagerState<String>

    /** 画面より長いコードと、画面に収まるコードの、横に送った量 */
    private val long = HorizontalOffset()
    private val short = HorizontalOffset()

    /** 組み立てているタブ */
    private val alive = mutableSetOf<String>()

    /** 端にあるコードの上でも、素早く払えば、短い距離で切り替わる */
    @Test
    fun switchesByFlickOnCodeAtEdge() =
        runComposeUiTest {
            show()
            for (tag in listOf("plain", "long", "short")) {
                flick(tag, FLICK)
                assertPage("a", "$tag の上で右へ払う")
                flick("other", -FLICK)
                assertPage("b", "戻す")
            }
            flick("short", -FLICK)
            assertPage("c", "収まるコードの上で左へ払う")
        }

    /** ゆっくり動かしたときは、半分より先へ動かせば切り替わり、手前で離せば戻る */
    @Test
    fun followsFingerOnCodeAtEdge() =
        runComposeUiTest {
            show()
            drag("long", 100f)
            assertPage("b", "手前で離す")
            drag("long", 300f)
            assertPage("a", "半分より先で離す")
            assertEquals(0f, long.value)
        }

    /** コードを端まで送った後も指を動かし続けたとき、タブは切り替えない。もう一度動かせば切り替わる */
    @Test
    fun keepsPageWhileScrollingCode() =
        runComposeUiTest {
            show()
            drag("long", -100f)
            assertEquals(100f, long.value)

            drag("long", 350f) { assertEquals(0f, abs(state.pager.currentPageOffsetFraction)) }
            assertPage("b", "端まで送って、さらに動かす")
            assertEquals(0f, long.value)

            flick("long", FLICK)
            assertPage("a", "端から払う")
        }

    /** 勢いで端まで送ったときも、タブは切り替えない */
    @Test
    fun keepsPageWhileFlingingCode() =
        runComposeUiTest {
            show()
            drag("long", -200f)

            flick("long", 150f)
            assertPage("b", "勢いで端まで送る")
            assertEquals(0f, long.value)
        }

    /** 右の端でも同じ */
    @Test
    fun keepsPageAtEndOfCode() =
        runComposeUiTest {
            show()
            while (long.value < LONG - WIDTH) {
                flick("long", -300f)
                assertPage("b", "右の端まで送る")
            }

            flick("long", -FLICK)
            assertPage("c", "右の端から払う")
        }

    /** ページを動かした後に指を戻して払うと、払った向きのページに止まる。コードは動かさない */
    @Test
    fun settlesAfterTurningBack() =
        runComposeUiTest {
            show()
            turnBack()
            assertPage("b", "戻しながら離す")
            assertEquals(0f, long.value)
        }

    /** 実機の細かい画素でも、切り替えた後のページの位置に端数を残さない。残ると、次にコードを払った勢いを、ページをそろえる動きが奪う */
    @Test
    fun flingsCodeAfterSwitching() =
        runComposeUiTest {
            show(Density(2.625f))
            repeat(3) {
                flick("long", FLICK * 2.625f)
                assertPage("a", "端から払う")
                flick("other", -FLICK * 2.625f)
                assertPage("b", "戻す")
            }
            turnBack()
            assertPage("b", "戻しながら離す")

            flick("long", -200f)
            assertPage("b", "コードを払う")
            assertTrue(long.value > 220f, "払った勢いで送り続けない (${long.value})")
        }

    /** 標準の横スクロール (本文のコードと表) でも同じ */
    @Test
    fun keepsPageWhileScrollingTable() =
        runComposeUiTest {
            show()
            drag("table", -100f)
            assertPage("b", "表を送る")
            drag("table", 350f)
            assertPage("b", "表を端まで戻して、さらに動かす")
            flick("table", FLICK)
            assertPage("a", "端から払う")
        }

    @Test
    fun keepsPageWhileScrollingVertically() =
        runComposeUiTest {
            show()
            onNodeWithTag("long").performTouchInput {
                down(center)
                repeat(STEPS) { moveBy(Offset(12f, -40f)) }
                up()
            }
            waitForIdle()
            assertPage("b", "斜めに、縦へ送る")
        }

    /** 見えていないタブは組み立てない。読み込みや「戻る」の受け取りが、見る前に始まるのを防ぐ */
    @Test
    fun composesOnlyVisiblePages() =
        runComposeUiTest {
            show()
            assertEquals(setOf("b"), alive)
            flick("plain", FLICK)
            assertEquals(setOf("a"), alive)
            flick("other", -FLICK)
            assertEquals(setOf("b"), alive)
            flick("plain", -FLICK)
            assertEquals(setOf("c"), alive)
        }

    private fun ComposeUiTest.show(density: Density = Density(1f)) =
        setContent {
            state = rememberTabPagerState(listOf("a", "b", "c"), initial = "b")
            CompositionLocalProvider(LocalDensity provides density) {
                OctavoTheme {
                    TabPager(state, Modifier.size(WIDTH.dp, 600.dp)) { tab ->
                        DisposableEffect(Unit) {
                            alive += tab
                            onDispose { alive -= tab }
                        }
                        if (tab == "b") Rows() else Box(Modifier.fillMaxSize().testTag("other"))
                    }
                }
            }
        }

    /** 右へ動かしてページをずらした後に、少し戻しながら離す */
    private fun ComposeUiTest.turnBack() {
        onNodeWithTag("long").performTouchInput {
            down(Offset(50f, centerY))
            repeat(STEPS) { moveBy(Offset(20f, 0f)) }
            repeat(3) { moveBy(Offset(-15f, 0f)) }
            up()
        }
        waitForIdle()
    }

    @Composable
    private fun Rows() =
        LazyColumn(Modifier.fillMaxSize()) {
            item { Box(Modifier.fillMaxWidth().height(100.dp).testTag("plain")) }
            item { Code("long", long, LONG) }
            item { Code("short", short, 200f) }
            item {
                Column(Modifier.testTag("table").fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Box(Modifier.size(LONG.dp, 100.dp))
                }
            }
            item { Box(Modifier.width(1.dp).height(2000.dp)) }
        }

    @Composable
    private fun Code(
        tag: String,
        offset: HorizontalOffset,
        width: Float,
    ) {
        val contentWidth = with(LocalDensity.current) { width.dp.toPx() }
        SidewaysBox(offset, Modifier.testTag(tag).fillMaxWidth(), contentWidth) { Box(Modifier.size(width.dp, 100.dp)) }
    }

    private fun assertPage(
        tab: String,
        message: String,
    ) {
        assertEquals(tab, state.selected, message)
        assertEquals(0f, state.pager.currentPageOffsetFraction, message)
    }

    /** 指を [distance] だけ素早く払う */
    private fun ComposeUiTest.flick(
        tag: String,
        distance: Float,
    ) {
        onNodeWithTag(tag).performTouchInput { slide(distance) }
        waitForIdle()
    }

    /** 指を [distance] だけ動かし、止めてから離す。離す前に [check] を呼ぶ */
    private fun ComposeUiTest.drag(
        tag: String,
        distance: Float,
        check: () -> Unit = {},
    ) {
        onNodeWithTag(tag).performTouchInput { slide(distance, isHeld = true) }
        waitForIdle()
        check()
        onNodeWithTag(tag).performTouchInput {
            advanceEventTime(REST_MILLIS)
            moveBy(Offset.Zero)
            up()
        }
        waitForIdle()
    }

    private fun TouchInjectionScope.slide(
        distance: Float,
        isHeld: Boolean = false,
    ) {
        down(Offset(if (distance < 0) right - EDGE else left + EDGE, centerY))
        // 指を動かし始めたとみなすまでの距離は、送る量に入らない
        moveBy(Offset(if (distance < 0) -viewConfiguration.touchSlop else viewConfiguration.touchSlop, 0f))
        repeat(STEPS) { moveBy(Offset(distance / STEPS, 0f)) }
        if (!isHeld) up()
    }

    private companion object {
        const val WIDTH = 412f
        const val LONG = 1000f
        const val FLICK = 80f
        const val EDGE = 10f
        const val STEPS = 5

        /** 離したときに、勢いで送り続けない長さ */
        const val REST_MILLIS = 500L
    }
}
