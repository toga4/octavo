package dev.clomie.octavo.feature.pull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.attribute.AttributeApis
import dev.clomie.octavo.core.attribute.AttributeChoices
import dev.clomie.octavo.core.attribute.AttributeEditor
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.item.ItemControlEditor
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.project.ItemProjectsEditor
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.project.ProjectTarget
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelationApis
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

/** PR の画面で選ぶ値の候補を読み、選んだものを送る */
class PullChoiceApis(
    val reviewers: ReviewerApi,
    val attributes: AttributeApis,
    val relations: RelationApis,
    val controls: ItemControlApi,
    val projects: ProjectItemApi,
    val branches: BranchApi,
)

class PullViewModel(
    ref: PullRequestRef,
    private val api: PullApi,
    private val choices: PullChoiceApis,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullUiState(ref, knownTitle = api.knownTitle(ref)))
    val state: StateFlow<PullUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.show(progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { pull -> mutableState.update { it.show(pull) } }

    private val merges = MergePerformer(mutableState, api, tasks, changes)

    private val reviewers =
        ReviewerEditor(ref, choices.reviewers, viewModelScope, changes) { found ->
            mutableState.update { it.copy(reviewerChoices = found) }
        }

    private val branches =
        BranchEditor(ref, choices.branches, viewModelScope, tasks, changes) { found ->
            mutableState.update { it.copy(baseChoices = found) }
        }

    private val issueFinder =
        ChoiceFinder(viewModelScope, search = { word -> choices.relations.issues.candidates(ref, word) }) { found ->
            mutableState.update { it.copy(issueChoices = found) }
        }

    private val attributes =
        AttributeEditor(
            ref,
            choices.attributes,
            viewModelScope,
            changes,
            onFind = { find -> mutableState.update { it.copy(attributeChoices = find(it.attributeChoices)) } },
            edit = { pull, change -> pull.copy(attributes = change(pull.attributes)) },
        )

    private val controls =
        ItemControlEditor(
            choices.controls,
            changes,
            edit = { pull, change -> pull.copy(controls = change(pull.controls)) },
        )

    private val projects =
        ItemProjectsEditor(
            ref,
            choices.projects,
            viewModelScope,
            changes,
            onFind = { found -> mutableState.update { it.copy(projectChoices = found) } },
            edit = { pull, change -> pull.copy(projects = change(pull.projects)) },
            refresh = { refresh(byUser = false) },
        )

    init {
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
            is PullAction.Review -> reviewers.perform(pull, action)
            is PullAction.ChangeProperty -> changeProperty(pull, action)
            is RevertAction -> revert(pull, action)
            is PullAction.FindIssues -> issueFinder.find(action.word)
            is PullAction.SetClosingIssue -> setClosingIssue(pull, action.issue, action.isOn)
            is BranchAction -> branches.perform(pull, action)
            is MergeAction -> merges.perform(pull, action)
        }
    }

    private fun changeProperty(
        pull: Pull,
        action: PullAction.ChangeProperty,
    ) = when (action) {
        is PullAction.Attribute -> attributes.perform(pull.id, action.action)
        is PullAction.Project -> projects.perform(pull.id, action.action)
        is PullAction.Control -> controls.perform(pull.id, action.action)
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

    private fun revert(
        pull: Pull,
        action: RevertAction,
    ) = when (action) {
        RevertAction.Create -> {
            tasks.change {
                val revert = api.revert(pull)
                mutableState.update { it.copy(revert = revert) }
            }
        }

        RevertAction.Opened -> {
            mutableState.update { it.copy(revert = null) }
        }
    }

    private fun setClosingIssue(
        pull: Pull,
        issue: RelatedIssue,
        isOn: Boolean,
    ) = changes.perform(
        { shown ->
            val others = shown.closingIssues.filterNot { it.id == issue.id }
            shown.copy(closingIssues = others + listOfNotNull(issue.takeIf { isOn }))
        },
    ) { choices.relations.links.setClosingPull(issue.id, pull.id, isOn) }

    private companion object {
        val CHECK_INTERVAL = 2.seconds
        const val MAX_CHECKS = 10
    }
}

data class PullUiState(
    val ref: PullRequestRef,
    val pull: Pull? = null,
    val merging: Merging = Merging(),
    val reviewerChoices: Choices<Candidate> = Choices(),
    val attributeChoices: AttributeChoices = AttributeChoices(),
    val baseChoices: Choices<RefChoice> = Choices(),
    /** 入れる Project の候補 */
    val projectChoices: Choices<ProjectTarget> = Choices(),
    /** マージすると閉じる Issue の候補 */
    val issueChoices: Choices<RelatedIssue> = Choices(),
    /** 変更を取り消すために作った PR。その画面を開くまで残す */
    val revert: PullRequestRef? = null,
    val progress: Progress = Progress(),
    /** 送り終えた変更の数。増えたらタイムラインを読み直す */
    val changeCount: Int = 0,
    /** 一覧などで読んだ題名。読んでいなければ null */
    private val knownTitle: String? = null,
) {
    /** まだ分からなければ null */
    val title: String? get() = pull?.title ?: knownTitle

    /** 見出しの高さが決まった。読めなかったときは、見出しの代わりに理由を見せる */
    internal val isHeadingKnown: Boolean get() = title != null || error != null

    /** まだ読んでいないため、一覧などで読んだ題名だけを見せる */
    internal val showsOnlyTitle: Boolean get() = pull == null && knownTitle != null

    val error: String? get() = progress.error ?: pull?.error

    internal val isCheckingMerge: Boolean get() = pull?.merge?.isChecking == true

    internal fun show(progress: Progress) =
        copy(progress = progress, changeCount = changeCount.countChange(this.progress, progress))

    internal fun show(pull: Pull) = copy(pull = pull, merging = merging.follow(this.pull, pull))
}
