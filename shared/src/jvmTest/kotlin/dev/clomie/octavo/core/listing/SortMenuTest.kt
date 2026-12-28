package dev.clomie.octavo.core.listing

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.OctavoTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SortMenuTest {
    private var order by mutableStateOf(Order(ItemOrder.Updated))

    /** 基準と向きは、片方を変えても、もう片方を変えない */
    @Test
    fun choosesBasisAndDirectionSeparately() =
        runComposeUiTest {
            show()

            choose("Oldest")
            assertEquals(Order(ItemOrder.Updated, Direction.Ascending), order)
            choose("Created")
            assertEquals(Order(ItemOrder.Created, Direction.Ascending), order)
            choose("Newest")
            assertEquals(Order(ItemOrder.Created), order)
        }

    /** 数を比べるときの向きを「古い」とは呼ばない。印は、今の基準と今の向きの両方に付ける */
    @Test
    fun namesDirectionAfterBasis() =
        runComposeUiTest {
            order = Order(ItemOrder.Comments)
            show()

            onNodeWithContentDescription("Sort").performClick()

            onNodeWithText("Most").assertIsDisplayed()
            onNodeWithText("Fewest").assertIsDisplayed()
            onNodeWithText("Newest").assertDoesNotExist()
            onAllNodesWithContentDescription("Selected").assertCountEquals(2)
        }

    private fun ComposeUiTest.choose(name: String) {
        onNodeWithContentDescription("Sort").performClick()
        onNodeWithText(name).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                ListBar { SortMenu(order, ItemOrder.entries, onChange = { order = it }) }
            }
        }
}
