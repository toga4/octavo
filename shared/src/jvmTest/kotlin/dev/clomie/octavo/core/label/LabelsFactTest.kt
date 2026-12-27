package dev.clomie.octavo.core.label

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.EditableFactLines
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.rememberFactEditing
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class LabelsFactTest {
    private val opened = mutableListOf<Label>()

    @Test
    fun opensPressedLabel() =
        runComposeUiTest {
            showLabels()

            onNodeWithText("要望").performClick()

            assertEquals(listOf("要望"), opened.map { it.name })
            onNodeWithText("見た目").assertDoesNotExist()
        }

    /** 行は札より高い。札のすぐ上や下を押しても、選ぶ一覧を開かない */
    @Test
    fun opensLabelFromWholeHeightOfLine() =
        runComposeUiTest {
            showLabels()

            onNodeWithText("要望").performTouchInput { click(topCenter - OUTSIDE) }
            onNodeWithText("要望").performTouchInput { click(bottomCenter + OUTSIDE) }

            assertEquals(listOf("要望", "要望"), opened.map { it.name })
        }

    @Test
    fun choosesLabelsFromRestOfLine() =
        runComposeUiTest {
            showLabels()

            onNodeWithContentDescription("Choose labels").performTouchInput { click(center) }

            waitForOne(hasText("見た目"))
            assertEquals(emptyList(), opened)
        }

    private fun ComposeUiTest.showLabels() {
        val labels = listOf("不具合", "要望").map { Label(it, it, LabelColor.parse("d73a4a")) }
        val choices = Choices(labels + Label("見た目", "見た目", color = null))
        setContent {
            OctavoTheme {
                val pick = Pick(labels, choices, onFind = {}, onPick = {})
                EditableFactLines(listOf(labelsFact(labels, pick, onOpen = { opened += it })), rememberFactEditing())
            }
        }
    }

    private companion object {
        /** 札の外で、行の中 */
        val OUTSIDE = Offset(0f, 4f)
    }
}
