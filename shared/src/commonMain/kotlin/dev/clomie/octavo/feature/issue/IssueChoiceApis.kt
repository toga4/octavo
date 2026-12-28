package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.attribute.AttributeApis
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.relation.RelationApis
import kotlinx.coroutines.CoroutineScope

/** Issue の画面で選ぶ値の候補を読み、選んだものを送る */
class IssueChoiceApis(
    val attributes: AttributeApis,
    val relations: RelationApis,
    val controls: ItemControlApi,
    val projects: ProjectItemApi,
    val moves: IssueMoveApi,
    val people: PeopleApi,
)

/** Issue の画面で選ぶ、つなぐ Issue と PR・メンションの候補を探す。見つけた候補は、[onChange] に渡す関数で画面の状態に入れる */
internal class IssueFinder(
    ref: IssueRef,
    apis: IssueChoiceApis,
    scope: CoroutineScope,
    onChange: ((IssueUiState) -> IssueUiState) -> Unit,
) {
    private val people = PeopleFinder(ref, apis.people, scope) { people -> onChange { it.copy(people = people) } }

    private val issues =
        ChoiceFinder(scope, search = { word -> apis.relations.issues.candidates(ref, word) }) { choices ->
            onChange { it.copy(issueChoices = choices) }
        }

    private val pulls =
        ChoiceFinder(scope, search = { word -> apis.relations.pulls.candidates(ref, word) }) { choices ->
            onChange { it.copy(pullChoices = choices) }
        }

    private val targets =
        ChoiceFinder(scope, search = { apis.moves.targets(ref.repository) }) { choices ->
            onChange { it.copy(targetChoices = choices) }
        }

    fun find(action: IssueAction.Find) =
        when (action) {
            is IssueAction.FindIssues -> issues.find(action.word)
            is IssueAction.FindPulls -> pulls.find(action.word)
            IssueAction.FindTargets -> targets.find(word = "")
            is IssueAction.FindPeople -> people.find(action.word)
        }
}
