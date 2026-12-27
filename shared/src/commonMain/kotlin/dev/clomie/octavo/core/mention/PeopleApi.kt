package dev.clomie.octavo.core.mention

import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** メンションできる人を GitHub から探す */
class PeopleApi(
    private val gitHub: GitHubClient,
) {
    /** 作者・レビュアー・担当者・会話に参加した人。同じ人は、いちばん強いかかわりだけを残し、自分を除く */
    suspend fun related(ref: ItemRef): List<Person> {
        val data =
            gitHub
                .graphql<RelatedData>(if (ref is DiscussionRef) DISCUSSION_QUERY else RELATED_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.repo)
                    put("number", ref.number)
                }.complete()
        val item = data.repository.item
        val reviewers =
            item.reviewRequests
                ?.nodes
                .orEmpty()
                .map { it.requestedReviewer } +
                item.latestOpinionatedReviews
                    ?.nodes
                    .orEmpty()
                    .map { it.author }
        return listOf(
            item.authorRole to listOf(item.author),
            Person.Role.Reviewer to reviewers,
            Person.Role.Assignee to item.assignees?.nodes.orEmpty(),
            Person.Role.Participant to item.participants?.nodes.orEmpty(),
            Person.Role.Participant to
                item.comments
                    ?.nodes
                    .orEmpty()
                    .map { it.author },
        ).flatMap { (role, people) -> people.mapNotNull { it?.toPerson(role) } }
            .distinctBy { it.login }
            .filter { it.login != data.viewer.login }
    }

    /** [repository] でメンションできる人のうち、名前が [word] に合う人 */
    suspend fun search(
        repository: RepositoryRef,
        word: String,
    ): List<Person> =
        gitHub
            .graphql<MentionableData>(MENTIONABLE_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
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
                item: issueOrPullRequest(number: ${'$'}number) {
                  __typename
                  ... on PullRequest {
                    author { $PERSON }
                    participants(first: 50) { nodes { $PERSON } }
                    reviewRequests(first: 50) { nodes { requestedReviewer { $PERSON } } }
                    latestOpinionatedReviews(first: 50) { nodes { author { $PERSON } } }
                  }
                  ... on Issue {
                    author { $PERSON }
                    participants(first: 50) { nodes { $PERSON } }
                    assignees(first: 50) { nodes { $PERSON } }
                  }
                }
              }
            }
        """

        /** GitHub は、Discussion に参加した人の一覧を返さない */
        const val DISCUSSION_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              viewer { login }
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                item: discussion(number: ${'$'}number) {
                  __typename
                  author { $PERSON }
                  comments(last: 50) { nodes { author { $PERSON } } }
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
    val item: RelatedItem,
)

@Serializable
private class RelatedItem(
    @SerialName("__typename") private val type: String,
    val author: PersonNode? = null,
    /** PR と Issue だけが持つ */
    val participants: People<PersonNode>? = null,
    /** Discussion だけが持つ */
    val comments: People<AuthoredNode>? = null,
    val reviewRequests: People<RequestNode>? = null,
    val latestOpinionatedReviews: People<AuthoredNode>? = null,
    val assignees: People<PersonNode>? = null,
) {
    val authorRole: Person.Role
        get() =
            when (type) {
                "PullRequest" -> Person.Role.PullAuthor
                "Discussion" -> Person.Role.DiscussionAuthor
                else -> Person.Role.IssueAuthor
            }
}

@Serializable
private class RequestNode(
    val requestedReviewer: PersonNode? = null,
)

@Serializable
private class AuthoredNode(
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
