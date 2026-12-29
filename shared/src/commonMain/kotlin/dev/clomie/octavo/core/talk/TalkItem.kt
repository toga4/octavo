package dev.clomie.octavo.core.talk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.markAnchor
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.FoldMark
import dev.clomie.octavo.core.design.FoldMarkSize
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.CodeSnippet
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.OpenForFound
import dev.clomie.octavo.core.markdown.firstLine
import dev.clomie.octavo.core.notes.BubbleShape
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostButton
import dev.clomie.octavo.core.post.PostItem
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import kotlin.time.Instant

/** 1 つの会話。解決した会話は 1 行に畳み、押すと開く */
@Composable
fun TalkItem(
    talk: Talk,
    onOpenDiff: (DiffPosition) -> Unit,
    onWrite: (Recipient) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    /** リンクが指していた文に、印を付ける */
    anchor: AnchorState,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val isRevealing = talk.posts.any { anchor.isRevealing(it.id) }
    var isOpen by rememberOpen(talk, isRevealing)
    LaunchedEffect(isRevealing) { if (isRevealing) isOpen = true }
    OpenForFound(actions.find, isInside = { it.item == talk.id }, onOpen = { isOpen = true })
    if (talk.place != null && !isOpen) {
        FoldedTalk(talk, talk.place.label, onOpen = { isOpen = true }, modifier)
        return
    }
    Column(
        modifier.padding(top = 7.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (talk.place != null) {
            PlaceLink(
                talk.place,
                talk.isResolved,
                onClick = { onOpenDiff(talk.place.position) },
                onFold = if (talk.isResolved) ({ isOpen = false }) else null,
            )
        }
        TalkPosts(talk, onWrite, onPerform, actions, anchor, now)
    }
}

/**
 * 差分の行の下に置く、1 つの会話。解決した会話は 1 行に畳み、押すと開く。
 *
 * [showsCode] なら、何について書いたかが分かるように、書いた時点の場所とコードも [codeStyle] で見せる。
 */
@Composable
fun TalkBubble(
    talk: Talk,
    showsCode: Boolean,
    codeStyle: TextStyle,
    onWrite: (Recipient) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    var isOpen by rememberOpen(talk)
    val box = modifier.fillMaxWidth().clip(BubbleShape).background(OctavoTheme.colors.raised)
    val inset = Modifier.padding(horizontal = 10.dp)
    if (!isOpen) {
        val author = talk.posts.first().author
        Box(box) { FoldedTalk(talk, author.name, onOpen = { isOpen = true }, inset, minHeight = 30.dp) }
        return
    }
    Column(box.then(inset).padding(top = 7.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val place = talk.place?.takeIf { showsCode }
        if (place != null || talk.isResolved) {
            TalkHeader(
                place?.range.orEmpty(),
                talk.isResolved,
                onFold = if (talk.isResolved) ({ isOpen = false }) else null,
            )
        }
        if (place != null && place.code.isNotEmpty()) {
            CodeSnippet(place.position.path, place.code, place.position.side, codeStyle)
        }
        TalkPosts(talk, onWrite, onPerform, actions, anchor = null, now)
    }
}

/** 会話を開いているか。解決すると畳み、未解決に戻すと開く。[isRevealing] なら、解決していても初めから開く */
@Composable
private fun rememberOpen(
    talk: Talk,
    isRevealing: Boolean = false,
): MutableState<Boolean> = rememberSaveable(talk.isResolved) { mutableStateOf(!talk.isResolved || isRevealing) }

/** 会話の文と、返信・解決のボタン */
@Composable
private fun TalkPosts(
    talk: Talk,
    onWrite: (Recipient) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    anchor: AnchorState?,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        talk.posts.forEachIndexed { index, post ->
            PostItem(
                post,
                onToggleTask = { onPerform(TalkAction.ToggleTask(post, it)) },
                onSetReaction = { kind, isOn ->
                    onPerform(TalkAction.SetReaction(post.reactions.subjectId, kind, isOn))
                },
                onEdit = { onPerform(TalkAction.Edit(SourceAction.Open(it))) },
                onDelete = { onPerform(TalkAction.Delete(it)) },
                actions,
                now,
                anchor?.let { Modifier.markAnchor(it, post.id) } ?: Modifier,
                suggestionButton =
                    if (talk.canApply && !post.isPending) {
                        { suggestion ->
                            SuggestionButton(post) { onPerform(TalkAction.ApplySuggestion(talk, post, suggestion)) }
                        }
                    } else {
                        null
                    },
            ) {
                // 高さを抑えるため、会話のボタンは、最後のコメントのリアクションと同じ行に置く
                if (index == talk.posts.lastIndex) TalkButtons(talk, onWrite, onPerform)
            }
        }
    }
}

/** 提案された変更をコミットするボタン。ほかの人のブランチを変えることがあるため、もう一度押して確かめる */
@Composable
private fun SuggestionButton(
    post: Post,
    onApply: () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        PostButton("Commit suggestion", Glyph.Commit, onClick = { isOpen = true })
        ConfirmMenu(
            isOpen,
            "Apply suggestion from @${post.author.name}",
            "Commit changes",
            Glyph.Check,
            onClose = { isOpen = false },
            onConfirm = onApply,
        )
    }
}

