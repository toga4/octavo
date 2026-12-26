package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.pick.ChoiceFinder
import kotlinx.coroutines.CoroutineScope

/** Issue の画面で選ぶ、値の候補を読む */
class IssueChoiceApis(
    val assignees: AssigneeApi,
    val labels: LabelApi,
    val originals: OriginalApi,
    val people: PeopleApi,
)

/** Issue の画面で選ぶ、値の候補を探す。見つけた候補は、[onChange] に渡す関数で画面の状態に入れる */
internal class IssueFinder(
    ref: IssueRef,
    apis: IssueChoiceApis,
    scope: CoroutineScope,
    onChange: ((IssueUiState) -> IssueUiState) -> Unit,
) {
    private val people = PeopleFinder(ref, apis.people, scope) { people -> onChange { it.copy(people = people) } }

    private val assignees =
        ChoiceFinder(scope, search = { word -> apis.assignees.candidates(ref, word) }) { choices ->
            onChange { it.copy(assigneeChoices = choices) }
        }

    private val labels =
        ChoiceFinder(scope, search = { apis.labels.all(ref.repository) }) { choices ->
            onChange { it.copy(labelChoices = choices) }
        }

    private val originals =
        ChoiceFinder(scope, search = { word -> apis.originals.candidates(ref, word) }) { choices ->
            onChange { it.copy(originalChoices = choices) }
        }

    fun find(action: IssueAction.Find) =
        when (action) {
            is IssueAction.FindOriginals -> originals.find(action.word)
            is IssueAction.FindPeople -> people.find(action.word)
            is IssueAction.FindAssignees -> assignees.find(action.word)
            IssueAction.FindLabels -> labels.find(word = "")
        }
}
