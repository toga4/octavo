package dev.clomie.octavo.core.pick

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class ConfirmedPickMenuTest {
    private var isOpen by mutableStateOf(true)
    private var enabled = true
    private val confirmed = mutableListOf<String>()

    /** 選んだだけでは変えず、もう一度押すと変える */
    @Test
    fun changesAfterConfirming() =
        runComposeUiTest {
            show()

            onNodeWithText("release").performClick()
            onNodeWithText("Everything moves to release.").assertExists()
            assertEquals(emptyList(), confirmed)
            onNodeWithText("Move to release").performClick()

            assertEquals(listOf("release"), confirmed)
            assertFalse(isOpen)
        }

    /** 今の値を選ぶと、確かめずに閉じる */
    @Test
    fun closesWhenCurrentIsPicked() =
        runComposeUiTest {
            show()

            onNodeWithText("main").performClick()

            assertFalse(isOpen)
            onNodeWithText("Move to main").assertDoesNotExist()
        }

    @Test
    fun waitsForOtherChange() =
        runComposeUiTest {
            enabled = false
            show()

            onNodeWithText("release").performClick()

            onNodeWithText("Move to release").assertIsNotEnabled()
        }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                ConfirmedPickMenu(
                    isOpen,
                    current = Name("main"),
                    choices = Choices(listOf(Name("main"), Name("release")), isSearching = false),
                    onFind = {},
                    hint = "Find",
                    PickConfirmation(
                        Glyph.Into,
                        message = { "Everything moves to ${it.key}." },
                        label = { "Move to ${it.key}" },
                        enabled,
                    ),
                    onClose = { isOpen = false },
                    onConfirm = { confirmed += it.key },
                ) { Text(it.key) }
            }
        }

    private class Name(
        override val key: String,
    ) : Choice {
        override fun matches(word: String): Boolean = word in key
    }
}
