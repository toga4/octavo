package dev.clomie.octavo.feature.discussion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.listing.ArrangedList
import dev.clomie.octavo.core.listing.ArrangedReader
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostChanger
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditing
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.task.readTogether
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DiscussionViewModel(
    ref: DiscussionRef,
    private val api: DiscussionApi,
    peopleApi: PeopleApi,
    private val settings: JsonFile<DisplaySettings>,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(DiscussionUiState(ref, comments = ArrangedList(settings.state.value.activityOrder)))
    val state: StateFlow<DiscussionUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(ref) }) { loaded ->
            mutableState.update { it.copy(discussion = loaded) }
        }

    private val comments =
        ArrangedReader(
            tasks,
            settings.state.value.activityOrder,
            key = DiscussionComment::id,
            load = { order, after -> api.comments(ref, order, after) },
        ) { comments -> mutableState.update { it.copy(comments = comments) } }

    private val posts =
        PostChanger(api.sources, find = { state.value.postOf(it) }) { id, change, send ->
            if (id == state.value.discussion?.id) {
                changes.perform({ it.copy(body = change(it.body)) }, send = send)
            } else {
                comments.change({ it.changePost(id, change) }, send)
            }
        }

    private val sources =
        SourceEditing(
            api.sources,
            tasks,
            reload = { readTogether({ changes.reload() }, { comments.readAgain() }) },
            onOpen = { opened -> mutableState.update { it.copy(opened = opened) } },
            onSave = { body -> mutableState.update { it.copy(sentTo = body) } },
        )

    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> mutableState.update { it.copy(people = people) } }

    init {
        viewModelScope.launch {
            settings.state.collect { display ->
                // 途中の読み込みをやめるため、本文も読み直す
                if (comments.arrange(display.activityOrder)) {
                    tasks.reload { readTogether({ changes.reload() }, { comments.readNew() }) }
                }
            }
        }
    }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに、変わった所を読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.discussion == null) {
            readTogether({ changes.reload() }, { if (byUser) comments.restart() else comments.readNew() })
        }

    /** 本文とコメントにある画像の、期限の切れた URL を取り直す */
    fun renewImages() = tasks.load(isShown = false) { readTogether({ changes.reload() }, { comments.readAgain() }) }

    fun perform(action: DiscussionAction) {
        when (action) {
            is DiscussionAction.ToggleTask -> posts.toggleTask(action.post, action.index)
            is DiscussionAction.SetReaction -> posts.setReaction(action.subjectId, action.kind, action.isOn)
            is DiscussionAction.Arrange -> arrange(action.order)
            DiscussionAction.ReadMore -> comments.readMore()
            is DiscussionAction.Send -> send(action.to, action.text)
            is DiscussionAction.FindPeople -> finder.find(action.word)
            is DiscussionAction.Edit -> sources.perform(action.action)
            DiscussionAction.DraftCleared -> mutableState.update { it.copy(sentTo = null) }
        }
    }

    private fun arrange(order: ActivityOrder) =
        tasks.runAlongside { settings.update { it.copy(activityOrder = order) } }

    private fun send(
        to: Recipient.NewPost,
        text: String,
    ) {
        val discussion = state.value.discussion ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        val replyTo = (to as? Recipient.Thread)?.id
        tasks.change {
            api.send(discussion, replyTo, body)
            // 読み直せなくても、送った文をもう一度送らせない
            mutableState.update { it.copy(sentTo = to) }
            readTogether(
                { changes.reload() },
                // 返事は、見せているコメントの中に増える
                { if (replyTo == null) comments.readNew(toEnd = true) else comments.readAgain() },
            )
        }
    }
}

data class DiscussionUiState(
    val ref: DiscussionRef,
    val discussion: Discussion? = null,
    val comments: ArrangedList<DiscussionComment>,
    val progress: Progress = Progress(),
    /** 書き換えるために読んだ文。入力欄を閉じていれば null */
    val opened: OpenedSource? = null,
    /** 文を送り終えた相手。書きかけの文を空にするまで残す */
    val sentTo: Recipient? = null,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
) {
    val error: String? get() = progress.error ?: discussion?.error

    /** 読んだ所までの、コメントと返事 */
    internal val rows: List<CommentRow> =
        comments.list
            ?.items
            .orEmpty()
            .flatMap { it.rows() }

    /** いちばん新しいコメント。そこまで読んでいなければ null */
    internal val newestComment: DiscussionComment?
        get() {
            val list = comments.list ?: return null
            return when {
                comments.order == ActivityOrder.NewestFirst -> list.items.firstOrNull()
                list.nextPage == null -> list.items.lastOrNull()
                else -> null
            }
        }

    /** 本文か、読んだコメント */
    internal fun postOf(id: String): Post? =
        if (id == discussion?.id) discussion.body else rows.find { it.comment.id == id }?.comment?.post

    /** [to] へ書く返事の相手。コメントと、そこに付いた返事のうち、いちばん後の文 */
    internal fun postToReply(to: Recipient?): Post? {
        val id = (to as? Recipient.Thread)?.id ?: return null
        return rows.lastOrNull { it.threadId == id }?.comment?.post
    }
}

/** 一覧に並べる、コメントか返事 */
internal data class CommentRow(
    val comment: DiscussionComment,
    /** 返事を書くときに指す、元のコメントの ID */
    val threadId: String,
    val isReply: Boolean,
    /** 元のコメントから続く返事の、いちばん下 */
    val isLast: Boolean,
)

private fun DiscussionComment.rows(): List<CommentRow> =
    listOf(CommentRow(this, id, isReply = false, isLast = replies.isEmpty())) +
        replies.map { CommentRow(it, id, isReply = true, isLast = it.id == replies.last().id) }

/** 自分か、付いている返事のうち、[id] の文を変える */
private fun DiscussionComment.changePost(
    id: String,
    change: (Post) -> Post,
): DiscussionComment =
    if (this.id == id) copy(post = post?.let(change)) else copy(replies = replies.map { it.changePost(id, change) })
