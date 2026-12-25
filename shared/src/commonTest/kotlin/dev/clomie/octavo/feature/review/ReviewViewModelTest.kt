package dev.clomie.octavo.feature.review

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.feature.review.FakeReviews.Companion.note
import dev.clomie.octavo.feature.review.FakeReviews.Companion.ref
import dev.clomie.octavo.testDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ReviewViewModelTest : ViewModelTest() {
    private val gitHub = FakeReviews()
    private val first = note(1, listOf("    first()"), start = 11)
    private val handed = note(2, listOf("    second()"), start = 12).copy(isHanded = true)
    private val other = first.copy(id = 3, pull = PullRequestRef("toga4", "octavo", 7))

    @Test
    fun sendsUnhandedNotesAndMarksThem() =
        runTest {
            val notes = notes()
            val viewModel = loadedViewModel(notes)
            assertEquals(listOf(first), viewModel.state.value.notes)

            viewModel.perform(ReviewAction.Send(""))
            val sent = viewModel.state.first { it.isSent && it.progress == Progress() }

            assertEquals(1, gitHub.sent.size)
            assertEquals(
                listOf(true, true, false),
                notes.state.value.items
                    .map { it.isHanded },
            )
            // 画面が閉じるまでの間に、送ったコメントを消さない
            assertEquals(listOf(first), sent.notes)
        }

    @Test
    fun keepsNotesWhenSendingFails() =
        runTest {
            val notes = notes()
            val viewModel = loadedViewModel(notes)
            gitHub.isOffline = true

            viewModel.perform(ReviewAction.Send("文"))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertFalse(failed.isSent)
            assertEquals(listOf(first, handed, other), notes.state.value.items)
        }

    /** Approve だけは、コメントが 1 つも無くても送れる */
    @Test
    fun sendsEmptyReviewOnlyToApprove() =
        runTest {
            val viewModel = loadedViewModel(notes(Notes()))

            viewModel.perform(ReviewAction.Send(" "))
            assertFalse(viewModel.state.value.progress.isChanging)
            viewModel.perform(ReviewAction.Choose(Verdict.Approve))
            viewModel.perform(ReviewAction.Send(""))
            val _ = viewModel.state.first { it.isSent }

            assertEquals(1, gitHub.sent.size)
        }

    /** 文を書く前に、送れないことを伝える */
    @Test
    fun warnsOnOpeningWhenPullIsUpdated() =
        runTest {
            gitHub.head = "next"

            val opened = viewModel(notes()).state.first { it.progress.error != null }

            assertEquals("hana-k", opened.author?.name)
        }

    @Test
    fun removesNote() =
        runTest {
            val notes = notes()
            val viewModel = loadedViewModel(notes)

            viewModel.perform(ReviewAction.RemoveNote(first.id))
            val _ = viewModel.state.first { it.notes.isEmpty() }

            assertEquals(listOf(handed, other), notes.state.value.items)
        }

    private suspend fun notes(saved: Notes = Notes(listOf(first, handed, other))) =
        JsonFile(FakeFileSystem(), "/data".toPath(), "notes.json", serializer<Notes>(), Notes(), testDispatcher())
            .apply { update { saved } }

    private suspend fun viewModel(notes: JsonFile<Notes>): ReviewViewModel {
        val client = gitHub.client()
        return ReviewViewModel(ref, "head", ReviewApi(client), notes, PeopleApi(client))
    }

    private suspend fun loadedViewModel(notes: JsonFile<Notes>): ReviewViewModel {
        val viewModel = viewModel(notes)
        val _ = viewModel.state.first { it.author != null && it.progress == Progress() }
        return viewModel
    }
}
