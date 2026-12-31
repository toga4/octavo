package dev.clomie.octavo.core.post

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.design.MoreMenu
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ReviewerAvatar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TimeButton
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.ReactionRow
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Instant

/**
 * 書いた人・文・リアクション。
 *
 * 自分が書いた文は、右上の鉛筆から [onEdit] で直す。
 * 消せるコメントは、右上のメニューで確かめてから [onDelete] で消す。
 * [buttons] は、リアクションと同じ行の右端に置く。
 */
@Composable
fun PostItem(
    post: Post,
    onToggleTask: (Int) -> Unit,
    onSetReaction: (ReactionKind, Boolean) -> Unit,
    onEdit: (EditableBody) -> Unit,
    onDelete: (DeletableComment) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    modifier: Modifier = Modifier,
    /** 右上のメニューに並べる、この文だけの操作 */
    more: List<MoreItem> = emptyList(),
    /** 別の変更を送っていて、終わるまで消せない */
    isChanging: Boolean = false,
    /** 本文の変更の提案を取り込むボタン。取り込めなければ null */
    suggestionButton: (@Composable (MarkdownBlock.Suggestion) -> Unit)? = null,
    /** リアクションの前に並べる札 */
    leading: @Composable () -> Unit = {},
    buttons: @Composable () -> Unit = {},
) {
    val items = more + listOfNotNull(post.deletable?.let { deleteItem(enabled = !isChanging) { onDelete(it) } })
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
                // 名前が長ければ、時刻とボタンに場所を空けて省く
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        post.author.name,
                        style = OctavoTheme.type.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).alignByBaseline().opensPage(post.author),
                    )
                    TimeButton(
                        post.createdAt,
                        post.createdAt.toAgoText(now, LocalDatePattern.current),
                        Modifier.alignByBaseline(),
                    )
                    if (post.isPending) PendingMark(Modifier.alignByBaseline())
                }
                val body = post.editableBody.takeIf { post.isMine }
                // 押せる広さを保ったまま、名前の行を高くしない
                val corner = Modifier.height(18.dp).offset(x = 10.dp).requiredSize(36.dp)
                if (body != null) {
                    GlyphButton(
                        Glyph.Edit,
                        "Edit",
                        onClick = { onEdit(body) },
                        modifier = corner,
                        glyphSize = 14.dp,
                        tint = OctavoTheme.colors.subtle,
                    )
                }
                MoreMenu(items, corner, name = "Comment actions", glyphSize = 16.dp, tint = OctavoTheme.colors.subtle)
            }
            MarkdownView(
                post.body,
                actions,
                onToggleTask = onToggleTask.takeIf { post.editableBody != null },
                suggestionButton = suggestionButton,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                ReactionRow(post.reactions, onSetReaction, Modifier.weight(1f), leading)
                buttons()
            }
        }
    }
}

private fun deleteItem(
    enabled: Boolean,
    onDelete: () -> Unit,
) = MoreItem("Delete comment", Glyph.Trash, isDangerous = true) { isOpen, onClose ->
    ConfirmMenu(
        isOpen,
        "The comment will be gone for good.",
        "Delete comment",
        Glyph.Trash,
        onClose,
        onConfirm = onDelete,
        isDangerous = true,
        enabled = enabled,
    )
}

/**
 * まだ送っていないレビューに入っていることを示す。
 *
 * Web などで書き始めたレビューが残っていると、GitHub は返信もそのレビューに入れ、送るまでほかの人に見せない。
 */
@Composable
private fun PendingMark(modifier: Modifier = Modifier) {
    Text("Pending", style = OctavoTheme.type.meta, color = OctavoTheme.colors.warning, modifier = modifier)
}
