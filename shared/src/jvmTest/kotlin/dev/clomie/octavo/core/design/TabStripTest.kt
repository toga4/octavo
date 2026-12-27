package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.test.Test

/** 文字を大きくした端末のように、タブが幅に収まらないときの動き */
@OptIn(ExperimentalTestApi::class)
class TabStripTest {
    private val names = listOf("Overview", "Code", "Issue", "PR", "Actions", "Releases")

    /** 初めに見せるタブと、本文を払って移ったタブを、隠したままにしない */
    @Test
    fun showsSelectedTab() =
        runComposeUiTest {
            show(width = 200.dp, initial = "Releases")
            onNodeWithText("Releases").assertIsDisplayed()
            onNodeWithText("Overview").assertIsNotDisplayed()

            runOnIdle { state.select("Code") }

            waitForIdle()
            onNodeWithText("Code").assertIsSelected().assertIsDisplayed()
            onNodeWithText("Releases").assertIsNotDisplayed()
        }

    @Test
    fun keepsPlaceWhenTabsFit() =
        runComposeUiTest {
            show(width = 412.dp, initial = "Releases")
            names.forEach { onNodeWithText(it).assertIsDisplayed() }

            onNodeWithText("Overview").performClick()

            waitForIdle()
            names.forEach { onNodeWithText(it).assertIsDisplayed() }
        }

    private lateinit var state: TabPagerState<String>

    private fun ComposeUiTest.show(
        width: Dp,
        initial: String,
    ) = setContent {
        state = rememberTabPagerState(names, initial)
        OctavoTheme(darkTheme = true) {
            Column(Modifier.size(width, 300.dp)) {
                TabStrip(names.map { TabItem(it, it, null) }, state)
                TabPager(state) { Text("本文 $it") }
            }
        }
    }
}
