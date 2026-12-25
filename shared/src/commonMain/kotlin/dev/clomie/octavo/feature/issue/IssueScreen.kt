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
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostEditor
import dev.clomie.octavo.core.post.PostItem
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.WriteBar
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.reaction.ReactionRow
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun IssueRoute(
    viewModel: IssueViewModel,
    onBack: () -> Unit,
    onOpenIssue: (IssueRef) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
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
        onOpenIssue = onOpenIssue,
        onOpenPull = onOpenPull,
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
    onOpenIssue: (IssueRef) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val issue = state.issue
    val list = rememberLazyListState()
    val writing = rememberWriting(state.sentTo, onFinish = { onPerform(IssueAction.DraftCleared) })
    val editorSize = if (writing.to == null) null else rememberEditorSize()
    val onSent = rememberScrollToNewComment(list, issue?.comments?.size ?: 0)
    // 入力欄を広げている間は、本文を隠す。見ていた位置は list に残る
    val showsIssue = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsIssue) TitleBar(state.ref, onBack, onOpenInBrowser)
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
                            Heading(issue, state.progress.isChanging, onPerform, onOpenIssue, onOpenPull, actions, now)
                        }
                        if (issue.subIssues.isNotEmpty()) {
                            item { SubIssues(issue, onOpenIssue, Modifier.padding(top = 9.dp)) }
                        }
                        items(issue.comments, key = { it.reactions.subjectId }) { Comment(it, onPerform, actions, now) }
                    }
                }
            }
        }
        if (editorSize != null) {
            writing.Draft(Recipient.Whole) {
                PostEditor(
                    replyTo = null,
                    size = editorSize,
                    canSend = !state.progress.isChanging,
                    onSend = {
                        onSent()
                        onPerform(IssueAction.Send(it))
                    },
                    onClose = writing::stop,
                    people = state.people,
                    onFindPeople = { onPerform(IssueAction.FindPeople(it)) },
                    actions = actions,
                )
            }
        } else if (issue != null) {
            WriteBar(onClick = { writing.start(Recipient.Whole) })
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
    isChanging: Boolean,
    onPerform: (IssueAction) -> Unit,
    onOpenIssue: (IssueRef) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val body = issue.body
    Column {
        Text(issue.title, style = OctavoTheme.type.title)
        IdentityLine(body.author, body.createdAt, now) {
            IssueStatusBadge(issue, isChanging, onChange = { onPerform(IssueAction.SetStatus(it)) })
        }
        IssueFacts(issue, onOpenIssue, onOpenPull, Modifier.padding(top = 2.dp))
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
            actions,
            now,
            Modifier.padding(top = 9.dp),
        )
    }
}
