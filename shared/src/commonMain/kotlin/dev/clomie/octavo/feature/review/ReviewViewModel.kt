package dev.clomie.octavo.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.notes.sortedByPlace
import dev.clomie.octavo.core.notes.unhanded
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** ほかの人の PR に送るレビュー。[commit] は、この画面を開く前に見ていたコミット */
class ReviewViewModel(
    private val ref: PullRequestRef,
    private val commit: String,
    private val api: ReviewApi,
    private val notes: JsonFile<Notes>,
    private val drafts: JsonFile<ReviewDrafts>,
    peopleApi: PeopleApi,
) : ViewModel() {
    val state: StateFlow<ReviewUiState>
        field =
        MutableStateFlow(
            drafts.state.value
                .of(ref)
                .let { ReviewUiState(ref, commit, verdict = it.verdict, text = it.text) },
        )

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }
    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> state.update { it.copy(people = people) } }

    init {
        viewModelScope.launch {
            notes.state.collect { saved ->
                val unsent = saved.of(ref).unhanded().sortedByPlace()
                // 送っている間と送った後は、送ったコメントを見せたままにする
                state.update { if (it.progress.isChanging || it.isSent) it else it.copy(notes = unsent) }
            }
        }
        load()
    }

    fun perform(action: ReviewAction) {
        when (action) {
            is ReviewAction.Choose -> changeDraft { it.copy(verdict = action.verdict) }
            is ReviewAction.Write -> changeDraft { it.copy(text = action.text) }
            is ReviewAction.RemoveNote -> tasks.runAlongside { notes.update { it.remove(action.id) } }
            is ReviewAction.FindPeople -> finder.find(action.word)
            is ReviewAction.Send -> send(action.text)
            ReviewAction.Discard -> discard()
            ReviewAction.Load -> load()
        }
    }

    /** 文を書いた後で送れないと分かることを減らすため、開いたときにも確かめる */
    private fun load() =
        tasks.load(isShown = false) {
            readTarget().requireReviewable(commit)
        }

    private suspend fun readTarget(): ReviewTarget {
        val target = api.target(ref)
        state.update { it.copy(target = target, verdict = if (target.isMine) Verdict.Comment else it.verdict) }
        return target
    }

    private fun discard() {
        val pending = state.value.pending ?: return
        tasks.change {
            api.discard(pending)
            state.update { it.copy(target = it.target?.copy(pending = null)) }
        }
    }

    /** 画面を閉じても残るように、変えるたびに端末に保存する。送った後の変更は、消した内容を戻さないように捨てる */
    private fun changeDraft(change: (ReviewUiState) -> ReviewUiState) {
        val before = state.value
        val after = change(before)
        if (after == before || before.isSent) return
        state.value = after
        tasks.runAlongside { drafts.update { it.put(after.draft) } }
    }

    private fun send(text: String) {
        val shown = state.value
        if (!shown.canSend(text) || shown.isSent) return
        val review = shown.reviewOf(text)
        tasks.change {
            val target = readTarget()
            // 画面に見せていないコメントを、一緒に送らない
            if (!target.hasSamePending(shown.target)) {
                throw GitHubException.Refused("Your pending review was changed on GitHub. Check it, then submit")
            }
            api.send(target, review, onAdd = ::moveToPending)
            try {
                notes.update { saved -> saved.hand(review.notes.mapTo(mutableSetOf()) { it.id }) }
                drafts.update { it.put(ReviewDraft(ref)) }
            } finally {
                // 端末に印を付けられなくても、同じレビューを 2 回送らせない
                state.update { it.copy(isSent = true) }
            }
        }
    }

    /** 送り終える前に失敗しても、足したコメントをもう一度足さない */
    private suspend fun moveToPending(note: Note) {
        state.update { it.copy(notes = it.notes - note, target = it.target?.plus(note)) }
        notes.update { it.hand(setOf(note.id)) }
    }
}

private fun ReviewTarget.plus(note: Note) = copy(pending = pending?.plus(note))

private fun ReviewTarget.hasSamePending(shown: ReviewTarget?): Boolean {
    val before = shown?.pending ?: return pending == null
    return pending?.matches(before) == true
}

sealed interface ReviewAction {
    /** 開いたときに読めなかった PR を、読み直す */
    data object Load : ReviewAction

    /** GitHub にある、書きかけのレビューを捨てる */
    data object Discard : ReviewAction

    data class Choose(
        val verdict: Verdict,
    ) : ReviewAction

    /** 書きかけの、PR 全体へのコメントを [text] に変える */
    data class Write(
        val text: String,
    ) : ReviewAction

    data class RemoveNote(
        val id: Int,
    ) : ReviewAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : ReviewAction

    /** [text] を PR 全体へのコメントにして、レビューを送る */
    data class Send(
        val text: String,
    ) : ReviewAction
}

data class ReviewUiState(
    val ref: PullRequestRef,
    val commit: String,
    /** 読むまでは null */
    val target: ReviewTarget? = null,
    val verdict: Verdict = Verdict.Comment,
    /** 書きかけの、PR 全体へのコメント */
    val text: String = "",
    /** この PR に書いた、差分の行へのコメント */
    val notes: List<Note> = emptyList(),
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
    val isSent: Boolean = false,
) {
    internal val draft: ReviewDraft get() = ReviewDraft(ref, verdict, text)

    val pending: PendingReview? get() = target?.pending

    /** レビューと一緒に送るコメント。自分の PR に書いたコメントは、コピーして使うもので、GitHub には送らない */
    val sentNotes: List<Note> get() = if (target?.isMine == true) emptyList() else notes

    /** 一緒に送る、コードへのコメントの数 */
    val count: Int get() = sentNotes.size + (pending?.comments?.size ?: 0)

    /** GitHub は、結論が Approve でないレビューを、コメントが 1 つも無いと受け付けない */
    fun canSend(text: String): Boolean {
        val texts = listOfNotNull(text, pending?.text)
        return target != null && (verdict == Verdict.Approve || count > 0 || texts.any { it.isNotBlank() })
    }

    fun reviewOf(text: String) = Review(commit, verdict, text, sentNotes)
}
