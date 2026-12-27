package dev.clomie.octavo.core.post

import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.github.delete
import dev.clomie.octavo.core.github.readSource
import dev.clomie.octavo.core.github.toggleTask
import dev.clomie.octavo.core.github.writeSource
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.setReaction
import dev.clomie.octavo.core.task.TaskRunner

/** GitHub にある題名と本文を書き換える操作 */
sealed interface SourceAction {
    /** [body] の今の文を読み、入力欄を開く */
    data class Open(
        val body: EditableBody,
    ) : SourceAction

    /** 入力欄を閉じる */
    data object Close : SourceAction

    /** [base] から書き換えた [text] を保存する */
    data class Save(
        val body: EditableBody,
        val base: SourceText,
        val text: SourceText,
    ) : SourceAction
}

/** GitHub にある文を読み書きし、消し、リアクションを付ける */
class SourceApi(
    private val gitHub: GitHubClient,
) {
    suspend fun read(body: EditableBody): SourceText = gitHub.readSource(body)

    suspend fun write(
        body: EditableBody,
        text: SourceText,
    ) = gitHub.writeSource(body, text)

    /** [body] の、画面に見せていた [shown] の [index] 番目のチェックボックスを切り替える */
    suspend fun toggleTask(
        body: EditableBody,
        shown: List<MarkdownTask>,
        index: Int,
    ) = gitHub.toggleTask(body, shown, index)

    suspend fun delete(comment: DeletableComment) = gitHub.delete(comment)

    suspend fun setReaction(
        subjectId: String,
        kind: ReactionKind,
        isOn: Boolean,
    ) = gitHub.setReaction(subjectId, kind, isOn)
}

/** 書き換えるために読んだ、[body] の今の文。同じ文を開き直したときも、開いたことが分かるように、別のものとして比べる */
class OpenedSource(
    val body: EditableBody,
    val text: SourceText,
)

/**
 * 1 つの画面での、題名と本文の書き換え。
 *
 * [onOpen] には、読んだ文か、入力欄を閉じたときの null を渡す。
 * 保存すると [onSave] を呼び、[reload] で画面を読み直す。
 */
class SourceEditing(
    private val api: SourceApi,
    private val tasks: TaskRunner,
    private val reload: suspend () -> Unit,
    private val onOpen: (OpenedSource?) -> Unit,
    private val onSave: (Recipient) -> Unit,
) {
    /** 書き換えられていたことを知らせた文 */
    private var warned: Pair<EditableBody, SourceText>? = null

    fun perform(action: SourceAction) =
        when (action) {
            is SourceAction.Open -> tasks.runAlongside { onOpen(OpenedSource(action.body, api.read(action.body))) }
            SourceAction.Close -> onOpen(null)
            is SourceAction.Save -> save(action)
        }

    /** 開いた後に GitHub で書き換えられていたら、1 度目は保存せずに知らせる */
    private fun save(edit: SourceAction.Save) =
        tasks.change {
            val current = api.read(edit.body)
            val found = edit.body to current
            if (current != edit.base && found != warned) {
                warned = found
                throw GitHubException.Refused("Not saved because someone else edited this. Save again to overwrite")
            }
            api.write(edit.body, edit.text)
            // 読み直せなくても、保存した文をもう一度保存させない
            onOpen(null)
            onSave(Recipient.Source(edit.body))
            reload()
        }
}
