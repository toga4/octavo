package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.delete
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.matches
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** レビューを頼める相手 */
data class Candidate(
    val actor: Actor,
    /** GitHub に登録した名前。登録していないときと、まだ読んでいないときは null */
    val name: String? = null,
) : Choice {
    override val key get() = actor.name

    override fun matches(word: String) = actor.matches(name, word)
}

class ReviewerApi(
    private val gitHub: GitHubClient,
) {
    /**
     * レビューを頼める相手のうち、名前が [word] に合うもの。
     *
     * GitHub が変更とコメントの履歴から選んだ候補・ほかの人・チームの順に並べる。作者は、自分の PR のレビュアーになれない。
     */
    suspend fun candidates(
        ref: PullRequestRef,
        word: String,
    ): List<Candidate> {
        val response =
            gitHub.graphql<CandidatesData>(CANDIDATES_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("word", word)
            }
        val repository = response.readable.repository
        val pull = repository.pullRequest
        val suggested =
            pull.suggestedReviewerActors
                ?.firstPage()
                .orEmpty()
                .map { it.reviewer }
        val people = suggested + repository.collaborators?.firstPage().orEmpty()
        val teams =
            repository.owner.teams
                ?.firstPage()
                .orEmpty()
        val candidates =
            (people + teams)
                .map { Candidate(it.toActor(), it.displayName) }
                .distinctBy { it.actor.name }
                .filter { it.actor.name != pull.author?.toActor()?.name }
        // チームだけを読めないことがあるため、1 人でも見つかれば見せる
        val error = response.error
        if (candidates.isEmpty() && error != null) throw GitHubException.Refused(error)
        return candidates
    }

    /** [pull] のレビューを、[reviewer] に頼む。レビューを終えた人には、もう一度頼む */
    suspend fun request(
        pull: Pull,
        reviewer: Actor,
    ) = gitHub.mutate("requestReviewsByLogin") {
        put("pullRequestId", pull.id)
        val field =
            when {
                reviewer.isTeam -> "teamSlugs"
                reviewer.isPerson -> "userLogins"
                else -> "botLogins"
            }
        putJsonArray(field) { add(if (reviewer.isTeam) reviewer.name else reviewer.restLogin) }
        // false にすると、GitHub はほかの依頼を取り消す
        put("union", true)
    }

    /**
     * [reviewer] への依頼を取り消す。
     *
     * GraphQL には 1 人だけを取り消す mutation が無く、残す人をすべて送ることになる。
     * 読む権限の無いチームへの依頼まで消さないように、REST API を使う。
     */
    suspend fun cancel(
        pull: Pull,
        reviewer: Actor,
    ) = gitHub.delete(
        "repos",
        pull.ref.owner,
        pull.ref.repo,
        "pulls",
        "${pull.ref.number}",
        "requested_reviewers",
        body =
            buildJsonObject {
                putJsonArray("reviewers") { if (!reviewer.isTeam) add(reviewer.restLogin) }
                putJsonArray("team_reviewers") { if (reviewer.isTeam) add(reviewer.name.substringAfter('/')) }
            },
    )

    /** 依頼を受け付ける API での名前。GraphQL の `login` と違い、bot には `[bot]` を付ける */
    private val Actor.restLogin get() = if (isPerson) name else "$name[bot]"

    private companion object {
        const val CANDIDATES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}word: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                collaborators(first: 20, query: ${'$'}word) { ${Nodes.PAGE_INFO} nodes { ${ActorNode.USER_FIELDS} } }
                owner {
                  ... on Organization {
                    teams(first: 10, query: ${'$'}word) {
                      ${Nodes.PAGE_INFO} nodes { __typename combinedSlug name avatarUrl(size: 64) }
                    }
                  }
                }
                pullRequest(number: ${'$'}number) {
                  author { ${ActorNode.FIELDS} }
                  suggestedReviewerActors(first: 10, query: ${'$'}word) {
                    ${Nodes.PAGE_INFO} nodes { reviewer { ${ActorNode.PERSON_FIELDS} } }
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
    val collaborators: Nodes<ActorNode>? = null,
    val owner: TeamsNode,
    val pullRequest: SuggestionsNode,
)

@Serializable
private class TeamsNode(
    val teams: Nodes<ActorNode>? = null,
)

@Serializable
private class SuggestionsNode(
    val author: ActorNode? = null,
    val suggestedReviewerActors: Nodes<SuggestionNode>? = null,
)

@Serializable
private class SuggestionNode(
    val reviewer: ActorNode,
)
