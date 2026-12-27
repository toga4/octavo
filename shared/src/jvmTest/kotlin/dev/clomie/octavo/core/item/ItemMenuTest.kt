package dev.clomie.octavo.core.item

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.MoreMenu
import dev.clomie.octavo.core.design.OctavoTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ItemMenuTest {
    private val performed = mutableListOf<ItemControlAction>()

    @Test
    fun switchesByCurrentState() =
        runComposeUiTest {
            show(ItemControls(isSubscribed = true, canSubscribe = true, isLocked = true, canLock = true))

            choose("Unsubscribe")
            choose("Unlock conversation")

            assertEquals(listOf(ItemControlAction.SetSubscribed(false), ItemControlAction.Unlock), performed)
        }

    /** ロックは、理由を選ぶまで送らない */
    @Test
    fun asksReasonToLock() =
        runComposeUiTest {
            show(ItemControls(canLock = true))

            choose("Lock conversation")
            assertEquals(emptyList(), performed)
            onNodeWithText("Lock as spam").performClick()

            assertEquals(listOf<ItemControlAction>(ItemControlAction.Lock(LockReason.Spam)), performed)
        }

    /** できない操作は並べない。1 つも無ければ、ボタンも見せない */
    @Test
    fun hidesUnavailable() =
        runComposeUiTest {
            show(ItemControls(canSubscribe = true))
            onNodeWithContentDescription("More").performClick()

            onNodeWithText("Subscribe").assertExists()
            onNodeWithText("Pin issue").assertDoesNotExist()
            onNodeWithText("Lock conversation").assertDoesNotExist()
        }

    @Test
    fun hidesButtonWithoutActions() =
        runComposeUiTest {
            show(ItemControls())

            onNodeWithContentDescription("More").assertDoesNotExist()
        }

    private fun ComposeUiTest.show(controls: ItemControls) =
        setContent { OctavoTheme { MoreMenu(controls.moreItems { performed += it }) } }

    private fun ComposeUiTest.choose(label: String) {
        onNodeWithContentDescription("More").performClick()
        onNodeWithText(label).performClick()
    }
}
