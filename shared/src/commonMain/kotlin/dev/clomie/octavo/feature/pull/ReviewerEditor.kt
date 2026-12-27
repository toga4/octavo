package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.cancel
import dev.clomie.octavo.core.github.request
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.InstantChanges
import kotlinx.coroutines.CoroutineScope

/** PR のレビュアーの候補を探し、レビューを頼むか、頼んだことを取り消す */
internal class ReviewerEditor(
    ref: PullRequestRef,
    private val api: ReviewerApi,
    scope: CoroutineScope,
    private val changes: InstantChanges<Pull>,
    onFind: (Choices<Candidate>) -> Unit,
) {
    private val finder = ChoiceFinder(scope, search = { word -> api.candidates(ref, word) }, onFind)

    fun perform(
        pull: Pull,
        action: PullAction.Review,
    ) = when (action) {
        is PullAction.FindReviewers -> finder.find(action.word)
        is PullAction.SetReviewer -> set(pull, action)
    }

    /** GitHub は、頼めない相手への依頼を無視し、チームへの依頼をメンバーへの依頼に置き換えることがあるため、送った後に読み直す */
    private fun set(
        pull: Pull,
        action: PullAction.SetReviewer,
    ) = changes.perform(
        { shown ->
            val reviewers = shown.reviewers
            shown.copy(
                reviewers =
                    if (action.isRequested) reviewers.request(action.reviewer) else reviewers.cancel(action.reviewer),
            )
        },
        reloadsAfter = true,
    ) { if (action.isRequested) api.request(pull, action.reviewer) else api.cancel(pull, action.reviewer) }
}
