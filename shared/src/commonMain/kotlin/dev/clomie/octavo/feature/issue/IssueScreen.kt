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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TitleBar
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostEditor
import dev.clomie.octavo.core.post.PostItem
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.post.SourceEditor
import dev.clomie.octavo.core.post.WriteBar
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.reaction.ReactionRow
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun IssueRoute(
    viewModel: IssueViewModel,
    onBack: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    IssueScreen(
        state = state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onPerform = viewModel::perform,
        onBack = onBack,
        onOpen = onOpen,
        onOpenInBrowser = onOpenInBrowser,
        actions = actions,
        modifier = modifier,
    )
}

@Composable
fun IssueScreen(
    state: IssueUiState,
    onRefresh: () -> Unit,
    onPerform: (IssueAction) -> Unit,
    onBack: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val issue = state.issue
    val list = rememberLazyListState()
    val writing = rememberWriting(state.opened, state.sentTo, onFinish = { onPerform(IssueAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    val onEdit = { body: EditableBody -> onPerform(IssueAction.Edit(SourceAction.Open(body))) }
    val onSent = rememberScrollToNewComment(list, issue?.comments?.size ?: 0)
    // 入力欄を広げている間は、本文を隠す。見ていた位置は list に残る
    val showsIssue = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsIssue) {
            TitleBar(state.ref, onBack, issue?.body?.editableBody?.let { { onEdit(it) } }, onOpenInBrowser)
        }
        state.error?.let { ErrorRow(it, onRefresh) }
        if (showsIssue) {
            RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
                LazyColumn(
                    state = list,
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (issue != null) {
                        item {
                            Heading(issue, state, onPerform, onOpen, actions, now)
                        }
                        if (issue.subIssues.isNotEmpty()) {
                            item { SubIssues(issue, onOpen, Modifier.padding(top = 9.dp)) }
                        }
                        items(issue.comments, key = { it.reactions.subjectId }) {
                            Comment(it, onPerform, onEdit, actions, now)
                        }
                    }
                }
            }
        }
        if (issue != null || writing.to != null) Editor(state, writing, editorSize, onSent, onPerform, actions)
    }
}

/** 画面の下の、新しいコメントを書き始めるボタンか、開いている入力欄 */
@Composable
private fun Editor(
    state: IssueUiState,
    writing: Writing,
    size: EditorSize?,
    onSend: () -> Unit,
    onPerform: (IssueAction) -> Unit,
    actions: MarkdownActions,
) {
    val to = writing.to
    if (to == null || size == null) {
        WriteBar(onClick = { writing.start(Recipient.Whole) })
        return
    }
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

/** 返した関数を送るときに呼ぶと、送ったコメントが [count] 件の一覧に加わった後に、[list] をその位置まで送る */
@Composable
private fun rememberScrollToNewComment(
    list: LazyListState,
    count: Int,
): () -> Unit {
    var countBefore by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(list, count) {
        val before = countBefore
        if (before == null || count <= before) return@LaunchedEffect
        countBefore = null
        list.animateScrollToItem(list.layoutInfo.totalItemsCount - 1)
    }
    return { countBefore = count }
}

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
    Column {
        Text(issue.title, style = OctavoTheme.type.title)
        IdentityLine(body.author, body.createdAt, now) {
            IssueStatusBadge(issue, state.progress.isChanging, onChange = { onPerform(IssueAction.SetStatus(it)) })
        }
        IssueFacts(issue, state, onPerform, onOpen, Modifier.padding(top = 2.dp))
        MarkdownView(
            body.body,
            actions,
            Modifier.padding(top = 10.dp, bottom = 14.dp),
            onToggleTask =
                if (body.editableBody == null) null else ({ onPerform(IssueAction.ToggleTask(body, it)) }),
        )
        ReactionRow(
            body.reactions,
            onSet = { kind, isOn -> onPerform(IssueAction.SetReaction(body.reactions.subjectId, kind, isOn)) },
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
    Column(Modifier.padding(top = 4.dp)) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        PostItem(
            post,
            onToggleTask = { onPerform(IssueAction.ToggleTask(post, it)) },
            onSetReaction = { kind, isOn ->
                onPerform(IssueAction.SetReaction(post.reactions.subjectId, kind, isOn))
            },
            onEdit,
            actions,
            now,
            Modifier.padding(top = 9.dp),
        )
    }
}
