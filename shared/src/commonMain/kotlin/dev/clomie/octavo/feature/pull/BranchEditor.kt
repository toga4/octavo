package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineScope

/** PR の base の候補を探し、base と先端のブランチを変える。どれもマージできるかに響くため、終わるのを待って読み直す */
internal class BranchEditor(
    ref: PullRequestRef,
    private val api: BranchApi,
    scope: CoroutineScope,
    private val tasks: TaskRunner,
    private val changes: InstantChanges<Pull>,
    onFind: (Choices<RefChoice>) -> Unit,
) {
    private val finder = ChoiceFinder(scope, search = { word -> api.bases(ref, word) }, onFind)

    fun perform(
        pull: Pull,
        action: BranchAction,
    ) = when (action) {
        is BranchAction.FindBases -> finder.find(action.word)
        is BranchAction.SetBase -> change { api.setBase(pull, action.name) }
        is BranchAction.Update -> change { api.update(pull, action.method) }
        BranchAction.Delete -> change { pull.headBranch.id?.let { api.delete(it) } }
        BranchAction.Restore -> change { pull.headBranch.repositoryId?.let { api.restore(pull, it) } }
    }

    private fun change(send: suspend () -> Unit) =
        tasks.change {
            send()
            changes.reload()
        }
}
