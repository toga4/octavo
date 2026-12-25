package dev.clomie.octavo.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.Actor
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
import kotlinx.coroutines.flow.asStateFlow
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
    private val mutableState =
        MutableStateFlow(
            drafts.state.value
                .of(ref)
                .let { ReviewUiState(ref, commit, verdict = it.verdict, text = it.text) },
        )
    val state: StateFlow<ReviewUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> mutableState.update { it.copy(people = people) } }

    init {
        viewModelScope.launch {
            notes.state.collect { saved ->
                val unsent = saved.of(ref).unhanded().sortedByPlace()
                // 送っている間と送った後は、送ったコメントを見せたままにする
                mutableState.update { if (it.progress.isChanging || it.isSent) it else it.copy(notes = unsent) }
            }
        }
        tasks.load(isShown = false) {
            val target = api.target(ref)
            mutableState.update { it.copy(author = target.author) }
            // 文を書いた後で送れないと分かることを、なるべく減らす
            target.requireReviewable(commit)
        }
    }

    fun perform(action: ReviewAction) {
        when (action) {
            is ReviewAction.Choose -> changeDraft { it.copy(verdict = action.verdict) }
            is ReviewAction.Write -> changeDraft { it.copy(text = action.text) }
            is ReviewAction.RemoveNote -> tasks.runAlongside { notes.update { it.remove(action.id) } }
            is ReviewAction.FindPeople -> finder.find(action.word)
            is ReviewAction.Send -> send(action.text)
        }
    }

    /** 画面を閉じても残るように、変えるたびに端末に保存する。送った後の変更は、消した内容を戻さないように捨てる */
    private fun changeDraft(change: (ReviewUiState) -> ReviewUiState) {
        val before = state.value
        val after = change(before)
        if (after == before || before.isSent) return
        mutableState.value = after
        tasks.runAlongside { drafts.update { it.put(after.draft) } }
    }

    private fun send(text: String) {
        val review = state.value.reviewOf(text)
        if (!review.canSend || state.value.isSent) return
        tasks.change {
            api.send(ref, review)
            try {
                notes.update { saved -> saved.hand(review.notes.mapTo(mutableSetOf()) { it.id }) }
                drafts.update { it.put(ReviewDraft(ref)) }
            } finally {
                // 端末に印を付けられなくても、同じレビューを 2 回送らせない
                mutableState.update { it.copy(isSent = true) }
            }
        }
    }
}

sealed interface ReviewAction {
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
    val author: Actor? = null,
    val verdict: Verdict = Verdict.Comment,
    /** 書きかけの、PR 全体へのコメント */
    val text: String = "",
    /** 一緒に送る、差分の行へのコメント */
    val notes: List<Note> = emptyList(),
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
    val isSent: Boolean = false,
) {
    internal val draft: ReviewDraft get() = ReviewDraft(ref, verdict, text)

    fun reviewOf(text: String) = Review(commit, verdict, text, notes)
}
