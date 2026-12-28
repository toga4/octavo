package dev.clomie.octavo.feature.project

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.project.ProjectValue
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class ProjectViewModelTest : ViewModelTest() {
    private val sent = mutableListOf<String>()
    private val reads get() = sent.filter { "items(first" in it }

    @Test
    fun readsViews() =
        runTest {
            val project = opened().state.value.project!!

            assertEquals(ProjectRef("nagi", isOrganization = true, 4), project.ref)
            val (table, board, roadmap) = project.views
            assertEquals(ProjectView.Layout.Table, table.layout)
            assertEquals("is:open", table.filter)
            // 題名は、値としては並べない
            assertEquals(listOf("Status", "Points"), table.fields.map { it.name })
            assertEquals(listOf("Points" to true), table.sorts.map { it.field.name to it.isDescending })
            assertEquals("Status", board.columnBy?.name)
            // GitHub は、roadmap が使う日付を、見せる項目に含めない
            assertEquals(listOf("Due", "Status", "Points"), roadmap.fields.map { it.name })
            assertEquals(listOf("Todo", "Done"), board.columnBy?.options?.map { it.name })
        }

    /** 並べ方はすべての項目で決まるため、続きも読む */
    @Test
    fun readsAllItems() =
        runTest {
            val items = opened().state.value.items!!

            assertEquals(true, items.isComplete)
            assertEquals(listOf("pull", "draft", "hidden"), items.items.map { it.id })
            assertContains(reads[0], """"query":"is:open"""")
            assertContains(reads[1], """"after":"next"""")
            val (pull, draft, hidden) = items.items
            assertEquals(
                PullRequestRef("toga4", "octavo", 42),
                assertIs<ProjectItem.Content.Pull>(pull.content).pull.ref,
            )
            assertEquals(ProjectItem.Content.Draft("下書き"), draft.content)
            assertEquals(ProjectItem.Content.Hidden, hidden.content)
            assertEquals(
                mapOf(
                    "points" to ProjectValue.Plain(FieldValue.Number(2.5)),
                    "sprint" to ProjectValue.Iteration("s1", "Sprint 1", LocalDate(2026, 1, 5), days = 14),
                    "estimate" to ProjectValue.Plain(FieldValue.Text("小")),
                ),
                pull.values,
            )
            assertEquals(LocalDate(2026, 1, 18), assertIs<ProjectValue.Iteration>(pull.values["sprint"]).end)
        }

    /** 絞る条件が同じなら読み直さず、違えば読み直す */
    @Test
    fun readsAgainOnlyForAnotherFilter() =
        runTest {
            val viewModel = opened()
            val (table, board, same) =
                viewModel.state.value.project!!
                    .views
            val count = reads.size

            viewModel.show(same)
            advanceUntilIdle()
            assertEquals(count, reads.size)
            assertEquals(same, viewModel.state.value.view)

            viewModel.show(board)
            assertEquals(null, viewModel.state.value.items)
            advanceUntilIdle()
            assertContains(reads.last { "next" !in it }, """"query":""""")
            assertEquals(
                true,
                viewModel.state.value.items
                    ?.isComplete,
            )
            assertEquals(table.number, 1)
        }

    /** リンクが指す view から始め、無ければ先頭の view を見せる */
    @Test
    fun startsWithLinkedView() =
        runTest {
            assertEquals(
                2,
                opened(view = 2)
                    .state.value.view
                    ?.number,
            )
            assertEquals(
                1,
                opened(view = 9)
                    .state.value.view
                    ?.number,
            )
        }

    private suspend fun TestScope.opened(view: Int? = null): ProjectViewModel {
        val gitHub =
            fakeGitHub { body ->
                sent += body
                when {
                    "items(first" !in body -> PROJECT_RESPONSE
                    """"after":"next"""" in body -> projectItemsResponse(nodes(DRAFT_ITEM, HIDDEN_ITEM))
                    else -> projectItemsResponse(nodes(PULL_ITEM, next = "next"))
                }
            }
        val viewModel = ProjectViewModel(ProjectRef("nagi", isOrganization = true, 4), ProjectApi(gitHub), view)
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }
}
