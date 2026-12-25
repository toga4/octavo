package dev.clomie.octavo.core.mention

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** メンションできる人を GitHub から探す */
class PeopleApi(
    private val gitHub: GitHubClient,
) {
    /** PR の作者・レビュアー・会話に参加した人。同じ人は、いちばん強いかかわりだけを残し、自分を除く */
    suspend fun related(ref: PullRequestRef): List<Person> {
        val data =
            gitHub
                .graphql<RelatedData>(RELATED_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.repo)
                    put("number", ref.number)
                }.complete()
        val pull = data.repository.pullRequest
        val reviewers =
            pull.reviewRequests
                ?.nodes
                .orEmpty()
                .map { it.requestedReviewer } +
                pull.latestOpinionatedReviews
                    ?.nodes
                    .orEmpty()
                    .map { it.author }
        return listOf(
            Person.Role.Author to listOf(pull.author),
            Person.Role.Reviewer to reviewers,
            Person.Role.Participant to pull.participants.nodes,
        ).flatMap { (role, people) -> people.mapNotNull { it?.toPerson(role) } }
            .distinctBy { it.login }
            .filter { it.login != data.viewer.login }
    }

    /** リポジトリでメンションできる人のうち、名前が [word] に合う人 */
    suspend fun search(
        ref: PullRequestRef,
        word: String,
    ): List<Person> =
        gitHub
            .graphql<MentionableData>(MENTIONABLE_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("word", word)
            }.complete()
            .let { data ->
                data.repository.mentionableUsers.nodes
                    .mapNotNull { it.toPerson(role = null) }
                    .filter { it.login != data.viewer.login }
            }

    private companion object {
        // bot とチームには合わず、空の値が返る
        const val PERSON = "... on User { login name avatarUrl(size: 64) }"
        const val RELATED_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              viewer { login }
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  author { $PERSON }
                  participants(first: 50) { nodes { $PERSON } }
                  reviewRequests(first: 50) { nodes { requestedReviewer { $PERSON } } }
                  latestOpinionatedReviews(first: 50) { nodes { author { $PERSON } } }
                }
              }
            }
        """
        const val MENTIONABLE_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}word: String!) {
              viewer { login }
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                mentionableUsers(first: 10, query: ${'$'}word) { nodes { $PERSON } }
              }
            }
        """
    }
}

@Serializable
private class RelatedData(
    val viewer: PersonNode,
    val repository: RelatedRepository,
)

@Serializable
private class RelatedRepository(
    val pullRequest: RelatedPull,
)

@Serializable
private class RelatedPull(
    val author: PersonNode? = null,
    val participants: People<PersonNode>,
    val reviewRequests: People<RequestNode>? = null,
    val latestOpinionatedReviews: People<ReviewNode>? = null,
)

@Serializable
private class RequestNode(
    val requestedReviewer: PersonNode? = null,
)

@Serializable
private class ReviewNode(
    val author: PersonNode? = null,
)

@Serializable
private class MentionableData(
    val viewer: PersonNode,
    val repository: MentionableRepository,
)

@Serializable
private class MentionableRepository(
    val mentionableUsers: People<PersonNode>,
)

@Serializable
private class People<T>(
    val nodes: List<T>,
)

@Serializable
private class PersonNode(
    val login: String? = null,
    private val name: String? = null,
    private val avatarUrl: String? = null,
) {
    fun toPerson(role: Person.Role?) = login?.let { Person(it, name?.ifBlank { null }, avatarUrl, role) }
}
