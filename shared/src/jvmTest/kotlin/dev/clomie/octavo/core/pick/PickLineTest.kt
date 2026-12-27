package dev.clomie.octavo.core.pick

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PickLineTest {
    private data class Name(
        override val key: String,
    ) : Choice {
        override fun matches(word: String) = word in key
    }

    private var picked by mutableStateOf(listOf("ren"))
    private var choices by mutableStateOf(Choices(listOf("aoi", "hana", "ren").map(::Name), isSearching = false))
    private val searched = mutableListOf<String>()

    /** 続けて選べるように、開いたままにし、選んでも並びを変えない */
    @Test
    fun picksInPlace() =
        runComposeUiTest {
            open()
            assertInOrder("ren", "aoi", "hana")

            onNodeWithText("hana").performClick()
            onNodeWithText("ren").performClick()

            assertEquals(listOf("hana"), picked)
            assertInOrder("ren", "aoi", "hana")
        }

    @Test
    fun filtersWhileSearching() =
        runComposeUiTest {
            open()

            onNodeWithContentDescription("Find by name").performTextInput("n")
            choices = choices.copy(isSearching = true)
            waitForIdle()

            assertEquals(listOf("", "n"), searched)
            assertInOrder("ren", "hana")
            onNodeWithText("aoi").assertDoesNotExist()
        }

    /** 探している間は、候補が無いとは言わない */
    @Test
    fun tellsWhenNothingIsFound() =
        runComposeUiTest {
            open()

            onNodeWithContentDescription("Find by name").performTextInput("xyz")
            choices = choices.copy(isSearching = true)
            waitForOne(hasContentDescription("Loading"))
            onNodeWithText("No matches").assertDoesNotExist()

            choices = Choices(emptyList(), isSearching = false)
            waitForOne(hasText("No matches"))
        }

    /** 別の言葉で探して選んだものは、検索欄を空にしても残す */
    @Test
    fun keepsPickedOutsideOfChoices() =
        runComposeUiTest {
            open()

            picked = listOf("ren", "sora")
            waitForOne(hasText("sora"))
            assertInOrder("ren", "aoi", "hana", "sora")
        }

    private fun ComposeUiTest.open() {
        setContent {
            OctavoTheme {
                PickLine(
                    Glyph.Tag,
                    "Labels",
                    isEmpty = false,
                    Pick(
                        picked = picked.map(::Name),
                        choices = choices,
                        onFind = { searched += it },
                        onPick = { picked = if (it.key in picked) picked - it.key else picked + it.key },
                    ),
                    item = { Text(it.key) },
                ) {}
            }
        }
        onNodeWithContentDescription("Choose labels").performClick()
        waitForOne(hasText("aoi"))
    }

    private fun ComposeUiTest.assertInOrder(vararg names: String) {
        val tops = names.map { onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertTrue(tops.zipWithNext().all { (upper, lower) -> upper < lower }, "$tops")
    }
}
