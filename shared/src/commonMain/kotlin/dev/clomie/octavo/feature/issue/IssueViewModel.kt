package dev.clomie.octavo.feature.issue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.attribute.AttributeChoices
import dev.clomie.octavo.core.attribute.AttributeEditor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.item.ItemControlEditor
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostChanger
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditing
import dev.clomie.octavo.core.project.ItemProjectsEditor
import dev.clomie.octavo.core.project.ProjectTarget
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.task.readTogether
import dev.clomie.octavo.core.timeline.TimelineApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class IssueViewModel(
    ref: IssueRef,
    private val api: IssueApi,
    timelineApi: TimelineApi,
    choices: IssueChoiceApis,
    private val settings: JsonFile<DisplaySettings>,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(
            IssueUiState(
                ref,
                knownTitle = api.knownTitle(ref),
                timeline = IssueTimeline(settings.state.value.activityOrder),
            ),
        )
    val state: StateFlow<IssueUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { issue -> mutableState.update { it.copy(issue = issue) } }

    private val timeline =
        IssueTimelineReader(ref, timelineApi, tasks, settings.state.value.activityOrder) { timeline ->
            mutableState.update { it.copy(timeline = timeline) }
        }

    private val sources =
        SourceEditing(
            api.sources,
            tasks,
            reload = { read { readAgain() } },
            onOpen = { opened -> mutableState.update { it.copy(opened = opened) } },
            onSave = { body -> mutableState.update { it.copy(sentTo = body) } },
        )

    private val attributes =
        AttributeEditor(
            ref,
            choices.attributes,
            viewModelScope,
            changes,
            onFind = { find -> mutableState.update { it.copy(attributeChoices = find(it.attributeChoices)) } },
            edit = { issue, change -> issue.copy(attributes = change(issue.attributes)) },
            onSent = ::readEvents,
        )

    private val controls =
        ItemControlEditor(
            choices.controls,
            changes,
            edit = { issue, change -> issue.copy(controls = change(issue.controls)) },
            onSent = ::readEvents,
        )

    private val projects =
        ItemProjectsEditor(
            ref,
            choices.projects,
            viewModelScope,
            changes,
            onFind = { found -> mutableState.update { it.copy(projectChoices = found) } },
            edit = { issue, change -> issue.copy(projects = change(issue.projects)) },
            refresh = { refresh(byUser = false) },
        )

    private val relations = RelationEditor(choices.relations.links, changes, onSent = ::readEvents)

    private val remover =
        IssueRemover(choices.moves, tasks) { departure -> mutableState.update { it.copy(departure = departure) } }

    private val finder = IssueFinder(ref, choices, viewModelScope) { change -> mutableState.update(change) }

    private val posts =
        PostChanger(api.sources, find = { state.value.postOf(it) }) { id, change, send ->
            if (id == state.value.issue?.id) {
                changes.perform({ it.copy(body = change(it.body) ?: it.body) }, send = send)
            } else {
                timeline.changeComment(id, change, send)
            }
        }

    init {
        viewModelScope.launch {
            settings.state.collect { display ->
                // 途中の読み込みをやめるため、本文も読み直す
                if (timeline.arrange(display.activityOrder)) tasks.reload { read { readNew() } }
            }
        }
    }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに、変わった所を読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.issue == null) { read { if (byUser) restart() else readNew() } }

    /** 本文とコメントにある画像の、期限の切れた URL を取り直す */
    fun renewImages() = tasks.load(isShown = false) { read { readAgain() } }

    /** 本文と、コメントと出来事を並べて読む */
    private suspend fun read(readTimeline: suspend IssueTimelineReader.() -> Unit) =
        readTogether({ changes.reload() }, { timeline.readTimeline() })

    fun perform(action: IssueAction) {
        val issue = state.value.issue ?: return
        when (action) {
            is IssueAction.SetStatus -> setStatus(issue, action.status, action.original)
            is IssueAction.Find -> finder.find(action)
            is IssueAction.Read -> readTimeline(action)
            is IssueAction.ChangePost -> changePost(action)
            is IssueAction.Send -> send(issue, action.text)
            is IssueAction.ChangeProperty -> changeProperty(issue, action)
            is IssueAction.Relate -> relations.perform(issue, action)
            is IssueAction.Remove -> remover.perform(issue, action)
            is IssueAction.Edit -> sources.perform(action.action)
            IssueAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
        }
    }

    private fun changeProperty(
        issue: Issue,
        action: IssueAction.ChangeProperty,
    ) = when (action) {
        is IssueAction.Attribute -> attributes.perform(issue.id, action.action)
        is IssueAction.SetField -> setField(issue, action)
        is IssueAction.Project -> projects.perform(issue.id, action.action)
        is IssueAction.Control -> controls.perform(issue.id, action.action)
    }

    private fun setStatus(
        issue: Issue,
        status: IssueStatus,
        original: RelatedIssue?,
    ) {
        // GitHub は、Duplicate にした後で、元の Issue だけを変えることを受け付けない
        if (status == issue.status) return
        tasks.change {
            api.setStatus(issue, status, original)
            read { readNew() }
        }
    }

    private fun readTimeline(action: IssueAction.Read) =
        when (action) {
            is IssueAction.Arrange -> {
                tasks.runAlongside { settings.update { it.copy(activityOrder = action.order) } }
            }

            IssueAction.ReadMore -> {
                timeline.readMore()
            }
        }

    private fun changePost(action: IssueAction.ChangePost) =
        when (action) {
            is IssueAction.ToggleTask -> posts.toggleTask(action.post, action.index)
            is IssueAction.SetReaction -> posts.setReaction(action.subjectId, action.kind, action.isOn)
            is IssueAction.DeleteComment -> posts.delete(action.comment)
        }

    private fun setField(
        issue: Issue,
        action: IssueAction.SetField,
    ) = changes.perform({ it.copy(fields = it.fields.set(action.field, action.value)) }) {
        api.fields.set(issue.id, action.field, action.value)
        readEvents()
    }

    /** 送った変更で加わった出来事を見せる。読めなくても、次に画面を開いたときに読む */
    private fun readEvents() = tasks.readAlongside(onFailure = {}) { timeline.readNew() }

    private fun send(
        issue: Issue,
        text: String,
    ) {
        val body = text.trim()
        if (body.isEmpty()) return
        tasks.change {
            api.send(issue, body)
            // 読み直せなくても、送った文をもう一度送らせない
            mutableState.update { it.copy(sentTo = Recipient.Whole) }
            timeline.readNew(toEnd = true)
        }
    }
}

