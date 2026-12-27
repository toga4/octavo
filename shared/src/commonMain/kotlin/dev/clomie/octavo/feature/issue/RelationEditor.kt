package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.design.move
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.relation.RelationApi
import dev.clomie.octavo.core.task.InstantChanges

/** Issue と、ほかの Issue や PR との関係を変える */
internal class RelationEditor(
    private val api: RelationApi,
    private val changes: InstantChanges<Issue>,
    /** 送り終えたとき */
    private val onSent: () -> Unit,
) {
    fun perform(
        issue: Issue,
        action: IssueAction.Relate,
    ) = when (action) {
        is IssueAction.SetParent -> {
            setParent(issue, action)
        }

        is IssueAction.SetSubIssue -> {
            val child = action.issue
            change({ it.copy(subIssues = it.subIssues.set(child, action.isOn)) }) {
                if (action.isOn) api.addSubIssue(issue.id, child.id) else api.removeSubIssue(issue.id, child.id)
            }
        }

        is IssueAction.MoveSubIssue -> {
            val child = action.issue
            val others = issue.subIssues.filterNot { it.id == child.id }
            change({ it.copy(subIssues = it.subIssues.move(child, action.to.coerceAtMost(it.subIssues.lastIndex))) }) {
                val after = others.getOrNull(action.to - 1)
                api.moveSubIssue(issue.id, child.id, after?.id, beforeId = others.firstOrNull()?.id)
            }
        }

        is IssueAction.SetBlockedBy -> {
            change({ it.copy(blockedBy = it.blockedBy.set(action.issue, action.isOn)) }) {
                api.setBlocker(issue.id, blockerId = action.issue.id, action.isOn)
            }
        }

        is IssueAction.SetBlocking -> {
            change({ it.copy(blocking = it.blocking.set(action.issue, action.isOn)) }) {
                api.setBlocker(action.issue.id, blockerId = issue.id, action.isOn)
            }
        }

        is IssueAction.SetPull -> {
            change({ it.copy(pulls = it.pulls.set(action.pull, action.isOn)) }) {
                api.setClosingPull(issue.id, action.pull.id, action.isOn)
            }
        }
    }

    private fun setParent(
        issue: Issue,
        action: IssueAction.SetParent,
    ) {
        val next = action.parent
        val current = issue.parent
        change({ it.copy(parent = next) }) {
            if (next != null) {
                api.setParent(issue.id, next.id)
            } else if (current != null) {
                api.removeSubIssue(current.id, issue.id)
            }
        }
    }

    private fun change(
        change: (Issue) -> Issue,
        send: suspend () -> Unit,
    ) = changes.perform(change) {
        send()
        onSent()
    }
}

/** 足したものは最後に置く。GitHub が sub-issue を足す位置と同じである */
private fun <T : Choice> List<T>.set(
    item: T,
    isOn: Boolean,
): List<T> = filterNot { it.key == item.key } + listOfNotNull(item.takeIf { isOn })
