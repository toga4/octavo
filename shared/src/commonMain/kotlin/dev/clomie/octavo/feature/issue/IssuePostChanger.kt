package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.task.InstantChanges

/** 本文かコメントのチェックボックスとリアクションを、GitHub の応答を待たずに変える */
internal class IssuePostChanger(
    private val api: IssueApi,
    private val changes: InstantChanges<Issue>,
    private val timeline: IssueTimelineReader,
) {
    fun perform(
        state: IssueUiState,
        action: IssueAction.ChangePost,
    ) = when (action) {
        is IssueAction.ToggleTask -> toggleTask(state, action)
        is IssueAction.SetReaction -> setReaction(state, action)
    }

    private fun toggleTask(
        state: IssueUiState,
        action: IssueAction.ToggleTask,
    ) {
        val issue = state.issue ?: return
        val target = action.post.editableBody ?: return
        // 画面が描き直す前に続けて押すと、[IssueAction.ToggleTask.post] は前に押す前の内容のままになる
        val shown = state.tasksOf(target) ?: return
        change(issue, target.id, { it.copy(body = it.body.toggleTask(shown, action.index)) }) {
            api.toggleTask(target, shown, action.index)
        }
    }

    private fun setReaction(
        state: IssueUiState,
        action: IssueAction.SetReaction,
    ) {
        val issue = state.issue ?: return
        change(issue, action.subjectId, { it.copy(reactions = it.reactions.set(action.kind, action.isOn)) }) {
            api.setReaction(action.subjectId, action.kind, action.isOn)
        }
    }

    private fun change(
        issue: Issue,
        id: String,
        change: (Post) -> Post,
        send: suspend () -> Unit,
    ) = if (id == issue.id) {
        changes.perform({ it.copy(body = change(it.body)) }, send = send)
    } else {
        timeline.changeComment(id, change, send)
    }
}
