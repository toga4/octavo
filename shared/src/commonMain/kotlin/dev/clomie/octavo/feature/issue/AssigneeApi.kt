package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.matches
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Issue の担当者か、その候補 */
data class Assignee(
    val id: String,
    val actor: Actor,
    /** GitHub に登録した名前。登録していなければ null */
    val name: String? = null,
) : Choice {
    override val key get() = id

    override fun matches(word: String) = actor.matches(name, word)
}

internal fun ActorNode.toAssignee() = Assignee(id, toActor(), displayName)

class AssigneeApi(
    private val gitHub: GitHubClient,
) {
    /** 担当者にできる人と bot のうち、名前が [word] に合うもの */
    suspend fun candidates(
        ref: IssueRef,
        word: String,
    ): List<Assignee> =
        gitHub
            .graphql<CandidatesData>(CANDIDATES_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("word", word)
            }.complete()
            .repository.issue.suggestedActors
            .firstPage()
            .map { it.toAssignee() }

    /** [issue] の担当者に、[assignee] を加えるか、外す */
    suspend fun set(
        issue: Issue,
        assignee: Assignee,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "addAssigneesToAssignable" else "removeAssigneesFromAssignable") {
        put("assignableId", issue.id)
        putJsonArray("assigneeIds") { add(assignee.id) }
    }

    private companion object {
        const val CANDIDATES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}word: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                issue(number: ${'$'}number) {
                  suggestedActors(first: 20, query: ${'$'}word) {
                    ${Nodes.PAGE_INFO} nodes { ${ActorNode.PERSON_FIELDS} }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class CandidatesData(
    val repository: CandidatesRepository,
)

@Serializable
private class CandidatesRepository(
    val issue: CandidatesNode,
)

@Serializable
private class CandidatesNode(
    val suggestedActors: Nodes<ActorNode>,
)
