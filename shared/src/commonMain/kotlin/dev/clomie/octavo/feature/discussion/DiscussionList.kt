package dev.clomie.octavo.feature.discussion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.markAnchor
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.KnownTitle
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ScreenTitle
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.post.ActivityBar
import dev.clomie.octavo.core.post.PostButton
import dev.clomie.octavo.core.post.PostItem
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.ReactionRow
import kotlin.time.Instant

/** 題名から投票と答えまでの下に、コメントと返事を続けて並べる */
@Composable
internal fun DiscussionList(
    state: DiscussionUiState,
    list: LazyListState,
    anchor: AnchorState,
    /** リンクが指すものを探している。見つけるまで、題名だけを見せる */
    isSeeking: Boolean,
    /** 下の端に空ける高さ */
    bottom: Dp,
    onPerform: (DiscussionAction) -> Unit,
    onOpenLabel: (Label) -> Unit,
    /** 渡した ID のコメントへの返事を書き始める */
    onReply: (String) -> Unit,
    actions: MarkdownActions,
    /** 検索の数に入れない文に渡す操作 */
    plainActions: MarkdownActions,
    now: Instant,
) = LazyColumn(state = list, contentPadding = PaddingValues(bottom = bottom), modifier = Modifier.fillMaxSize()) {
    val discussion = state.discussion.takeUnless { isSeeking }
    item(key = DISCUSSION) {
        if (discussion == null) {
            KnownTitle(state.title, isSeeking || state.progress.isLoading)
        } else {
            Heading(discussion, state, onPerform, onOpenLabel, actions, plainActions, now)
        }
    }
    if (discussion == null) return@LazyColumn
    stickyHeader(key = "comments") {
        Column {
            HorizontalDivider(color = OctavoTheme.colors.line)
            ActivityBar(state.comments.order, onArrange = { onPerform(DiscussionAction.Arrange(it)) }) {
                CommentCount(discussion.commentCount)
            }
        }
    }
    items(state.rows, key = { it.comment.id }) {
        Comment(it, state.progress.isChanging, onPerform, onReply, actions, anchor, now)
    }
    val comments = state.comments.list
    if (comments != null) {
        moreRow(comments, onReadMore = { onPerform(DiscussionAction.ReadMore) })
    } else if (state.progress.error == null) {
        item(key = "loading") { LoadingRow() }
    }
}

/** 題名から、答えまで */
@Composable
private fun Heading(
    discussion: Discussion,
    state: DiscussionUiState,
    onPerform: (DiscussionAction) -> Unit,
    onOpenLabel: (Label) -> Unit,
    actions: MarkdownActions,
    plainActions: MarkdownActions,
    now: Instant,
) {
    val body = discussion.body
    val isChanging = state.progress.isChanging
    val inset = Modifier.padding(horizontal = ScreenEdge)
    Column(Modifier.padding(bottom = 9.dp)) {
        ScreenTitle(discussion.title, inset)
        Column(inset) { StatusLine(discussion, isChanging, now, onPerform) }
        DiscussionFacts(discussion, state.choices, onPerform, onOpenLabel)
        MarkdownView(
            body.body,
            actions,
            inset.padding(top = 10.dp, bottom = 14.dp),
            onToggleTask =
                if (body.editableBody == null) null else ({ onPerform(DiscussionAction.ToggleTask(body, it)) }),
        )
        discussion.poll?.let { poll ->
            PollView(
                poll,
                isChanging,
                onVote = { onPerform(DiscussionAction.VoteInPoll(it)) },
                inset.padding(bottom = 12.dp),
            )
        }
        ReactionRow(
            body.reactions,
            onSet = { kind, isOn -> onPerform(DiscussionAction.SetReaction(body.id, kind, isOn)) },
            inset,
            leading = {
                UpvoteChip(
                    discussion.upvotes,
                    onChange = { onPerform(DiscussionAction.SetUpvoted(discussion.id, it)) },
                )
            },
        )
        discussion.answer?.post?.let { AnswerView(it, plainActions, now, inset.padding(top = 9.dp)) }
    }
}

@Composable
private fun CommentCount(count: Int) =
    Text(
        if (count == 1) "1 comment" else "$count comments",
        style = OctavoTheme.type.label,
        modifier = Modifier.heightIn(min = 42.dp).wrapContentHeight(),
    )

@Composable
private fun Comment(
    row: CommentRow,
    isChanging: Boolean,
    onPerform: (DiscussionAction) -> Unit,
    onReply: (String) -> Unit,
    actions: MarkdownActions,
    anchor: AnchorState,
    now: Instant,
) = Column {
    // 返事は、元のコメントの文と左端をそろえる
    val inset = Modifier.padding(start = ScreenEdge + if (row.isReply) 28.dp else 0.dp, end = ScreenEdge)
    Column(inset.padding(top = 7.dp, bottom = 4.dp)) {
        if (row.comment.isAnswer) AnswerMark(Modifier.padding(bottom = 4.dp))
        val post = row.comment.post
        if (post == null) {
            GoneComment()
        } else {
            PostItem(
                post,
                onToggleTask = { onPerform(DiscussionAction.ToggleTask(post, it)) },
                onSetReaction = { kind, isOn -> onPerform(DiscussionAction.SetReaction(post.id, kind, isOn)) },
                onEdit = { onPerform(DiscussionAction.Edit(SourceAction.Open(it))) },
                onDelete = { onPerform(DiscussionAction.DeleteComment(it)) },
                actions,
                now,
                Modifier.markAnchor(anchor, post.id),
                more = moreItems(row.comment, onPerform),
                isChanging = isChanging,
                leading = {
                    UpvoteChip(
                        row.comment.upvotes,
                        onChange = { onPerform(DiscussionAction.SetUpvoted(row.comment.id, it)) },
                    )
                },
            ) {
                if (row.isLast) PostButton("Reply", Glyph.Reply, onClick = { onReply(row.threadId) })
            }
        }
    }
    if (row.isLast) HorizontalDivider(color = OctavoTheme.colors.line)
}

/** コメントのメニューに並べる操作 */
private fun moreItems(
    comment: DiscussionComment,
    onPerform: (DiscussionAction) -> Unit,
): List<MoreItem> =
    listOfNotNull(
        MoreItem(if (comment.isAnswer) "Unmark as answer" else "Mark as answer", Glyph.Check) {
            onPerform(DiscussionAction.SetAnswer(comment, isOn = !comment.isAnswer))
        }.takeIf { comment.canSetAnswer },
    )

/** 返事だけが残っているコメント */
@Composable
private fun GoneComment() =
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(Glyph.TalkOff, null, tint = OctavoTheme.colors.subtle)
        Text("Deleted or hidden comment", style = OctavoTheme.type.body, color = OctavoTheme.colors.subtle)
    }

/** 題名と本文の項目の key */
internal const val DISCUSSION = "discussion"

/** 一覧の中での、コメントの見出しの番号 */
internal const val COMMENTS_HEADER = 1