data class IssueUiState(
    val ref: IssueRef,
    val issue: Issue? = null,
    val timeline: IssueTimeline = IssueTimeline(),
    val progress: Progress = Progress(),
    /** 書き換えるために読んだ文。入力欄を閉じていれば null */
    val opened: OpenedSource? = null,
    /** 文を送り終えた相手。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val attributeChoices: AttributeChoices = AttributeChoices(),
    /** 入れる Project の候補 */
    val projectChoices: Choices<ProjectTarget> = Choices(),
    /** つなぐ Issue と、元の Issue の候補 */
    val issueChoices: Choices<RelatedIssue> = Choices(),
    /** つなぐ PR の候補 */
    val pullChoices: Choices<RelatedPull> = Choices(),
    /** Issue を移せるリポジトリ */
    val targetChoices: Choices<TransferTarget> = Choices(),
    /** Issue が今の場所から無くなったら、次に開くもの */
    val departure: Departure? = null,
    /** 一覧などで読んだ題名。読んでいなければ null */
    private val knownTitle: String? = null,
) {
    /** まだ分からなければ null */
    val title: String? get() = issue?.title ?: knownTitle

    /** まだ読んでいないため、一覧などで読んだ題名だけを見せる */
    internal val showsOnlyTitle: Boolean get() = issue == null && knownTitle != null

    val error: String? get() = progress.error ?: issue?.error

    /** 本文か、読んだコメント */
    internal fun postOf(id: String): Post? = issue?.let { timeline.comments + it.body }?.find { it.id == id }
}
