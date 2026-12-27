package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.set
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.InstantChanges
import kotlinx.coroutines.CoroutineScope

/** カテゴリとラベルを選ぶ一覧の候補 */
data class DiscussionChoices(
    val categories: Choices<DiscussionCategory> = Choices(),
    val labels: Choices<Label> = Choices(),
)

/** Discussion のカテゴリ・ラベル・答えを、選んだものに変える */
internal class DiscussionChooser(
    ref: DiscussionRef,
    private val apis: DiscussionApis,
    scope: CoroutineScope,
    private val changes: InstantChanges<Discussion>,
    /** 候補を見つけたときに、画面の状態を変える */
    onFind: ((DiscussionChoices) -> DiscussionChoices) -> Unit,
    /** コメントを読み直す */
    private val readComments: suspend () -> Unit,
) {
    private val categories =
        ChoiceFinder(scope, search = { apis.categories.assignable(ref.repository) }) { found ->
            onFind { it.copy(categories = found) }
        }
    private val labels =
        ChoiceFinder(scope, search = { apis.labels.all(ref.repository) }) { found ->
            onFind { it.copy(labels = found) }
        }

    fun perform(
        discussionId: String,
        action: DiscussionAction.Choose,
    ) = when (action) {
        DiscussionAction.FindCategories -> {
            categories.find(word = "")
        }

        DiscussionAction.FindLabels -> {
            labels.find(word = "")
        }

        is DiscussionAction.SetCategory -> {
            // コメントを答えに選べるかは、カテゴリで決まる
            changes.perform({ it.copy(category = action.category) }, reloadsAfter = true) {
                apis.changes.setCategory(discussionId, action.category)
                readComments()
            }
        }

        is DiscussionAction.SetAnswer -> {
            changes.perform({ it.copy(answer = action.comment.takeIf { action.isOn }) }, reloadsAfter = true) {
                apis.changes.setAnswer(action.comment.id, action.isOn)
                readComments()
            }
        }

        is DiscussionAction.SetLabel -> {
            changes.perform({ it.copy(labels = it.labels.set(action.label, action.isOn)) }) {
                apis.labels.set(discussionId, action.label, action.isOn)
            }
        }
    }
}