/** 1 行に畳んだ会話。[label] と、始まりの文の先頭と、文の数を見せる */
@Composable
private fun FoldedTalk(
    talk: Talk,
    label: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 38.dp,
) {
    val colors = OctavoTheme.colors
    val meta = OctavoTheme.type.meta.copy(fontSize = 12.sp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Show conversation", role = Role.Button, onClick = onOpen)
                .then(modifier)
                .heightIn(min = minHeight),
    ) {
        TalkMark(talk.isResolved)
        Text(label, style = OctavoTheme.type.label.copy(fontSize = 12.sp), color = colors.subtle, maxLines = 1)
        Text(
            talk.posts
                .first()
                .body
                .firstLine(),
            style = meta,
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text("${talk.posts.size}", style = meta, color = colors.subtle)
        FoldMark(isOpen = false)
    }
}

/** 解決したかどうかを、色で示す */
@Composable
private fun TalkMark(isResolved: Boolean) {
    val colors = OctavoTheme.colors
    GlyphIcon(
        Glyph.Talk,
        if (isResolved) "Resolved" else "Unresolved",
        size = 13.dp,
        tint = if (isResolved) colors.added else colors.removed,
        strokeWidth = 2.4f,
    )
}

@Composable
private fun TalkButtons(
    talk: Talk,
    onWrite: (Recipient) -> Unit,
    onPerform: (TalkAction) -> Unit,
) {
    if (talk.canReply) PostButton("Reply", Glyph.Reply, onClick = { onWrite(Recipient.Thread(talk.id)) })
    if (talk.canResolve) {
        val resolve = { onPerform(TalkAction.SetResolved(talk.id, !talk.isResolved)) }
        if (talk.isResolved) {
            PostButton("Unresolve", Glyph.Undo, resolve)
        } else {
            PostButton("Resolve", Glyph.Check, resolve)
        }
    }
}

/** コメントを付けたコード。押すと、差分のその場所を開く。[onFold] があれば、会話を畳むボタンを付ける */
@Composable
private fun PlaceLink(
    place: TalkPlace,
    isResolved: Boolean,
    onClick: () -> Unit,
    onFold: (() -> Unit)?,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "View diff", role = Role.Button, onClick = onClick),
    ) {
        TalkHeader(place.label, isResolved, onFold)
        if (place.code.isNotEmpty()) {
            CodeSnippet(place.position.path, place.code, place.position.side, OctavoTheme.type.code(11.sp))
        }
    }
}

/** 会話の場所。[onFold] があれば、会話を畳むボタンを付ける */
@Composable
private fun TalkHeader(
    label: String,
    isResolved: Boolean,
    onFold: (() -> Unit)?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        TalkMark(isResolved)
        Text(label, style = OctavoTheme.type.label.copy(fontSize = 12.sp), modifier = Modifier.weight(1f))
        if (onFold != null) FoldButton(onFold)
    }
}

/** 押せる広さを保ったまま、行を高くしない */
@Composable
private fun FoldButton(onClick: () -> Unit) {
    GlyphButton(
        Glyph.Up,
        "Hide conversation",
        onClick,
        modifier = Modifier.height(20.dp).offset(x = 10.dp).requiredSize(36.dp),
        glyphSize = FoldMarkSize,
        tint = OctavoTheme.colors.subtle,
        strokeWidth = 2.6f,
    )
}
