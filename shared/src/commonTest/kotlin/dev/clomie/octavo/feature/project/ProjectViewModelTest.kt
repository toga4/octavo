package dev.clomie.octavo.feature.project

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.SourceApi
import dev.clomie.octavo.core.project.EntryAction
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.project.ProjectValue
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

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
            assertEquals(ProjectItem.Content.Draft("d", "下書き"), draft.content)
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

            viewModel.perform(ProjectAction.Show(same))
            advanceUntilIdle()
            assertEquals(count, reads.size)
            assertEquals(same, viewModel.state.value.view)

            viewModel.perform(ProjectAction.Show(board))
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

    /** 値はすぐに変え、しまったものと外したものは、一覧から消す */
    @Test
    fun changesItems() =
        runTest {
            val viewModel = opened()
            val project = viewModel.state.value.project!!
            val pull =
                viewModel.state.value.items!!
                    .items
                    .first()
            val entry = project.entryOf(pull)
            val points = entry.fields.single { it.name == "Points" }

            viewModel.perform(ProjectAction.Change(EntryAction.SetField(entry, points, FieldValue.Number(5.0))))
            assertEquals(ProjectValue.Plain(FieldValue.Number(5.0)), viewModel.valuesOf("pull")["points"])
            advanceUntilIdle()
            assertContains(sent.last(), """"itemId":"pull","fieldId":"points","value":{"number":5.0}""")

            viewModel.perform(ProjectAction.Change(EntryAction.SetArchived(entry, isOn = true)))
            assertEquals(listOf("draft", "hidden"), viewModel.ids())
            viewModel.perform(ProjectAction.Change(EntryAction.Remove(entry.copy(id = "hidden"))))
            assertEquals(listOf("draft"), viewModel.ids())
            advanceUntilIdle()
            assertContains(sent.last(), "deleteProjectV2Item")
        }

    /** 作った下書きは、GitHub の一覧に入る前から並べ、見ていた列の値を付ける */
    @Test
    fun addsDraftToColumn() =
        runTest {
            val viewModel = opened(view = 2)
            val status =
                viewModel.state.value.view!!
                    .columnBy!!
            val item = ProjectItem("new", ProjectItem.Content.Draft("d2", "新しい"), Instant.fromEpochSeconds(0))
            val count = reads.size

            viewModel.perform(ProjectAction.Add(item, status to status.options.last()))
            assertEquals("new", viewModel.ids().last())
            val columns =
                viewModel.state.value.items!!
                    .items
                    .groupedBy(status, keepsEmpty = true)
            assertEquals(listOf("new"), columns.single { it.name == "Done" }.items.map { it.id })
            advanceTimeBy(1.seconds)
            assertContains(sent.last(), """"itemId":"new","fieldId":"status","value":{"singleSelectOptionId":"done"}""")
            assertEquals(count, reads.size)

            // 自動の設定が値を付けた頃に、読み直す
            advanceUntilIdle()
            assertEquals(count + 2, reads.size)
        }

    @Test
    fun editsDraft() =
        runTest {
            val viewModel = opened()
            val body = EditableBody(EditableBody.Kind.ProjectDraft, "d")

            viewModel.perform(ProjectAction.Edit(SourceAction.Open(body)))
            advanceUntilIdle()
            val opened = viewModel.state.value.opened!!
            assertEquals(SourceText("下書き", "本文"), opened.text)

            viewModel.perform(ProjectAction.Edit(SourceAction.Save(body, opened.text, SourceText("直した", "本文"))))
            advanceUntilIdle()
            assertContains(sent.single { "updateProjectV2DraftIssue" in it }, """"draftIssueId":"d","title":"直した"""")
            assertEquals(null, viewModel.state.value.opened)
        }

    private fun ProjectViewModel.ids() =
        state.value.items!!
            .items
            .map { it.id }

    private fun ProjectViewModel.valuesOf(id: String) =
        state.value.items!!
            .items
            .single { it.id == id }
            .values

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
                    "mutation" in body -> """{"data": {"result": {"clientMutationId": null}}}"""
                    "... on DraftIssue { title body }" in body -> SOURCE
                    "items(first" !in body -> PROJECT_RESPONSE
                    """"after":"next"""" in body -> projectItemsResponse(nodes(DRAFT_ITEM, HIDDEN_ITEM))
                    else -> projectItemsResponse(nodes(PULL_ITEM, next = "next"))
                }
            }
        val viewModel = ProjectViewModel(REF, ProjectApi(gitHub), ProjectItemApi(gitHub), SourceApi(gitHub), view)
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        val REF = ProjectRef("nagi", isOrganization = true, 4)
        const val SOURCE = """{"data": {"node": {"title": "下書き", "body": "本文"}}}"""
    }
}
