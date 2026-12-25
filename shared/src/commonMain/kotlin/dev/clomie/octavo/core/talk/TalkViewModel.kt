package dev.clomie.octavo.core.talk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditing
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * PR に書いてある文の、読み書き。
 *
 * 概要と差分の画面が、それぞれの ViewModel と並べて使う。
 */
class TalkViewModel(
    private val ref: PullRequestRef,
    private val api: TalkApi,
    peopleApi: PeopleApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TalkUiState(ref))
    val state: StateFlow<TalkUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.show(progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { loaded -> mutableState.update { it.show(loaded) } }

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

    /** [byUser] が false のときは、表示中の会話を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.talks == null) {
            changes.reload()
        }

    fun perform(action: TalkAction) {
        when (action) {
            is TalkAction.ToggleTask -> toggleTask(action.post, action.index)
            is TalkAction.SetResolved -> setResolved(action.id, action.isResolved)
            is TalkAction.SetReaction -> setReaction(action.subjectId, action.kind, action.isOn)
            is TalkAction.Send -> send(action.to, action.text)
            is TalkAction.FindPeople -> finder.find(action.word)
            is TalkAction.Edit -> sources.perform(action.action)
            TalkAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
        }
    }

    private fun toggleTask(
        post: Post,
        index: Int,
    ) {
        val target = post.editableBody ?: return
        // 画面が描き直す前に続けて押すと、[post] は前に押す前の内容のままになる
        val shown = state.value.tasksOf(target) ?: return
        change(
            { talks ->
                talks.changePosts {
                    if (it.editableBody == target) it.copy(body = it.body.toggleTask(shown, index)) else it
                }
            },
        ) { api.toggleTask(target, shown, index) }
    }

    private fun setResolved(
        id: String,
        isResolved: Boolean,
    ) = change({ talks -> talks.map { if (it.id == id) it.copy(isResolved = isResolved) else it } }) {
        api.setResolved(id, isResolved)
    }

    private fun setReaction(
        subjectId: String,
        kind: ReactionKind,
        isOn: Boolean,
    ) = change(
        { talks ->
            talks.changePosts {
                if (it.reactions.subjectId == subjectId) it.copy(reactions = it.reactions.set(kind, isOn)) else it
            }
        },
    ) { api.setReaction(subjectId, kind, isOn) }

    /** GitHub の応答を待たずに、会話を [transform] で変えて見せる */
    private fun change(
        transform: (List<Talk>) -> List<Talk>,
        send: suspend () -> Unit,
    ) = changes.perform({ it.copy(talks = transform(it.talks)) }, send = send)

    private fun send(
        to: Recipient.NewPost,
        text: String,
    ) {
        val body = text.trim()
        if (body.isEmpty()) return
        tasks.change {
            api.send(ref, to, body)
            // 読み直せなくても、送った文をもう一度送らせない
            mutableState.update { it.copy(sentTo = to) }
            changes.reload()
        }
    }
}

data class TalkUiState(
    val ref: PullRequestRef,
    val talks: List<Talk>? = null,
    /** [talks] を読んだときの、PR の最新のコミット。まだ読んでいなければ空 */
    val headCommit: String = "",
    /** 読んだ会話の場所。同じ会話でも、最新のコミットが変わると行番号が変わるため、コミットと会話の ID ごとに残す */
    private val positions: Map<String, Map<String, DiffPosition>> = emptyMap(),
    val progress: Progress = Progress(),
    /** 終わった変更の数。会話の変更は PR の概要にもかかわるため、増えたら概要を読み直す */
    val changeCount: Int = 0,
    /** 書き換えるために読んだ文。入力欄を閉じていれば null */
    val opened: OpenedSource? = null,
    /** 文を送り終えた相手。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
) {
    /** 続けて変わる途中の状態は画面に届かないことがあるため、変更が終わったことを、数でも残す */
    internal fun show(progress: Progress): TalkUiState {
        val isFinished = this.progress.isChanging && !progress.isChanging
        return copy(progress = progress, changeCount = if (isFinished) changeCount + 1 else changeCount)
    }

    internal fun show(loaded: TalkList): TalkUiState {
        val found = loaded.talks.mapNotNull { talk -> talk.place?.let { talk.id to it.position } }.toMap()
        return copy(
            talks = loaded.talks,
            headCommit = loaded.headCommit,
            positions = positions + (loaded.headCommit to found),
        )
    }

    /**
     * 会話を、[commit] を先端とする差分の行に合わせて返す。
     *
     * GitHub は、最新の差分での行番号だけを返す。
     * それより古い差分では、そのときに読んだ行番号を使い、読んでいない会話は、ファイルだけを指すようにする。
     */
    fun talksAt(commit: String): List<Talk>? {
        if (commit == headCommit) return talks
        val known = positions[commit].orEmpty()
        return talks?.map { talk ->
            val place = talk.place ?: return@map talk
            talk.copy(place = place.copy(position = known[talk.id] ?: place.position.copy(line = null)))
        }
    }

    val unresolved: List<Talk>? get() = talks?.filter { it.isUnresolved }

    internal fun tasksOf(target: EditableBody): List<MarkdownTask>? =
        talks
            ?.flatMap { it.posts }
            ?.find { it.editableBody == target }
            ?.body
            ?.tasks()
}

private fun List<Talk>.changePosts(change: (Post) -> Post): List<Talk> = map { it.copy(posts = it.posts.map(change)) }
