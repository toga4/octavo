package dev.clomie.octavo.core.pick

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class EditableFactTest {
    private data class Name(
        override val key: String,
    ) : Choice {
        override fun matches(word: String) = word in key
    }

    private var picked by mutableStateOf(listOf("ren"))
    private var choices by mutableStateOf(Choices(listOf("aoi", "hana", "ren").map(::Name), isSearching = false))
    private val searched = mutableListOf<String>()
    private var isSingle = false
    private var fixed: String? = null
    private var canPick = true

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

    /** 右端の印だけでなく、行のどこを押しても一覧を開く */
    @Test
    fun opensFromAnywhereInLine() =
        runComposeUiTest {
            showFacts()

            onNodeWithContentDescription("Choose labels").performTouchInput { click(centerLeft) }

            waitForOne(hasText("aoi"))
        }

    /** まだ値の無い属性は「Add」から選び、選び終えると行になる */
    @Test
    fun addsMissingFact() =
        runComposeUiTest {
            picked = emptyList()
            showFacts()
            onNodeWithContentDescription("Choose labels").assertDoesNotExist()

            onNodeWithText("Add").performClick()
            onNodeWithText("Labels").performClick()
            waitForOne(hasText("aoi"))
            onNodeWithText("aoi").performClick()
            onNodeWithText("hana").performClick()

            assertEquals(listOf("aoi", "hana"), picked)
            onNodeWithContentDescription("Choose labels").assertDoesNotExist()
            // 一覧の外を押して閉じる
            onAllNodes(isRoot()).onFirst().performTouchInput { click(bottomRight) }
            waitForOne(hasContentDescription("Choose labels"))
            // もう足せる属性が無い
            onNodeWithText("Add").assertDoesNotExist()
        }

    /** 1 つだけを選ぶ属性は、選ぶと一覧を閉じる */
    @Test
    fun closesAfterPickingSingle() =
        runComposeUiTest {
            isSingle = true
            open()

            onNodeWithText("hana").performClick()

            waitForIdle()
            onNodeWithText("hana").assertDoesNotExist()
        }

    /** 外せないものは、押しても変わらない */
    @Test
    fun keepsFixedChoice() =
        runComposeUiTest {
            fixed = "ren"
            open()

            onNodeWithText("ren").performClick()

            assertEquals(listOf("ren"), picked)
            onNodeWithContentDescription("Linked by the description").assertExists()
        }

    /** 変えられない属性は、押しても開かない。値が無ければ、足すこともできない */
    @Test
    fun keepsFactThatCannotChange() =
        runComposeUiTest {
            canPick = false
            showFacts()

            onNodeWithContentDescription("Labels").assertHasNoClickAction()
            onNodeWithContentDescription("Choose labels").assertDoesNotExist()
            onNodeWithText("Add").assertDoesNotExist()
        }

    private fun ComposeUiTest.showFacts() =
        setContent {
            OctavoTheme {
                val adding = rememberFactAdding()
                val pick =
                    Pick(
                        picked = picked.map(::Name),
                        choices = choices,
                        onFind = { searched += it },
                        onPick = { picked = if (it.key in picked) picked - it.key else picked + it.key },
                        isSingle = isSingle,
                        stateOf = {
                            when (it.key) {
                                fixed -> PickState.Fixed
                                in picked -> PickState.Picked
                                else -> PickState.None
                            }
                        },
                    )
                val facts =
                    listOf(
                        pickFact(
                            Glyph.Tag,
                            "Labels",
                            hasLine = picked.isNotEmpty(),
                            pick.takeIf { canPick },
                            item = { Text(it.key) },
                        ) {},
                    )
                Column {
                    EditableFactLines(facts, adding)
                    AddFactLine(facts, adding)
                }
            }
        }

    private fun ComposeUiTest.open() {
        showFacts()
        onNodeWithContentDescription("Choose labels").performClick()
        waitForOne(hasText("aoi"))
    }

    private fun ComposeUiTest.assertInOrder(vararg names: String) {
        val tops = names.map { onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertTrue(tops.zipWithNext().all { (upper, lower) -> upper < lower }, "$tops")
    }
}
