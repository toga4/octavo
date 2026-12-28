package dev.clomie.octavo.feature.discussion

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.AnchorTarget
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.anchor.rememberSeekingIn
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.design.MoreMenu
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TitleBar
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.findMoverSpaceAtEdge
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownSearch
import dev.clomie.octavo.core.markdown.SearchedList
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.CommentField
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.WritingEditor
import dev.clomie.octavo.core.post.rememberArrival
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.settings.ActivityOrder
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun DiscussionRoute(
    viewModel: DiscussionViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenLabel: (Label) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
    anchor: AnchorState = rememberAnchorState(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(state.isGone) { if (state.isGone) currentOnBack() }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = viewModel::renewImages, markdownRenderers)
        }
    DiscussionScreen(
        state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        viewModel::perform,
        onBack,
        onOpenRepository,
        onOpenLabel,
        onShare,
        actions,
        modifier,
        anchor,
    )
}

/** 1 つの Discussion の、本文・答え・コメントと返事 */
@Composable
fun DiscussionScreen(
    state: DiscussionUiState,
    onRefresh: () -> Unit,
    onPerform: (DiscussionAction) -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenLabel: (Label) -> Unit,
    onShare: (SharedLink) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    anchor: AnchorState = rememberAnchorState(),
    now: Instant = Clock.System.now(),
) {
    val list = rememberLazyListState()
    val writing = rememberWriting(state.opened, state.sentTo, onFinish = { onPerform(DiscussionAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    val onSend =
        rememberArrival(state.newestComment?.id) {
            val isTop = state.comments.order == ActivityOrder.NewestFirst
            list.animateScrollToItem(if (isTop) COMMENTS_HEADER else list.layoutInfo.totalItemsCount - 1)
        }
    val isSeeking = anchor.rememberSeekingIn(state, list, onPerform)
    // 続きを読む印も、題名に重ならないように下に置く
    val showsOnlyTitle = state.showsOnlyTitle || (state.discussion != null && isSeeking)
    val search = rememberDiscussionSearch(state, SearchedList(list, state::indexOf), actions)
    // コメントを書いている間は検索欄と右下のボタンを隠し、書き終えたら同じ所から探し続ける
    val isFinding = search.isOpen && writing.to == null
    // 入力欄を広げている間は、本文を隠す。見ていた位置は list に残る
    val showsDiscussion = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsDiscussion) DiscussionBar(state, search, isFinding, onBack, onOpenRepository, onShare, onPerform)
        state.error?.let { ErrorRow(it, onRefresh) }
        if (showsDiscussion) {
            RefreshBox(
                state.progress.isLoading && !showsOnlyTitle,
                onRefresh,
                Modifier.weight(1f),
            ) {
                DiscussionList(
                    state,
                    list,
                    anchor,
                    isSeeking,
                    bottom = if (isFinding) findMoverSpaceAtEdge() else 12.dp,
                    onPerform,
                    onOpenLabel,
                    onReply = { writing.start(Recipient.Thread(it)) },
                    search.actions,
                    plainActions = actions,
                    now,
                )
                if (isFinding) FindMover(search.control)
            }
        }
        if (editorSize != null) {
            Editor(state, writing, editorSize, onSend, onPerform, actions)
        } else if (state.discussion != null && !isFinding) {
            CommentField(onClick = { writing.start(Recipient.Whole) })
        }
    }
}

/** リンクが指す文を、コメントを最後まで読みながら探して見せる。探している間は true を返す */
@Composable
private fun AnchorState.rememberSeekingIn(
    state: DiscussionUiState,
    list: LazyListState,
    onPerform: (DiscussionAction) -> Unit,
): Boolean =
    rememberSeekingIn(
        state.comments.list,
        list,
        target = sought?.takeIf { state.discussion != null }?.let(state::targetOf),
        hasFailed = state.progress.error != null,
        onReadMore = { onPerform(DiscussionAction.ReadMore) },
        isResolving = state.discussion == null,
    )

/** 開いている入力欄。新しいコメントを送るときに [onSend] も呼ぶ */
@Composable
private fun Editor(
    state: DiscussionUiState,
    writing: Writing,
    size: EditorSize,
    onSend: () -> Unit,
    onPerform: (DiscussionAction) -> Unit,
    actions: MarkdownActions,
) = WritingEditor(
    writing,
    size,
    canSend = !state.progress.isChanging,
    replyTo = state.postToReply(writing.to),
    state.opened,
    state.people,
    onFindPeople = { onPerform(DiscussionAction.FindPeople(it)) },
    onSend = { to, text ->
        // 返事は、見ている所に増える
        if (to == Recipient.Whole) onSend()
        onPerform(DiscussionAction.Send(to, text))
    },
    onEdit = { onPerform(DiscussionAction.Edit(it)) },
    actions,
)

/** 本文とコメントの中の検索 */
@Composable
private fun rememberDiscussionSearch(
    state: DiscussionUiState,
    list: SearchedList,
    actions: MarkdownActions,
): MarkdownSearch {
    val body = state.discussion?.let { FindableItem(DISCUSSION, listOf(it.body.body)) }
    val comments = state.rows.mapNotNull { row -> row.comment.post?.let { FindableItem(it.id, listOf(it.body)) } }
    return rememberMarkdownSearch(
        listOfNotNull(body) + comments,
        "Find in discussion",
        actions,
        list,
        hasMore = state.comments.list?.nextPage != null,
    )
}

/** 一覧の中での、本文かコメント [key] の番号。無ければ負 */
private fun DiscussionUiState.indexOf(key: Any): Int {
    if (key == DISCUSSION) return 0
    val index = rows.indexOfFirst { it.comment.id == key }
    return if (index < 0) -1 else COMMENTS_HEADER + 1 + index
}

/** 一覧の中での、[anchor] が指すコメントか返事。無ければ null */
private fun DiscussionUiState.targetOf(anchor: ItemAnchor): AnchorTarget? {
    val id = rows.find { it.comment.post?.anchor == anchor.name }?.comment?.id ?: return null
    return AnchorTarget(indexOf(id), id)
}

/** 場所と、Discussion の全体でできる操作。本文の中を探している間は、検索欄に替える */
@Composable
private fun DiscussionBar(
    state: DiscussionUiState,
    search: MarkdownSearch,
    isFinding: Boolean,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onShare: (SharedLink) -> Unit,
    onPerform: (DiscussionAction) -> Unit,
) {
    if (isFinding) return FindBar(search.control)
    val discussion = state.discussion
    TitleBar(
        state.ref,
        state.title,
        onBack,
        onEdit =
            discussion?.body?.editableBody?.let { body ->
                { onPerform(DiscussionAction.Edit(SourceAction.Open(body))) }
            },
        onOpenRepository,
        onShare,
        more = {
            if (discussion?.permissions?.canDelete == true) {
                MoreMenu(listOf(deleteItem(state.progress.isChanging, onPerform)))
            }
        },
    ) { if (discussion != null) FindButton(search.control) }
}

private fun deleteItem(
    isChanging: Boolean,
    onPerform: (DiscussionAction) -> Unit,
) = MoreItem("Delete discussion", Glyph.Trash, isDangerous = true) { isOpen, onClose ->
    ConfirmMenu(
        isOpen,
        "The discussion and all of its comments will be gone for good.",
        "Delete discussion",
        Glyph.Trash,
        onClose,
        onConfirm = { onPerform(DiscussionAction.Delete) },
        isDangerous = true,
        enabled = !isChanging,
    )
}
