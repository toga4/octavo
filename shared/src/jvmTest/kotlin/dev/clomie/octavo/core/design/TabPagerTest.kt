package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TabPagerTest {
    private lateinit var state: TabPagerState<String>

    @Composable
    private fun Tabs() {
        state = rememberTabPagerState(listOf("a", "b", "c"), initial = "a")
        OctavoTheme(darkTheme = true) {
            Column(Modifier.size(412.dp, 300.dp)) {
                TabStrip(tabs = listOf("a", "b", "c").map { TabItem(it, "タブ $it", null) }, state = state)
                TabPager(state, Modifier.testTag("pager").fillMaxSize()) { Text("本文 $it") }
            }
        }
    }

    @Test
    fun switchesTabBySwipe() =
        runComposeUiTest {
            setContent { Tabs() }

            onNodeWithTag("pager").performTouchInput { swipeLeft() }

            waitForIdle()
            onNodeWithText("タブ b").assertIsSelected()
            onNodeWithText("本文 b").assertExists()
            onNodeWithText("本文 a").assertDoesNotExist()
            onNodeWithTag("pager").performTouchInput { swipeRight() }
            waitForIdle()
            onNodeWithText("タブ a").assertIsSelected()
        }

    @Test
    fun switchesTabByClickWithSameMotion() =
        runComposeUiTest {
            setContent { Tabs() }

            onNodeWithText("タブ c").performClick()

            waitForIdle()
            onNodeWithText("タブ c").assertIsSelected()
            onNodeWithText("タブ a").assertIsNotSelected()
            onNodeWithText("本文 c").assertExists()
            assertEquals(2, state.pager.currentPage)
        }

    /** 通り過ぎるだけのタブを組み立てると、その中身の読み込みが始まる */
    @Test
    fun skipsTabsOnTheWay() =
        runComposeUiTest {
            val composed = mutableSetOf<String>()
            setContent {
                state = rememberTabPagerState(listOf("a", "b", "c"), initial = "a")
                OctavoTheme {
                    TabPager(state, Modifier.testTag("pager").size(412.dp, 300.dp)) {
                        SideEffect { composed += it }
                        Text("本文 $it")
                    }
                }
            }

            runOnIdle { state.select("c") }
            waitForIdle()
            assertEquals(setOf("a", "c"), composed)

            // 移った後は、間のタブも、これまでどおりに見られる
            onNodeWithTag("pager").performTouchInput { swipeRight() }
            waitForIdle()
            onNodeWithText("本文 b").assertExists()

            // 移っている途中で、通り過ぎるはずだったタブを選び直しても見られる
            runOnIdle { state.select("a") }
            waitForIdle()
            mainClock.autoAdvance = false
            runOnIdle { state.select("c") }
            mainClock.advanceTimeBy(100)
            runOnIdle { state.select("b") }
            mainClock.autoAdvance = true
            waitForIdle()
            assertEquals("b", state.settled)
            onNodeWithText("本文 b").assertExists()
        }

    /** 画面を作り直すときと同じく、保存した値を渡して、組み立て直す */
    @Test
    fun restoresSelectedTab() =
        runComposeUiTest {
            var registry by mutableStateOf(SaveableStateRegistry(restoredValues = null, canBeSaved = { true }))
            var isShown by mutableStateOf(true)
            setContent {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { if (isShown) Tabs() }
            }
            onNodeWithText("タブ b").performClick()
            waitForIdle()

            runOnIdle {
                registry = SaveableStateRegistry(registry.performSave(), canBeSaved = { true })
                isShown = false
            }
            runOnIdle { isShown = true }

            onNodeWithText("タブ b").assertIsSelected()
            onNodeWithText("本文 b").assertExists()
        }

    /** 本文を隠している間に選んだタブは、次に見せたときに出る */
    @Test
    fun selectsWhileHidden() =
        runComposeUiTest {
            var isShown by mutableStateOf(true)
            setContent {
                state = rememberTabPagerState(listOf("a", "b", "c"), initial = "a")
                OctavoTheme { if (isShown) TabPager(state, Modifier.size(412.dp, 300.dp)) { Text("本文 $it") } }
            }
            waitForIdle()
            isShown = false
            waitForIdle()

            runOnIdle { state.select("c") }
            waitForIdle()
            assertEquals("c", state.selected)

            isShown = true
            waitForIdle()
            onNodeWithText("本文 c").assertExists()
            onNodeWithText("本文 a").assertDoesNotExist()
        }

    @Test
    fun movesUnderlineWithPage() =
        runComposeUiTest {
            setContent { Tabs() }
            val first = onNodeWithText("タブ a").fetchSemanticsNode().boundsInRoot
            val second = onNodeWithText("タブ b").fetchSemanticsNode().boundsInRoot

            // 最初のタブと次のタブの、ちょうど中間までスライドした状態
            runOnIdle { runBlocking { state.pager.scrollToPage(0, 0.5f) } }
            waitForIdle()

            val underline = underline()
            assertEquals((first.left + second.left) / 2, underline.first.toFloat(), absoluteTolerance = 2f)
            assertEquals(
                (first.width + second.width) / 2,
                (underline.last - underline.first + 1).toFloat(),
                absoluteTolerance = 2f,
            )
        }

    /** 見出しの下端にある、下線の範囲 (ピクセル) */
    private fun ComposeUiTest.underline(): IntRange {
        val bitmap = onRoot().captureToImage().asSkiaBitmap()
        val y = with(density) { TAB_HEIGHT.roundToPx() } - 1
        val line = (0 until bitmap.width).filter { bitmap.getColor(it, y) == DarkOctavoColors.text.toArgb() }
        assertTrue(line.isNotEmpty(), "下線が描かれていない")
        return line.first()..line.last()
    }

    private companion object {
        val TAB_HEIGHT = 42.dp
    }
}
