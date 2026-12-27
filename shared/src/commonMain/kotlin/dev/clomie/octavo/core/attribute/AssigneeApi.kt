package dev.clomie.octavo.core.attribute

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.matches
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** PR か Issue の担当者か、その候補 */
data class Assignee(
    val id: String,
    val actor: Actor,
    /** GitHub に登録した名前。登録していなければ null */
    val name: String? = null,
) : Choice {
    override val key get() = id

    override fun matches(word: String) = actor.matches(name, word)
}

private fun ActorNode.toAssignee() = Assignee(id, toActor(), displayName)

/** PR か Issue に付いた担当者か、その候補。担当者は 10 人までしか付けられず、候補は名前で絞るため、続きを読まない */
fun Nodes<ActorNode>?.toAssignees(): List<Assignee> = this?.firstPage().orEmpty().map { it.toAssignee() }

class AssigneeApi(
    private val gitHub: GitHubClient,
) {
    /** 担当者にできる人と bot のうち、名前が [word] に合うもの */
    suspend fun candidates(
        ref: TrackedRef,
        word: String,
    ): List<Assignee> =
        gitHub
            .graphql<CandidatesData>(CANDIDATES_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("word", word)
            }.complete()
            .repository.issueOrPullRequest.suggestedActors
            .toAssignees()

    /** PR か Issue [itemId] の担当者に、[assignee] を加えるか、外す */
    suspend fun set(
        itemId: String,
        assignee: Assignee,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "addAssigneesToAssignable" else "removeAssigneesFromAssignable") {
        put("assignableId", itemId)
        putJsonArray("assigneeIds") { add(assignee.id) }
    }

    private companion object {
        const val CANDIDATES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}word: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                issueOrPullRequest(number: ${'$'}number) {
                  ... on Assignable {
                    suggestedActors(first: 20, query: ${'$'}word) {
                      ${Nodes.PAGE_INFO} nodes { ${ActorNode.PERSON_FIELDS} }
                    }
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
    val issueOrPullRequest: CandidatesNode,
)

@Serializable
private class CandidatesNode(
    val suggestedActors: Nodes<ActorNode>,
)
