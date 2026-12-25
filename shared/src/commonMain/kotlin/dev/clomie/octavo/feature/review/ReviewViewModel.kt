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
    peopleApi: PeopleApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ReviewUiState(ref, commit))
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
            is ReviewAction.Choose -> mutableState.update { it.copy(verdict = action.verdict) }
            is ReviewAction.RemoveNote -> tasks.runAlongside { notes.update { it.remove(action.id) } }
            is ReviewAction.FindPeople -> finder.find(action.word)
            is ReviewAction.Send -> send(action.text)
        }
    }

    private fun send(text: String) {
        val review = state.value.reviewOf(text)
        if (!review.canSend || state.value.isSent) return
        tasks.change {
            api.send(ref, review)
            try {
                notes.update { saved -> saved.hand(review.notes.mapTo(mutableSetOf()) { it.id }) }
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
    /** 一緒に送る、差分の行へのコメント */
    val notes: List<Note> = emptyList(),
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
    val isSent: Boolean = false,
) {
    fun reviewOf(text: String) = Review(commit, verdict, text, notes)
}
