package dev.clomie.octavo.feature.discussions

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.discussion.CategoryApi
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NewDiscussionViewModelTest : ViewModelTest() {
    private val drafts = savedFile(serializer<DiscussionDrafts>(), DiscussionDrafts())
    private val sent = mutableListOf<String>()

    @Test
    fun createsInPickedCategory() =
        runTest {
            val viewModel = opened()
            viewModel.perform(NewDiscussionAction.Write("行番号の幅", "そろえたい"))
            pick(viewModel, "qa")

            viewModel.perform(NewDiscussionAction.Create(" 行番号の幅 ", "そろえたい"))
            advanceUntilIdle()

            val request = sent.single { "createDiscussion" in it }
            assertContains(request, """"repositoryId":"id-of-octavo"""")
            assertContains(request, """"categoryId":"qa"""")
            assertContains(request, """"title":"行番号の幅"""")
            assertContains(request, """"body":"そろえたい"""")
            val state = viewModel.state.value
            assertEquals(DiscussionRef("toga4", "octavo", 12), state.created)
            // 続けて書けるように、カテゴリだけを残す
            assertEquals(DiscussionDraft(OCTAVO, category = "qa"), state.draft)
            assertEquals(state.draft, drafts.state.value.of(OCTAVO))
        }

    /** 違うカテゴリに作らないように、初めは選んでおかない */
    @Test
    fun asksForCategory() =
        runTest {
            val viewModel = opened()
            viewModel.perform(NewDiscussionAction.Write("題名", "本文"))
            assertFalse(viewModel.state.value.canCreate)

            viewModel.perform(NewDiscussionAction.Create("題名", "本文"))
            advanceUntilIdle()
            assertEquals(emptyList(), sent.filter { "createDiscussion" in it })

            pick(viewModel, "ideas")
            assertTrue(viewModel.state.value.canCreate)
        }

    /** GitHub は、本文の無い Discussion を断る */
    @Test
    fun asksForBody() =
        runTest {
            val viewModel = opened()
            pick(viewModel, "ideas")
            viewModel.perform(NewDiscussionAction.Write("題名", " "))
            assertFalse(viewModel.state.value.canCreate)

            viewModel.perform(NewDiscussionAction.Write("題名", "本文"))
            assertTrue(viewModel.state.value.canCreate)
        }

    /** 書きかけは、リポジトリごとに残す */
    @Test
    fun restoresDraft() =
        runTest {
            val first = opened()
            first.perform(NewDiscussionAction.Write("題名", "本文"))
            pick(first, "ideas")
            advanceUntilIdle()

            assertEquals(DiscussionDraft(OCTAVO, "題名", "本文", "ideas"), opened().state.value.draft)
            assertEquals(DiscussionDraft(WEB), opened(WEB).state.value.draft)
        }

    /** 重なった別の画面が書きかけを変えたら、開いたときに合わせる */
    @Test
    fun followsAnotherScreen() =
        runTest {
            val below = opened()
            val above = opened()
            above.perform(NewDiscussionAction.Write("題名", "本文"))
            advanceUntilIdle()

            below.perform(NewDiscussionAction.Open)

            assertEquals("題名" to 1, below.state.value.let { it.draft.title to it.replaceCount })
        }

    private fun pick(
        viewModel: NewDiscussionViewModel,
        id: String,
    ) {
        val category =
            viewModel.state.value.categories
                .orEmpty()
                .single { it.id == id }
        viewModel.perform(NewDiscussionAction.PickCategory(category))
    }

    private suspend fun TestScope.opened(repository: RepositoryRef = OCTAVO): NewDiscussionViewModel {
        val gitHub =
            fakeGitHub { body ->
                sent += body
                newDiscussionResponse(body)
            }
        val viewModel =
            NewDiscussionViewModel(
                repository,
                NewDiscussionApi(gitHub, CategoryApi(gitHub)),
                PeopleApi(gitHub),
                drafts,
            )
        viewModel.perform(NewDiscussionAction.Open)
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        val OCTAVO = RepositoryRef("toga4", "octavo")
        val WEB = RepositoryRef("nagi", "web")
    }
}
