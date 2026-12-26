package dev.clomie.octavo.feature.pull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.cancel
import dev.clomie.octavo.core.github.request
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.label.set
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.notes.unhanded
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.task.countChange
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

class PullViewModel(
    private val ref: PullRequestRef,
    private val api: PullApi,
    private val reviewerApi: ReviewerApi,
    private val labelApi: LabelApi,
    private val notes: JsonFile<Notes>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullUiState(ref))
    val state: StateFlow<PullUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.show(progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { pull -> mutableState.update { it.show(pull) } }

    private val merges = MergePerformer(mutableState, api, tasks, changes)

    private val reviewerFinder =
        ChoiceFinder(viewModelScope, search = { word -> reviewerApi.candidates(ref, word) }) { choices ->
            mutableState.update { it.copy(reviewerChoices = choices) }
        }

    private val labelFinder =
        ChoiceFinder(viewModelScope, search = { labelApi.all(ref.repository) }) { choices ->
            mutableState.update { it.copy(labelChoices = choices) }
        }

    init {
        viewModelScope.launch {
            notes.state.collect { saved ->
                mutableState.update { it.copy(noteCount = saved.of(ref).unhanded().size) }
            }
        }
        viewModelScope.launch {
            state.map { it.isCheckingMerge }.distinctUntilChanged().collectLatest { if (it) refreshUntilChecked() }
        }
    }

    /** GitHub は、PR を読まれてから、マージできるかを計算する。答えが出るまで、間を空けて読み直す */
    private suspend fun refreshUntilChecked() =
        repeat(MAX_CHECKS) {
            delay(CHECK_INTERVAL)
            refresh(byUser = false)
        }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.pull == null) { changes.reload() }

    fun perform(action: PullAction) {
        val pull = state.value.pull ?: return
        when (action) {
            PullAction.TalksChanged -> tasks.reload { changes.reload() }
            is PullAction.ChangeState -> changeState(pull, action.change)
            is PullAction.ToggleTask -> toggleTask(pull, action.index)
            is PullAction.SetReaction -> setReaction(pull, action.kind, action.isOn)
            is PullAction.FindReviewers -> reviewerFinder.find(action.word)
            is PullAction.SetReviewer -> setReviewer(pull, action.reviewer, action.isRequested)
            PullAction.FindLabels -> labelFinder.find(word = "")
            is PullAction.SetLabel -> setLabel(pull, action.label, action.isOn)
            is MergeAction -> merges.perform(pull, action)
        }
    }

    private fun changeState(
        pull: Pull,
        change: PullChange,
    ) = tasks.change {
        api.changeState(change, pull)
        changes.reload()
    }

    private fun toggleTask(
        pull: Pull,
        index: Int,
    ) {
        val body = pull.editableBody ?: return
        val shown = pull.body.tasks()
        changes.perform({ it.copy(body = it.body.toggleTask(shown, index)) }) { api.toggleTask(body, shown, index) }
    }

    private fun setReaction(
        pull: Pull,
        kind: ReactionKind,
        isOn: Boolean,
    ) = changes.perform({ it.copy(reactions = it.reactions.set(kind, isOn)) }) { api.setReaction(pull, kind, isOn) }

    /** GitHub は、頼めない相手への依頼を無視し、チームへの依頼をメンバーへの依頼に置き換えることがあるため、送った後に読み直す */
    private fun setReviewer(
        pull: Pull,
        reviewer: Actor,
        isRequested: Boolean,
    ) = changes.perform(
        { shown ->
            val reviewers = shown.reviewers
            shown.copy(reviewers = if (isRequested) reviewers.request(reviewer) else reviewers.cancel(reviewer))
        },
        reloadsAfter = true,
    ) { if (isRequested) reviewerApi.request(pull, reviewer) else reviewerApi.cancel(pull, reviewer) }

    private fun setLabel(
        pull: Pull,
        label: Label,
        isOn: Boolean,
    ) = changes.perform({ it.copy(labels = it.labels.set(label, isOn)) }) { labelApi.set(pull.id, label, isOn) }

    private companion object {
        val CHECK_INTERVAL = 2.seconds
        const val MAX_CHECKS = 10
    }
}

data class PullUiState(
    val ref: PullRequestRef,
    val pull: Pull? = null,
    /** この PR に書いて、まだコピーしていないコメントの数 */
    val noteCount: Int = 0,
    val merging: Merging = Merging(),
    val reviewerChoices: Choices<Candidate> = Choices(),
    val labelChoices: Choices<Label> = Choices(),
    val progress: Progress = Progress(),
    /** 送り終えた変更の数。増えたらタイムラインを読み直す */
    val changeCount: Int = 0,
) {
    val error: String? get() = progress.error ?: pull?.error

    internal val isCheckingMerge: Boolean get() = pull?.merge?.isChecking == true

    internal fun show(progress: Progress) =
        copy(progress = progress, changeCount = changeCount.countChange(this.progress, progress))

    internal fun show(pull: Pull) = copy(pull = pull, merging = merging.follow(this.pull, pull))
}
