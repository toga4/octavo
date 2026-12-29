package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@OptIn(ExperimentalTestApi::class)
class VisibleRowsTest {
    private val list = LazyListState()
    private var shown = emptyList<String>()

    /** 一覧が止まっているときに待つと、行の状態が出るのが、その分だけ遅れる。送っている途中は、通り過ぎる行を読まないように待つ */
    @Test
    fun waitsOnlyWhileScrolling() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            setContent {
                ShownEffect(list) { shown = it }
                LazyColumn(Modifier.size(100.dp), list) {
                    items(count = 20, key = { it }) { Box(Modifier.fillMaxWidth().height(50.dp)) }
                }
            }
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            assertEquals(listOf("0", "1"), shown)

            onRoot().performTouchInput {
                down(center)
                repeat(4) { moveBy(Offset(0f, -100f)) }
            }
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            assertEquals(listOf("0", "1"), shown)

            mainClock.advanceTimeBy(300)
            assertEquals(list.layoutInfo.visibleItemsInfo.map { "${it.key}" }, shown)
            assertNotEquals("0", shown.first())
        }
}
