package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TitleBar
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.CommentsHeader
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostEditor
import dev.clomie.octavo.core.post.PostItem
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.SourceEditor
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberArrival
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.reaction.ReactionRow
import dev.clomie.octavo.core.timeline.RelatedCode
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineRows
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.core.timeline.TimelineViewModel
import dev.clomie.octavo.core.timeline.rowsWith
import dev.clomie.octavo.core.timeline.timelineItems
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun IssueRoute(
    viewModel: IssueViewModel,
    timelineViewModel: TimelineViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onOpenCode: (RelatedCode) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val timeline by timelineViewModel.state.collectAsStateWithLifecycle()
    val refresh = { byUser: Boolean ->
        viewModel.refresh(byUser)
        timelineViewModel.refresh(byUser)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh(false) }
    LaunchedEffect(timelineViewModel, state.changeCount) {
        if (state.changeCount > 0) timelineViewModel.reload()
    }
    val actions =
        remember(viewModel, timelineViewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { refresh(false) }, markdownRenderers)
        }
    IssueScreen(
        state = state,
        timeline = timeline,
        timelineActions = TimelineActions(onRetry = { refresh(true) }, onOpen, onOpenCode),
        onRefresh = {
            actions.retry()
            refresh(true)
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
    timeline: TimelineUiState,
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
    val list = rememberLazyListState()
    var tab by rememberSaveable { mutableStateOf(IssueTab.All) }
    val writing = rememberWriting(state.opened, state.sentTo, onFinish = { onPerform(IssueAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    val onEdit = { body: EditableBody -> onPerform(IssueAction.Edit(SourceAction.Open(body))) }
    // 新しいコメントは、いちばん上に来る
    val onSend =
        rememberArrival(issue?.comments?.size ?: 0) { list.animateScrollToItem(issue?.commentsHeader ?: 0) }
    // 入力欄を広げている間は、本文を隠す。見ていた位置は list に残る
    val showsIssue = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsIssue) {
            val edit = issue?.body?.editableBody?.let { { onEdit(it) } }
            TitleBar(state.ref, issue?.title, onBack, edit, onOpenRepository, onShare)
        }
        state.error?.let { ErrorRow(it, onRefresh) }
        if (showsIssue) {
            RefreshBox(state.progress.isLoading || timeline.progress.isLoading, onRefresh, Modifier.weight(1f)) {
                LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(bottom = 12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (issue != null) {
                        item {
                            Heading(issue, state, onPerform, onOpen, actions, now)
                        }
                        if (issue.subIssues.isNotEmpty()) {
                            item { SubIssues(issue, onOpen, Modifier.padding(start = 14.dp, top = 9.dp, end = 14.dp)) }
                        }
                        stickyHeader(key = "comments") {
                            CommentsHeader(onWrite = { writing.start(Recipient.Whole) }) {
                                IssueTabs(issue, tab) {
                                    tab = it
                                    list.keepTop(issue)
                                }
                            }
                        }
                        val comment: @Composable (Post) -> Unit = { Comment(it, onPerform, onEdit, actions, now) }
                        if (tab == IssueTab.All) {
                            timelineItems(timeline.rowsWith(issue), state.ref, now, timelineActions, comment)
                        } else {
                            items(issue.comments, key = { it.reactions.subjectId }) { comment(it) }
                        }
                    }
                }
            }
        }
        if (editorSize != null) Editor(state, writing, editorSize, onSend, onPerform, actions)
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

private fun TimelineUiState.rowsWith(issue: Issue): TimelineRows<Post> =
    rowsWith(issue.comments, idOf = { it.reactions.subjectId }, startOf = { it.createdAt })

/** コメントの途中まで送っていれば、切り替えた一覧の先頭を見せる */
private fun LazyListState.keepTop(issue: Issue) {
    if (firstVisibleItemIndex >= issue.commentsHeader) requestScrollToItem(issue.commentsHeader)
}

/** 一覧の中での、コメントの見出しの番号 */
private val Issue.commentsHeader: Int get() = if (subIssues.isEmpty()) 1 else 2

/** 本文の下に見せるもの。[All] は、コメントのほかに、ラベルの付け外しなどの出来事も含む */
private enum class IssueTab { All, Comments }

@Composable
private fun IssueTabs(
    issue: Issue,
    selected: IssueTab,
    onSelect: (IssueTab) -> Unit,
) = TabStrip(
    tabs =
        listOf(
            TabItem(IssueTab.All, "すべて", count = null),
            TabItem(IssueTab.Comments, "コメント", issue.comments.size, Glyph.Talk, OctavoTheme.colors.subtle),
        ),
    selected = selected,
    onSelect = onSelect,
)

/** 題名から、本文のリアクションまで */
@Composable
private fun Heading(
    issue: Issue,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
    onOpen: (ItemRef) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val body = issue.body
    Column(Modifier.padding(bottom = 9.dp)) {
        Column(Modifier.padding(horizontal = 14.dp)) {
            Text(issue.title, style = OctavoTheme.type.title)
            StatusLine(issue, state, now, onPerform)
        }
        IssueFacts(issue, state, onPerform, onOpen)
        MarkdownView(
            body.body,
            actions,
            Modifier.padding(start = 14.dp, top = 10.dp, end = 14.dp, bottom = 14.dp),
            onToggleTask =
                if (body.editableBody == null) null else ({ onPerform(IssueAction.ToggleTask(body, it)) }),
        )
        ReactionRow(
            body.reactions,
            onSet = { kind, isOn -> onPerform(IssueAction.SetReaction(body.reactions.subjectId, kind, isOn)) },
            Modifier.padding(horizontal = 14.dp),
        )
    }
}

@Composable
private fun Comment(
    post: Post,
    onPerform: (IssueAction) -> Unit,
    onEdit: (EditableBody) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    Column {
        PostItem(
            post,
            onToggleTask = { onPerform(IssueAction.ToggleTask(post, it)) },
            onSetReaction = { kind, isOn ->
                onPerform(IssueAction.SetReaction(post.reactions.subjectId, kind, isOn))
            },
            onEdit,
            actions,
            now,
            Modifier.padding(start = 14.dp, top = 7.dp, end = 14.dp, bottom = 4.dp),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}
