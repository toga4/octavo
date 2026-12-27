package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.findMoverSpaceAtEdge
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.CommentField
import dev.clomie.octavo.core.post.PostEditor
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.SourceEditor
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberArrival
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.timeline.RelatedCode
import dev.clomie.octavo.core.timeline.TimelineActions
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun IssueRoute(
    viewModel: IssueViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    /** Issue が今の場所から無くなった。移した先があれば、代わりに開く */
    onLeave: (destination: IssueRef?) -> Unit,
    onOpenLabel: (Label) -> Unit,
    onOpenCode: (RelatedCode) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val currentOnLeave by rememberUpdatedState(onLeave)
    LaunchedEffect(state.departure) { state.departure?.let { currentOnLeave(it.destination) } }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = viewModel::renewImages, markdownRenderers)
        }
    IssueScreen(
        state = state,
        timelineActions =
            TimelineActions(
                onRetry = { viewModel.refresh(byUser = true) },
                onArrange = { viewModel.perform(IssueAction.Arrange(it)) },
                onOpen,
                onOpenLabel,
                onOpenCode,
            ),
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onPerform = viewModel::perform,
        onBack = onBack,
        onOpenRepository = onOpenRepository,
        onOpen = onOpen,
        onShare = onShare,
        actions = actions,
        modifier = modifier,
    )
}

@Composable
fun IssueScreen(
    state: IssueUiState,
    timelineActions: TimelineActions,
    onRefresh: () -> Unit,
    onPerform: (IssueAction) -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onShare: (SharedLink) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val issue = state.issue
    val timeline = state.timeline
    val list = rememberLazyListState()
    var showsComments by rememberSaveable { mutableStateOf(false) }
    val writing = rememberWriting(state.opened, state.sentTo, onFinish = { onPerform(IssueAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    val onEdit = { body: EditableBody -> onPerform(IssueAction.Edit(SourceAction.Open(body))) }
    val onSend =
        rememberArrival(timeline.newestComment?.id) {
            val isTop = timeline.order == ActivityOrder.NewestFirst
            list.animateScrollToItem(if (isTop) issue?.commentsHeader ?: 0 else list.layoutInfo.totalItemsCount - 1)
        }
    val rows = remember(timeline) { timeline.rows() }
    val search = rememberIssueSearch(state, list, rows, showsComments, actions)
    // コメントを書いている間は検索欄と右下のボタンを隠し、書き終えたら同じ所から探し続ける
    val isFinding = search.isOpen && writing.to == null
    // 入力欄を広げている間は、本文を隠す。見ていた位置は list に残る
    val showsIssue = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsIssue) {
            val edit = issue?.body?.editableBody?.let { { onEdit(it) } }
            IssueBar(state, search, isFinding, onBack, edit, onOpenRepository, onShare, onPerform)
        }
        state.error?.let { ErrorRow(it, onRefresh) }
        if (showsIssue) {
            RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
                IssueList(
                    state,
                    list,
                    rows,
                    bottom = if (isFinding) findMoverSpaceAtEdge() else 12.dp,
                    showsComments,
                    onToggleComments = { showsComments = !showsComments },
                    timelineActions,
                    onEdit,
                    onOpen,
                    onPerform,
                    search.actions,
                    now,
                )
                if (isFinding) FindMover(search.control)
            }
        }
        if (editorSize != null) {
            Editor(state, writing, editorSize, onSend, onPerform, actions)
        } else if (issue != null && !isFinding) {
            CommentField(onClick = { writing.start(Recipient.Whole) })
        }
    }
}

/** 開いている入力欄 */
@Composable
private fun Editor(
    state: IssueUiState,
    writing: Writing,
    size: EditorSize,
    onSend: () -> Unit,
    onPerform: (IssueAction) -> Unit,
    actions: MarkdownActions,
) {
    val to = writing.to ?: return
    val canSend = !state.progress.isChanging
    val onFindPeople = { word: String -> onPerform(IssueAction.FindPeople(word)) }
    writing.Draft(to) {
        when (to) {
            is Recipient.NewPost -> {
                PostEditor(
                    replyTo = null,
                    size = size,
                    canSend = canSend,
                    onSend = {
                        onSend()
                        onPerform(IssueAction.Send(it))
                    },
                    onClose = writing::stop,
                    people = state.people,
                    onFindPeople = onFindPeople,
                    actions = actions,
                )
            }

            is Recipient.Source -> {
                SourceEditor(
                    body = to.body,
                    opened = state.opened,
                    writing = writing,
                    size = size,
                    canSave = canSend,
                    onPerform = { onPerform(IssueAction.Edit(it)) },
                    people = state.people,
                    onFindPeople = onFindPeople,
                )
            }
        }
    }
}
