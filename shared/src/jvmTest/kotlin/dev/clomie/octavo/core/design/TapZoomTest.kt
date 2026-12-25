package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TapZoomTest {
    private val spot = Offset(60f, 80f)

    /** 押した所を中心に、下で拡大し、続けて上で縮小する */
    @Test
    fun zoomsByDraggingAfterTap() =
        runComposeUiTest {
            show()

            touch { dragAfterTap(100f) }
            val larger = content()
            assertTrue(larger.width > 1.5f * SIZE, "$larger")
            // 押した点は、枠の中の同じ割合の所にあり続ける
            assertEquals(spot.x, larger.left + larger.width * spot.x / SIZE, 1f)
            assertEquals(spot.y, larger.top + larger.height * spot.y / SIZE, 1f)

            touch { dragAfterTap(-30f) }
            assertTrue(content().width < larger.width)
            touch { dragAfterTap(-300f) }
            assertEquals(SIZE, content().width, 0.5f)
        }

    @Test
    fun togglesByDoubleTap() =
        runComposeUiTest {
            show()

            touch { doubleClick(spot) }
            assertEquals(2.5f * SIZE, content().width, 1f)
            touch { doubleClick(spot) }

            assertEquals(SIZE, content().width, 0.5f)
        }

    /** 1 本の指の移動と、間を空けた 2 回のタップでは、倍率を変えない */
    @Test
    fun keepsScaleWithoutQuickSecondTap() =
        runComposeUiTest {
            show()

            touch { swipeDown() }
            assertEquals(SIZE, content().width, 0.5f)
            touch {
                click(spot)
                advanceEventTime(1_000)
                swipeDown()
            }

            assertEquals(SIZE, content().width, 0.5f)
        }

    private fun ComposeUiTest.show() =
        setContent { ZoomBox(Modifier.size(SIZE.dp).testTag("枠")) { Box(Modifier.size(SIZE.dp).testTag("中身")) } }

    private fun ComposeUiTest.touch(block: TouchInjectionScope.() -> Unit) {
        val _ = onNodeWithTag("枠").performTouchInput(block)
        waitForIdle()
    }

    /** 枠の左上から見た、拡大した中身の範囲。枠からはみ出す部分も含む */
    private fun ComposeUiTest.content(): Rect {
        val coordinates = onNodeWithTag("中身").fetchSemanticsNode().layoutInfo.coordinates
        val start = coordinates.localToRoot(Offset.Zero)
        val end = coordinates.localToRoot(Offset(SIZE, SIZE))
        return Rect(start, end)
    }

    private fun TouchInjectionScope.dragAfterTap(distance: Float) {
        click(spot)
        advanceEventTime(80)
        down(spot)
        repeat(10) { moveBy(Offset(0f, distance / 10)) }
        up()
    }

    private companion object {
        const val SIZE = 200f
    }
}
