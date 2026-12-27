package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.attribute.AttributeApis
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.pick.ChoiceFinder
import kotlinx.coroutines.CoroutineScope

/** Issue の画面で選ぶ、値の候補を読む */
class IssueChoiceApis(
    val attributes: AttributeApis,
    val originals: OriginalApi,
    val people: PeopleApi,
)

/** Issue の画面で選ぶ、元の Issue とメンションの候補を探す。見つけた候補は、[onChange] に渡す関数で画面の状態に入れる */
internal class IssueFinder(
    ref: IssueRef,
    apis: IssueChoiceApis,
    scope: CoroutineScope,
    onChange: ((IssueUiState) -> IssueUiState) -> Unit,
) {
    private val people = PeopleFinder(ref, apis.people, scope) { people -> onChange { it.copy(people = people) } }

    private val originals =
        ChoiceFinder(scope, search = { word -> apis.originals.candidates(ref, word) }) { choices ->
            onChange { it.copy(originalChoices = choices) }
        }

    fun find(action: IssueAction.Find) =
        when (action) {
            is IssueAction.FindOriginals -> originals.find(action.word)
            is IssueAction.FindPeople -> people.find(action.word)
        }
}
