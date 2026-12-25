package dev.clomie.octavo.feature.pull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.cancel
import dev.clomie.octavo.core.github.request
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.label.set
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.notes.unhanded
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditing
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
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
    peopleApi: PeopleApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullUiState(ref))
    val state: StateFlow<PullUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { pull -> mutableState.update { it.show(pull) } }

    private val sources =
        SourceEditing(
            api.sources,
            tasks,
            reload = changes::reload,
            onOpen = { opened -> mutableState.update { it.copy(opened = opened) } },
            onSave = { body -> mutableState.update { it.copy(sentTo = body) } },
        )

    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> mutableState.update { it.copy(people = people) } }

    private val reviewerFinder =
        ChoiceFinder(viewModelScope, search = { word -> reviewerApi.candidates(ref, word) }) { choices ->
            mutableState.update { it.copy(reviewerChoices = choices) }
        }

    private val labelFinder =
        ChoiceFinder(viewModelScope, search = { labelApi.all(ref) }) { choices ->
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
            is PullAction.ChangeState -> changeState(pull, action.change)
            is PullAction.ToggleTask -> toggleTask(pull, action.index)
            is PullAction.SetReaction -> setReaction(pull, action.kind, action.isOn)
            is PullAction.FindReviewers -> reviewerFinder.find(action.word)
            is PullAction.SetReviewer -> setReviewer(pull, action.reviewer, action.isRequested)
            PullAction.FindLabels -> labelFinder.find(word = "")
            is PullAction.SetLabel -> setLabel(pull, action.label, action.isOn)
            is PullAction.Edit -> sources.perform(action.action)
            is PullAction.FindPeople -> finder.find(action.word)
            PullAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
            is MergeAction -> performOnMerge(pull, action)
        }
    }

    private fun performOnMerge(
        pull: Pull,
        action: MergeAction,
    ) = when (action) {
        MergeAction.Press -> pressMerge(pull)
        MergeAction.ToggleLock -> mutableState.update { it.copy(merging = it.merging.toggleLock()) }
        MergeAction.Leave -> mutableState.update { it.copy(merging = Merging()) }
        MergeAction.Merge -> merge(pull)
    }

    /** ルールは途中で切り替わることがあるため、押したときに読み直す。結果が変われば [PullUiState.show] が表示を合わせる */
    private fun pressMerge(pull: Pull) {
        val status = pull.merge ?: return
        mutableState.update { it.copy(merging = it.merging.press(status)) }
        refresh(byUser = false)
    }

    private fun merge(pull: Pull) {
        val status = pull.merge ?: return
        val merging = state.value.merging
        if (merging.step != Merging.Step.Confirming || !merging.canMerge(status)) return
        tasks.change {
            // 押した後にルールか先端のコミットが変わっていると、読み直したときに merging が変わる。見ていないものは送らない
            changes.reload()
            if (state.value.merging != merging) return@change
            try {
                api.merge(pull, status.method, bypassesRules = merging.bypasses(status))
            } catch (e: GitHubException) {
                // できなかった理由が変わっていることがあるため、読み直してから失敗を見せる
                mutableState.update { it.copy(merging = Merging()) }
                changes.reload()
                throw e
            }
            changes.reload()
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
    /** この PR に書いて、まだ渡していないコメントの数 */
    val noteCount: Int = 0,
    val merging: Merging = Merging(),
    val reviewerChoices: Choices<Candidate> = Choices(),
    val labelChoices: Choices<Label> = Choices(),
    /** 書き換えるために読んだ文。入力欄を閉じていれば null */
    val opened: OpenedSource? = null,
    /** 文を保存し終えた相手。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
) {
    val error: String? get() = progress.error ?: pull?.error

    internal val isCheckingMerge: Boolean get() = pull?.merge?.isChecking == true

    internal fun show(pull: Pull) = copy(pull = pull, merging = merging.follow(this.pull, pull))
}
