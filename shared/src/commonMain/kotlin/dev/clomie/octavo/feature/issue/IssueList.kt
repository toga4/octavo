package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.markAnchor
import dev.clomie.octavo.core.design.KnownTitle
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ScreenTitle
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.post.ActivityBar
import dev.clomie.octavo.core.post.CommentsFilter
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostItem
import dev.clomie.octavo.core.reaction.ReactionRow
import dev.clomie.octavo.core.timeline.ActivityRow
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineRows
import dev.clomie.octavo.core.timeline.arranged
import dev.clomie.octavo.core.timeline.joined
import dev.clomie.octavo.core.timeline.timelineItems
import kotlin.time.Instant

/** 題名から本文までの下に、コメントと出来事を続けて並べる */
@Composable
internal fun IssueList(
    state: IssueUiState,
    listing: IssueListing,
    anchor: AnchorState,
    /** 下の端に空ける高さ */
    bottom: Dp,
    timelineActions: TimelineActions,
    onEdit: (EditableBody) -> Unit,
    onOpen: (ItemRef) -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onPerform: (IssueAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val timeline = state.timeline
    val list = listing.lazy
    LazyColumn(state = list, contentPadding = PaddingValues(bottom = bottom), modifier = Modifier.fillMaxSize()) {
        val issue = state.issue.takeUnless { listing.isSeeking }
        item(key = ISSUE) {
            if (issue == null) {
                KnownTitle(state.title, listing.isSeeking || state.progress.isLoading)
            } else {
                Heading(issue, state, onPerform, onOpen, onOpenArtifact, timelineActions.onOpenLabel, actions, now)
            }
        }
        if (issue == null) return@LazyColumn
        if (issue.subIssues.isNotEmpty()) {
            item {
                SubIssues(
                    issue,
                    onOpen,
                    onMove = { child, to -> onPerform(IssueAction.MoveSubIssue(child, to)) },
                    Modifier.padding(start = ScreenEdge, top = 9.dp, end = ScreenEdge),
                )
            }
        }
        stickyHeader(key = "comments") {
            Column {
                HorizontalDivider(color = OctavoTheme.colors.line)
                ActivityBar(
                    timeline.order,
                    onArrange = { order ->
                        timelineActions.onArrange(order)
                        list.keepTop(issue)
                    },
                ) {
                    CommentsFilter(timeline.commentCount, listing.showsComments) {
                        listing.onToggleComments()
                        list.keepTop(issue)
                    }
                }
            }
        }
        val comment: @Composable (Post) -> Unit = { Comment(it, onPerform, onEdit, actions, anchor, now) }
        if (listing.showsComments) {
            items(timeline.comments, key = { it.id }) { comment(it) }
        } else {
            timelineItems(
                listing.rows,
                timelineActions.onRetry,
                activity = { ActivityRow(it, state.ref, now, timelineActions, anchor) },
                comment,
            )
        }
        if (timeline.list != null) {
            moreRow(timeline.list, onReadMore = { onPerform(IssueAction.ReadMore) })
        } else if (state.progress.error == null) {
            item(key = "loading") { LoadingRow() }
        }
    }
}

internal fun IssueTimeline.rows(): TimelineRows<Post> {
    val entries =
        list
            ?.items
            .orEmpty()
            .arranged(order)
            .joined()
            .arranged(order)
    return TimelineRows(entries, error, idOf = { it.id })
}

/** コメントの途中まで送っていれば、切り替えた一覧の先頭を見せる */
private fun LazyListState.keepTop(issue: Issue) {
    if (firstVisibleItemIndex >= issue.commentsHeader) requestScrollToItem(issue.commentsHeader)
}

/** 一覧の中での、コメントの見出しの番号 */
internal val Issue.commentsHeader: Int get() = if (subIssues.isEmpty()) 1 else 2

/** 題名から、本文のリアクションまで */
@Composable
private fun Heading(
    issue: Issue,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
    onOpen: (ItemRef) -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onOpenLabel: (Label) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val body = issue.body
    Column(Modifier.padding(bottom = 9.dp)) {
        Column(Modifier.padding(horizontal = ScreenEdge)) {
            ScreenTitle(issue.title)
            StatusLine(issue, state, now, onPerform)
        }
        IssueFacts(issue, state, onPerform, onOpen, onOpenArtifact, onOpenLabel)
        MarkdownView(
            body.body,
            actions,
            Modifier.padding(start = ScreenEdge, top = 10.dp, end = ScreenEdge, bottom = 14.dp),
            onToggleTask =
                if (body.editableBody == null) null else ({ onPerform(IssueAction.ToggleTask(body, it)) }),
        )
        ReactionRow(
            body.reactions,
            onSet = { kind, isOn -> onPerform(IssueAction.SetReaction(body.reactions.subjectId, kind, isOn)) },
            Modifier.padding(horizontal = ScreenEdge),
        )
    }
}

@Composable
private fun Comment(
    post: Post,
    onPerform: (IssueAction) -> Unit,
    onEdit: (EditableBody) -> Unit,
    actions: MarkdownActions,
    anchor: AnchorState,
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
            onDelete = { onPerform(IssueAction.DeleteComment(it)) },
            actions,
            now,
            Modifier
                .padding(start = ScreenEdge, top = 7.dp, end = ScreenEdge, bottom = 4.dp)
                .markAnchor(anchor, post.id),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}

/** 題名と本文の項目の key */
internal const val ISSUE = "issue"
