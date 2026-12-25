package dev.clomie.octavo.core.talk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.post.PostEditor
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditor
import dev.clomie.octavo.core.post.Writing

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
    val to = writing.to ?: return
    val canSend = !state.progress.isChanging
    val onFindPeople = { word: String -> onPerform(TalkAction.FindPeople(word)) }
    writing.Draft(to) {
        when (to) {
            is Recipient.NewPost -> {
                PostEditor(
                    replyTo =
                        state.talks
                            ?.find { it.isTargetOf(to) }
                            ?.posts
                            ?.lastOrNull(),
                    size = size,
                    canSend = canSend,
                    onSend = {
                        onSend()
                        onPerform(TalkAction.Send(to, it))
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
                    onPerform = { onPerform(TalkAction.Edit(it)) },
                    people = state.people,
                    onFindPeople = onFindPeople,
                )
            }
        }
    }
}

/** [to] へ書く文が、この会話への返信か、この会話の中のコメントの書き換えか */
fun Talk.isTargetOf(to: Recipient?) =
    when (to) {
        null, Recipient.Whole -> false
        is Recipient.Thread -> to.id == id
        is Recipient.Source -> posts.any { it.editableBody == to.body }
    }
