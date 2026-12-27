package dev.clomie.octavo.feature.people

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.github.SearchTarget
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.searchPage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 一覧に並べる人 */
data class PersonItem(
    val actor: Actor,
    /** 本人が登録した名前 */
    val name: String?,
    val bio: String?,
    /** ログインしている利用者がフォローしている */
    val isFollowed: Boolean,
)

/** 利用者と organization につながる人の一覧を読む */
class CrowdApi(
    private val gitHub: GitHubClient,
) {
    /** [group] の、[after] の次の 50 人 */
    suspend fun page(
        login: String,
        group: PeopleGroup,
        after: String?,
    ): Nodes<PersonItem> =
        gitHub
            .graphql<CrowdData>(group.query) {
                put("login", login)
                put("after", after)
            }.complete()
            .owner
            .people
            .map { it.toItem() }

    /** 検索の [query] に合う利用者と organization のうち、[after] の次のページ */
    suspend fun search(
        query: String,
        after: String?,
    ): FoundPage<PersonItem> =
        gitHub.searchPage<PersonNode>(query, FOUND_FIELDS, after, SearchTarget.People).map { it.toItem() }

    private companion object {
        const val FOUND_FIELDS =
            "__typename ... on User { $PERSON_FIELDS bio } ... on Organization { $PERSON_FIELDS bio: description }"
    }
}

private const val PERSON_FIELDS = "login name avatarUrl(size: 96) viewerIsFollowing"

private val PeopleGroup.query: String
    get() =
        when (this) {
            PeopleGroup.Followers -> queryOf("user", "followers")
            PeopleGroup.Following -> queryOf("user", "following")
            PeopleGroup.Members -> queryOf("organization", "membersWithRole")
        }

private fun queryOf(
    owner: String,
    field: String,
) = """
    query(${'$'}login: String!, ${'$'}after: String) {
      owner: $owner(login: ${'$'}login) {
        people: $field(first: 50, after: ${'$'}after) {
          ${Nodes.PAGE_INFO} nodes { $PERSON_FIELDS bio }
        }
      }
    }
"""

@Serializable
private class CrowdData(
    val owner: CrowdOwner,
)

@Serializable
private class CrowdOwner(
    val people: Nodes<PersonNode>,
)

@Serializable
private class PersonNode(
    /** 人しか無い一覧では読まない */
    @SerialName("__typename") private val type: String = "User",
    private val login: String,
    private val name: String? = null,
    private val bio: String? = null,
    private val avatarUrl: String? = null,
    private val viewerIsFollowing: Boolean = false,
) {
    fun toItem() =
        PersonItem(
            Actor(login, avatarUrl, isPerson = type == "User"),
            name?.ifBlank { null },
            // 改行を含むことがある
            bio?.trim()?.replace(Spaces, " ")?.ifEmpty { null },
            viewerIsFollowing,
        )
}

private val Spaces = Regex("""\s+""")
