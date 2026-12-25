package dev.clomie.octavo.feature.talk

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.CodeSnippet
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.reaction.ReactionButton
import dev.clomie.octavo.core.reaction.ReactionChips
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Instant

/** 1 つの会話と、返信・解決のボタン */
@Composable
internal fun TalkItem(
    talk: Talk,
    onOpenDiff: (DiffPosition) -> Unit,
    onWrite: (Recipient) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    Column {
        Column(Modifier.padding(top = 9.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            if (talk.place != null) {
                PlaceLink(talk.place, talk.isResolved, onClick = { onOpenDiff(talk.place.position) })
            }
            talk.posts.forEach { post ->
                PostItem(post, onPerform, actions, now)
            }
        }
        TalkButtons(talk, onWrite, onPerform)
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}

@Composable
private fun TalkButtons(
    talk: Talk,
    onWrite: (Recipient) -> Unit,
    onPerform: (TalkAction) -> Unit,
) {
    if (!talk.canReply && !talk.canResolve) return
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(start = 20.dp, bottom = 4.dp)) {
        if (talk.canReply) TalkButton("返信", Glyph.Reply) { onWrite(Recipient.Thread(talk.id)) }
        if (talk.canResolve) {
            val resolve = { onPerform(TalkAction.SetResolved(talk.id, !talk.isResolved)) }
            if (talk.isResolved) {
                TalkButton("未解決に戻す", Glyph.Undo, resolve)
            } else {
                TalkButton("解決", Glyph.Check, resolve)
            }
        }
    }
}

@Composable
private fun TalkButton(
    text: String,
    glyph: Glyph,
    onClick: () -> Unit,
) {
    val color = OctavoTheme.colors.subtle
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 32.dp)
                .padding(horizontal = 8.dp),
    ) {
        GlyphIcon(glyph, null, size = 13.dp, tint = color, strokeWidth = 2.6f)
        Text(text, style = OctavoTheme.type.label.copy(fontSize = 12.5.sp), color = color)
    }
}

/** コメントを付けたコード。押すと、差分のその場所を開く */
@Composable
private fun PlaceLink(
    place: TalkPlace,
    isResolved: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "差分を開く", role = Role.Button, onClick = onClick),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(
                Glyph.Talk,
                if (isResolved) "解決済み" else "未解決",
                size = 13.dp,
                tint = if (isResolved) colors.added else colors.removed,
                strokeWidth = 2.4f,
            )
            Text(place.label, style = OctavoTheme.type.label.copy(fontSize = 12.sp))
        }
        if (place.code.isNotEmpty()) CodeSnippet(place.code, place.position.side, OctavoTheme.type.code(11.sp))
    }
}

@Composable
private fun PostItem(
    post: Post,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val onSetReaction = { kind: ReactionKind, isOn: Boolean ->
        onPerform(TalkAction.SetReaction(post.reactions.subjectId, kind, isOn))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Avatar(post.author, Modifier.padding(top = 1.dp), size = 20.dp)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(post.author.name, style = OctavoTheme.type.label, modifier = Modifier.alignByBaseline())
                Text(
                    (now - post.createdAt).toAgoText(),
                    style = OctavoTheme.type.meta,
                    color = OctavoTheme.colors.subtle,
                    modifier = Modifier.alignByBaseline(),
                )
                if (post.isPending) PendingMark(Modifier.alignByBaseline())
                Spacer(Modifier.weight(1f))
                // 押せる範囲だけを広げ、名前の行を高くせず、顔の印を右端にそろえる
                ReactionButton(
                    post.reactions,
                    onSetReaction,
                    Modifier.height(NameHeight).wrapContentHeight(unbounded = true).offset(x = 8.dp),
                )
            }
            MarkdownView(
                post.body,
                actions,
                onToggleTask =
                    if (post.editableBody == null) null else ({ onPerform(TalkAction.ToggleTask(post, it)) }),
            )
            if (post.reactions.items.isNotEmpty()) {
                ReactionChips(post.reactions, onSetReaction, Modifier.padding(top = 5.dp))
            }
        }
    }
}

/** まだ送っていないレビューに入っていることを示す */
@Composable
private fun PendingMark(modifier: Modifier = Modifier) {
    Text("送信前", style = OctavoTheme.type.meta, color = OctavoTheme.colors.warning, modifier = modifier)
}

/** コメントを書いた人の名前の行の高さ */
private val NameHeight = 18.dp
