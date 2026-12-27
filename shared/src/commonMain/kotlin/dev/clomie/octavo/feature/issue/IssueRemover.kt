package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.task.TaskRunner

/** Issue が今の場所から無くなった後に、開くもの */
data class Departure(
    /** 移した先。消したときは null で、前の画面に戻る */
    val destination: IssueRef?,
)

/** Issue を移すか、消す。無くなった Issue を読み直すと失敗するため、終わった後は読み直さない */
internal class IssueRemover(
    private val api: IssueMoveApi,
    private val tasks: TaskRunner,
    private val onLeave: (Departure) -> Unit,
) {
    fun perform(
        issue: Issue,
        action: IssueAction.Remove,
    ) = tasks.change {
        val destination =
            when (action) {
                is IssueAction.Transfer -> {
                    api.transfer(issue.id, action.target)
                }

                IssueAction.Delete -> {
                    api.delete(issue.id)
                    null
                }
            }
        onLeave(Departure(destination))
    }
}
