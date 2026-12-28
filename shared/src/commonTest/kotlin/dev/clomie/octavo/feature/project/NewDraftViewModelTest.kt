package dev.clomie.octavo.feature.project

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class NewDraftViewModelTest : ViewModelTest() {
    private val drafts = savedFile(serializer<ProjectDrafts>(), ProjectDrafts())
    private val sent = mutableListOf<String>()

    /** 作り終えたら、書きかけを空にする */
    @Test
    fun createsDraft() =
        runTest {
            val viewModel = viewModel()
            viewModel.perform(NewDraftAction.Write("題名", "本文"))
            advanceUntilIdle()
            assertEquals(ProjectDraft(REF, "題名", "本文"), viewModel().state.value.draft)

            viewModel.perform(NewDraftAction.Create("project", " 題名 ", "本文"))
            advanceUntilIdle()

            assertContains(sent.single(), """"projectId":"project","title":"題名","body":"本文"""")
            assertEquals(
                ProjectItem.Content.Draft("d", "下書き"),
                viewModel.state.value.created
                    ?.content,
            )
            assertEquals(ProjectDraft(REF), drafts.state.value.of(REF))
            assertEquals(1, viewModel.state.value.replaceCount)
        }

    /** 書きかけは、Project ごとに残す。重なった別の画面が変えたら、開いたときに合わせる */
    @Test
    fun followsAnotherScreen() =
        runTest {
            val below = viewModel()
            viewModel().perform(NewDraftAction.Write("題名", ""))
            viewModel(REF.copy(number = 2)).perform(NewDraftAction.Write("別の題名", ""))
            advanceUntilIdle()

            below.perform(NewDraftAction.Open)

            assertEquals("題名" to 1, below.state.value.let { it.draft.title to it.replaceCount })
        }

    /** 端末の書きかけを消し終える前に開いても、送った文を戻さない */
    @Test
    fun keepsSentTextCleared() =
        runTest {
            val viewModel = viewModel()
            viewModel.perform(NewDraftAction.Write("題名", "本文"))
            advanceUntilIdle()
            val saved = drafts.state.value
            viewModel.perform(NewDraftAction.Create("project", "題名", "本文"))
            viewModel.state.first { it.created != null }
            assertEquals(saved, drafts.state.value)

            viewModel.perform(NewDraftAction.Added)
            viewModel.perform(NewDraftAction.Open)

            assertEquals(ProjectDraft(REF), viewModel.state.value.draft)
        }

    private suspend fun viewModel(ref: ProjectRef = REF) =
        NewDraftViewModel(
            ref,
            ProjectApi(
                fakeGitHub { body ->
                    sent += body
                    """{"data": {"result": {"projectItem": $DRAFT_ITEM}}}"""
                },
            ),
            drafts,
        )

    private companion object {
        val REF = ProjectRef("nagi", isOrganization = true, 4)
    }
}
