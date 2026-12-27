package dev.clomie.octavo.core.post

import androidx.compose.runtime.Composable
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.mention.Person

/** 開いている入力欄。新しいコメントか返信を書くか、題名・本文・コメントを書き換える */
@Composable
fun WritingEditor(
    writing: Writing,
    size: EditorSize,
    canSend: Boolean,
    /** 返信する相手の文。全体へのコメントと、書き換えでは null */
    replyTo: Post?,
    opened: OpenedSource?,
    people: List<Person>,
    onFindPeople: (String) -> Unit,
    onSend: (Recipient.NewPost, String) -> Unit,
    onEdit: (SourceAction) -> Unit,
    actions: MarkdownActions,
) {
    val to = writing.to ?: return
    writing.Draft(to) {
        when (to) {
            is Recipient.NewPost -> {
                PostEditor(
                    replyTo = replyTo,
                    size = size,
                    canSend = canSend,
                    onSend = { onSend(to, it) },
                    onClose = writing::stop,
                    people = people,
                    onFindPeople = onFindPeople,
                    actions = actions,
                )
            }

            is Recipient.Source -> {
                SourceEditor(
                    body = to.body,
                    opened = opened,
                    writing = writing,
                    size = size,
                    canSave = canSend,
                    onPerform = onEdit,
                    people = people,
                    onFindPeople = onFindPeople,
                )
            }
        }
    }
}
