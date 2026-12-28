package dev.clomie.octavo.core.project

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.pick.AddFactLine
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.EditableFactLines
import dev.clomie.octavo.core.pick.rememberFactEditing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalTestApi::class)
class ProjectFactsTest {
    private val performed = mutableListOf<ItemProjectsAction>()

    /** 項目を選ぶと、続けて、その候補を同じ所に開く */
    @Test
    fun choosesStatus() =
        runComposeUiTest {
            show(sampleProjects)

            onNodeWithContentDescription("Choose 差分の見せ方").performClick()
            onNodeWithText("Status").performClick()
            onNode(hasText("Done") and hasClickAction()).performClick()

            val action = assertIs<EntryAction.SetField>(assertIs<ItemProjectsAction.Change>(performed.last()).action)
            assertEquals("status", action.field.id)
            onNodeWithText("Todo").assertDoesNotExist()
        }

    /** 外すと値が消えるため、もう一度押すまで外さない */
    @Test
    fun removesAfterConfirmation() =
        runComposeUiTest {
            show(sampleProjects)

            onNodeWithContentDescription("Choose 差分の見せ方").performClick()
            onNodeWithText("Remove from project").performClick()
            assertEquals(emptyList(), performed)
            onNodeWithText("Its values in this project will be lost").assertIsDisplayed()
            onNodeWithText("Remove from project").performClick()

            assertEquals(ItemProjectsAction.Change(EntryAction.Remove(sampleProjects.entries[0])), performed.single())
        }

    @Test
    fun restoresArchived() =
        runComposeUiTest {
            show(sampleProjects)

            onNodeWithContentDescription("Choose 次に出す版").performClick()
            onNodeWithText("Restore").performClick()

            val action = EntryAction.SetArchived(sampleProjects.entries[1], isOn = false)
            assertEquals(ItemProjectsAction.Change(action), performed.single())
        }

    /** もう入っている Project は、足す候補に並べない */
    @Test
    fun offersOthers() =
        runComposeUiTest {
            val other = sampleProjects.entries[0].project.copy(id = "project-3", title = "読みやすさ")
            show(sampleProjects, listOf(sampleProjects.entries[0].project, other))

            onNodeWithText("Add").performClick()
            onNodeWithText("Project").performClick()
            onNode(hasText("差分の見せ方") and hasAnyAncestor(isPopup())).assertDoesNotExist()
            onNodeWithText("読みやすさ").performClick()

            assertEquals(ItemProjectsAction.Add(other), performed.last())
        }

    private fun ComposeUiTest.show(
        projects: ItemProjects,
        found: List<ProjectTarget> = emptyList(),
    ) = setContent {
        OctavoTheme {
            val editing = rememberFactEditing()
            val facts = projectFacts(projects, Choices(found, isSearching = false), onPerform = { performed += it })
            Column {
                EditableFactLines(facts, editing)
                AddFactLine(facts, editing)
            }
        }
    }
}
