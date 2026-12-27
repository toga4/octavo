package dev.clomie.octavo.core.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ReviewerAvatar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.ReactionRow
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Instant

/** 書いた人・文・リアクション。自分が書いた文は、右上の鉛筆から [onEdit] で直す。[buttons] は、リアクションと同じ行の右端に置く */
@Composable
fun PostItem(
    post: Post,
    onToggleTask: (Int) -> Unit,
    onSetReaction: (ReactionKind, Boolean) -> Unit,
    onEdit: (EditableBody) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    modifier: Modifier = Modifier,
    buttons: @Composable () -> Unit = {},
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        ReviewerAvatar(
            Reviewer(post.author, post.verdict, isRequested = false),
            size = 20.dp,
            // 右下の印がはみ出しても、名前と文の位置を、印の無い文とそろえる
            Modifier.width(20.dp).wrapContentWidth(Alignment.Start, unbounded = true).opensPage(post.author),
        )
        // 名前の行の中心を、左の絵とそろえる
        Column(Modifier.weight(1f).padding(top = 1.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    post.author.name,
                    style = OctavoTheme.type.label,
                    modifier = Modifier.alignByBaseline().opensPage(post.author),
                )
                Text(
                    (now - post.createdAt).toAgoText(),
                    style = OctavoTheme.type.meta,
                    color = OctavoTheme.colors.subtle,
                    modifier = Modifier.alignByBaseline(),
                )
                if (post.isPending) PendingMark(Modifier.alignByBaseline())
                if (post.isMine && post.editableBody != null) {
                    Spacer(Modifier.weight(1f))
                    GlyphButton(
                        Glyph.Edit,
                        "Edit",
                        onClick = { onEdit(post.editableBody) },
                        // 押せる広さを保ったまま、名前の行を高くしない
                        modifier = Modifier.height(18.dp).offset(x = 10.dp).requiredSize(36.dp),
                        glyphSize = 14.dp,
                        tint = OctavoTheme.colors.subtle,
                    )
                }
            }
            MarkdownView(
                post.body,
                actions,
                onToggleTask = onToggleTask.takeIf { post.editableBody != null },
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                ReactionRow(post.reactions, onSetReaction, Modifier.weight(1f))
                buttons()
            }
        }
    }
}

/** まだ送っていないレビューに入っていることを示す */
@Composable
private fun PendingMark(modifier: Modifier = Modifier) {
    Text("Pending", style = OctavoTheme.type.meta, color = OctavoTheme.colors.warning, modifier = modifier)
}
