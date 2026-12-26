package dev.clomie.octavo.feature.people

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PeopleGroup
import dev.clomie.octavo.core.github.graphql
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
}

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
          ${Nodes.PAGE_INFO} nodes { login name bio avatarUrl(size: 96) viewerIsFollowing }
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
    private val login: String,
    private val name: String? = null,
    private val bio: String? = null,
    private val avatarUrl: String? = null,
    private val viewerIsFollowing: Boolean = false,
) {
    fun toItem() =
        PersonItem(
            Actor(login, avatarUrl, isPerson = true),
            name?.ifBlank { null },
            // 改行を含むことがある
            bio?.trim()?.replace(Spaces, " ")?.ifEmpty { null },
            viewerIsFollowing,
        )
}

private val Spaces = Regex("""\s+""")
