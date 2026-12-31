package dev.clomie.octavo.core.design

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlin.test.Test
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class TimeButtonTest {
    @Test
    fun showsExactTime() =
        runComposeUiTest {
            setContent {
                OctavoTheme { TimeButton(Instant.parse("2025-12-01T09:05:00Z"), "on Dec 1, 2025") }
            }

            onNodeWithText("Mon, Dec 1, 2025, 9:05").assertDoesNotExist()
            onNodeWithText("on Dec 1, 2025").performClick()

            onNodeWithText("Mon, Dec 1, 2025, 9:05").assertExists()
        }
}
