package dev.clomie.octavo.feature.review

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.feature.review.FakeReviews.Companion.note
import dev.clomie.octavo.feature.review.FakeReviews.Companion.ref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ReviewViewModelTest : ViewModelTest() {
    private val gitHub = FakeReviews()
    private val first = note(1, listOf("    first()"), start = 11)
    private val handed = note(2, listOf("    second()"), start = 12).copy(isHanded = true)
    private val other = first.copy(id = 3, pull = PullRequestRef("toga4", "octavo", 7))
    private val pending =
        PendingReview("review-1", "", listOf(PendingComment("comment-1", "Line.kt:12", "Web で書いた文")))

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

            assertEquals("hana-k", opened.target?.author?.name)
        }

    /** 途中で失敗したときに、足したコメントをもう一度足さない */
    @Test
    fun continuesAddingAfterFailure() =
        runTest {
            val second = first.copy(id = 4, code = listOf("    second()"), start = 12, end = 12, text = "コメント 4")
            val notes = notes(Notes(listOf(first, second)))
            gitHub.pending = pending
            gitHub.room = 1
            val viewModel = loadedViewModel(notes)
            assertEquals(3, viewModel.state.value.count)

            viewModel.perform(ReviewAction.Send(""))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertEquals(listOf(second), failed.notes)
            assertEquals(3, failed.count)
            assertEquals(
                listOf(true, false),
                notes.state.value.items
                    .map { it.isHanded },
            )

            gitHub.room = 1
            viewModel.perform(ReviewAction.Send(""))
            val _ = viewModel.state.first { it.isSent }
            assertEquals(1, gitHub.submitted.size)
            // 本文を省くと、GitHub は書きかけの文を残す
            assertFalse("body" in gitHub.submitted.single())
        }

    /** 開いた後に Web で足したコメントを、見せずに送らない */
    @Test
    fun showsPendingReviewChangedAfterOpening() =
        runTest {
            val viewModel = loadedViewModel(notes(Notes()))
            gitHub.pending = pending

            viewModel.perform(ReviewAction.Send("文"))
            val refused = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertEquals(pending, refused.pending)
            assertEquals(emptyList(), gitHub.sent + gitHub.submitted)

            viewModel.perform(ReviewAction.Send("文"))
            val _ = viewModel.state.first { it.isSent }
            assertEquals(1, gitHub.submitted.size)
        }

    @Test
    fun discardsPendingReview() =
        runTest {
            val notes = notes()
            gitHub.pending = pending
            val viewModel = loadedViewModel(notes)

            viewModel.perform(ReviewAction.Discard)
            val discarded = viewModel.state.first { it.pending == null && it.progress == Progress() }

            assertEquals(null, gitHub.pending)
            // 端末にあるコメントは残す
            assertEquals(listOf(first), discarded.notes)
        }

    /** 自分の PR に書いたコメントは、コピーして使うもので、レビューには含めない */
    @Test
    fun submitsOnlyPendingReviewOnOwnPull() =
        runTest {
            val notes = notes()
            val drafts = drafts().apply { update { it.put(ReviewDraft(ref, Verdict.Approve)) } }
            gitHub.isMine = true
            gitHub.pending = pending
            val viewModel = loadedViewModel(notes, drafts)
            assertEquals(1, viewModel.state.value.count)

            viewModel.perform(ReviewAction.Send(""))
            val _ = viewModel.state.first { it.isSent && it.progress == Progress() }

            assertEquals(
                "COMMENT",
                gitHub.submitted
                    .single()
                    .getValue("event")
                    .jsonPrimitive.content,
            )
            assertEquals(listOf(first, handed, other), notes.state.value.items)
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

    /** 画面を閉じて開き直しても、書きかけの文と選んだ結論を戻す。送り終えたら消す */
    @Test
    fun restoresDraftUntilSent() =
        runTest {
            val drafts = drafts()
            val closed = loadedViewModel(notes(), drafts)
            closed.perform(ReviewAction.Choose(Verdict.RequestChanges))
            closed.perform(ReviewAction.Write("直して"))
            val _ = drafts.state.first { it.of(ref).text.isNotEmpty() }

            val opened = loadedViewModel(notes(), drafts)
            assertEquals(ReviewDraft(ref, Verdict.RequestChanges, "直して"), opened.state.value.draft)
            gitHub.isOffline = true
            opened.perform(ReviewAction.Send("直して"))
            val _ = opened.state.first { it.progress.error != null && !it.progress.isChanging }
            assertEquals(
                "直して",
                drafts.state.value
                    .of(ref)
                    .text,
            )

            gitHub.isOffline = false
            opened.perform(ReviewAction.Send("直して"))
            val _ = opened.state.first { it.isSent && it.progress == Progress() }
            // 画面が閉じるまでに届いた入力で、消した文を戻さない
            opened.perform(ReviewAction.Write("直して。"))
            assertEquals(ReviewDrafts(), drafts.state.value)
        }

    @Test
    fun keepsDraftForEachPull() {
        val other = ReviewDraft(PullRequestRef("toga4", "octavo", 7), text = "別の PR")
        val drafts = ReviewDrafts().put(other).put(ReviewDraft(ref, text = "1")).put(ReviewDraft(ref, text = "2"))

        assertEquals(listOf(other, ReviewDraft(ref, text = "2")), drafts.items)
        assertEquals(listOf(other), drafts.put(ReviewDraft(ref)).items)
    }

    private suspend fun notes(saved: Notes = Notes(listOf(first, handed, other))) =
        savedFile(serializer<Notes>(), Notes()).apply { update { saved } }

    private fun drafts() = savedFile(serializer<ReviewDrafts>(), ReviewDrafts())

    private suspend fun viewModel(
        notes: JsonFile<Notes>,
        drafts: JsonFile<ReviewDrafts>? = null,
    ): ReviewViewModel {
        val client = gitHub.client()
        return ReviewViewModel(ref, "head", ReviewApi(client), notes, drafts ?: drafts(), PeopleApi(client))
    }

    private suspend fun loadedViewModel(
        notes: JsonFile<Notes>,
        drafts: JsonFile<ReviewDrafts>? = null,
    ): ReviewViewModel {
        val viewModel = viewModel(notes, drafts)
        val _ = viewModel.state.first { it.target != null && it.progress == Progress() }
        return viewModel
    }
}
