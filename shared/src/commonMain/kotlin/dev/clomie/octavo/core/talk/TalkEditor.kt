package dev.clomie.octavo.core.talk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.WritingEditor

/** 開いている入力欄。新しいコメントか返信を書くか、題名・本文・コメントを書き換える。送るときに [onSend] も呼ぶ */
@Composable
fun TalkEditor(
    state: TalkUiState,
    writing: Writing,
    size: EditorSize,
    onSend: () -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
) {
    val to = writing.to as? Recipient.NewPost
    WritingEditor(
        writing,
        size,
        canSend = !state.progress.isChanging,
        replyTo =
            state.talks
                ?.find { it.isTargetOf(to) }
                ?.posts
                ?.lastOrNull(),
        state.opened,
        state.people,
        onFindPeople = { onPerform(TalkAction.FindPeople(it)) },
        onSend = { recipient, text ->
            onSend()
            onPerform(TalkAction.Send(recipient, text))
        },
        onEdit = { onPerform(TalkAction.Edit(it)) },
        actions,
    )
}

/** [to] へ書く文が、この会話への返信か、この会話の中のコメントの書き換えか */
fun Talk.isTargetOf(to: Recipient?) =
    when (to) {
        null, Recipient.Whole -> false
        is Recipient.Thread -> to.id == id
        is Recipient.Source -> posts.any { it.editableBody == to.body }
    }
