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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.listing.LoadingRow
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.post.CommentsHeader
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostItem
import dev.clomie.octavo.core.reaction.ReactionRow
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
    list: LazyListState,
    tab: IssueTab,
    onSelectTab: (IssueTab) -> Unit,
    timelineActions: TimelineActions,
    onWrite: () -> Unit,
    onEdit: (EditableBody) -> Unit,
    onOpen: (ItemRef) -> Unit,
    onPerform: (IssueAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val timeline = state.timeline
    val rows = remember(timeline) { timeline.rows() }
    LazyColumn(state = list, contentPadding = PaddingValues(bottom = 12.dp), modifier = Modifier.fillMaxSize()) {
        val issue = state.issue ?: return@LazyColumn
        item { Heading(issue, state, onPerform, onOpen, actions, now) }
        if (issue.subIssues.isNotEmpty()) {
            item { SubIssues(issue, onOpen, Modifier.padding(start = 14.dp, top = 9.dp, end = 14.dp)) }
        }
        stickyHeader(key = "comments") {
            CommentsHeader(
                timeline.order,
                onArrange = { order ->
                    timelineActions.onArrange(order)
                    list.keepTop(issue)
                },
                onWrite,
            ) {
                IssueTabs(timeline.commentCount, tab) { selected ->
                    onSelectTab(selected)
                    list.keepTop(issue)
                }
            }
        }
        val comment: @Composable (Post) -> Unit = { Comment(it, onPerform, onEdit, actions, now) }
        if (tab == IssueTab.All) {
            timelineItems(rows, state.ref, now, timelineActions, comment)
        } else {
            items(timeline.comments, key = { it.id }) { comment(it) }
        }
        if (timeline.list != null) {
            moreRow(timeline.list, onReadMore = { onPerform(IssueAction.ReadMore) })
        } else if (state.progress.error == null) {
            item(key = "loading") { LoadingRow() }
        }
    }
}

private fun IssueTimeline.rows(): TimelineRows<Post> {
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

/** 本文の下に見せるもの。[All] は、コメントのほかに、ラベルの付け外しなどの出来事も含む */
internal enum class IssueTab { All, Comments }

@Composable
private fun IssueTabs(
    commentCount: Int?,
    selected: IssueTab,
    onSelect: (IssueTab) -> Unit,
) = TabStrip(
    tabs =
        listOf(
            TabItem(IssueTab.All, "すべて", count = null),
            TabItem(IssueTab.Comments, "コメント", commentCount, Glyph.Talk, OctavoTheme.colors.subtle),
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
