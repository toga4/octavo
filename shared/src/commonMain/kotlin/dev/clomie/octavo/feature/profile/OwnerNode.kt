package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.markdown.readMarkdown
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** GraphQL の `User` と `Organization` を受け取る形。問い合わせには [USER_FIELDS] か [ORGANIZATION_FIELDS] を使う */
@Serializable
internal class OwnerNode(
    @SerialName("__typename") private val type: String,
    private val id: String,
    private val login: String,
    private val avatarUrl: String,
    private val name: String? = null,
    private val pronouns: String? = null,
    private val status: StatusNode? = null,
    private val bioHTML: String? = null,
    private val companyHTML: String? = null,
    private val descriptionHTML: String? = null,
    private val location: String? = null,
    private val websiteUrl: String? = null,
    private val email: String? = null,
    private val twitterUsername: String? = null,
    private val isVerified: Boolean = false,
    private val socialAccounts: Nodes<AccountNode> = Nodes.none(),
    private val followers: CountNode? = null,
    private val following: CountNode? = null,
    private val membersWithRole: CountNode? = null,
    private val organizations: Nodes<ActorNode> = Nodes.none(),
    private val itemShowcase: ShowcaseNode? = null,
    private val repositories: CountNode? = null,
    private val starredRepositories: CountNode? = null,
    private val isViewer: Boolean = false,
    private val viewerIsFollowing: Boolean = false,
) {
    fun toProfile(): Profile {
        val isPerson = type == "User"
        return Profile(
            id,
            Actor(login, avatarUrl, isPerson, hasPage = true),
            name?.ifBlank { null },
            About(
                pronouns = pronouns?.ifBlank { null },
                status = status?.toStatus(),
                bio = readMarkdown((bioHTML ?: descriptionHTML).orEmpty()),
                company = readMarkdown(companyHTML.orEmpty()),
                location = location?.ifBlank { null },
                links = links(),
                isVerified = isVerified,
            ),
            if (isPerson) {
                Crowd.Follows(followers?.totalCount ?: 0, following?.totalCount ?: 0)
            } else {
                Crowd.Members(membersWithRole?.totalCount ?: 0)
            },
            organizations.firstPage().map { it.toActor() },
            Showcase(
                itemShowcase?.hasPinnedItems == true,
                itemShowcase
                    ?.items
                    ?.firstPage()
                    .orEmpty()
                    .map { it.item },
            ),
            Counts(repositories?.totalCount ?: 0, starredRepositories?.totalCount ?: 0),
            isViewer,
            viewerIsFollowing,
        )
    }

    private fun links(): List<ProfileLink> {
        val site =
            websiteUrl?.ifBlank { null }?.let {
                // 利用者は、`https://` を省いて登録できる
                val url = if ("://" in it) it else "https://$it"
                ProfileLink(url.substringAfter("://").removeSuffix("/"), url)
            }
        val mail = email?.ifBlank { null }?.let(ProfileLink::mail)
        val twitter = twitterUsername?.ifBlank { null }?.let { ProfileLink("X @$it", "https://x.com/$it") }
        return listOfNotNull(site, mail, twitter) + socialAccounts.firstPage().map { it.toLink() }
    }

    companion object {
        private const val SHOWCASE =
            "itemShowcase { hasPinnedItems items(first: 6) { ${Nodes.PAGE_INFO} nodes { ${ItemNode.FIELDS} } } }"
        private const val REPOSITORIES = "repositories(ownerAffiliations: [OWNER]) { totalCount }"
        const val USER_FIELDS =
            "id login avatarUrl(size: 256) isViewer viewerIsFollowing name pronouns bioHTML companyHTML " +
                "location websiteUrl status { emojiHTML message indicatesLimitedAvailability } " +
                "socialAccounts(first: 10) { ${Nodes.PAGE_INFO} nodes { provider displayName url } } " +
                "followers { totalCount } following { totalCount } $REPOSITORIES starredRepositories { totalCount } " +
                "organizations(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ActorNode.FIELDS} } } $SHOWCASE"
        const val ORGANIZATION_FIELDS =
            "id login avatarUrl(size: 256) viewerIsFollowing name descriptionHTML location websiteUrl " +
                "twitterUsername isVerified email membersWithRole { totalCount } $REPOSITORIES $SHOWCASE"
    }
}

@Serializable
internal class CountNode(
    val totalCount: Int,
)

@Serializable
internal class StatusNode(
    private val emojiHTML: String? = null,
    private val message: String? = null,
    private val indicatesLimitedAvailability: Boolean = false,
) {
    fun toStatus() =
        ProfileStatus(readMarkdown(emojiHTML.orEmpty()), message?.ifBlank { null }, indicatesLimitedAvailability)
}

@Serializable
internal class AccountNode(
    private val provider: String,
    private val displayName: String,
    private val url: String,
) {
    fun toLink() = ProfileLink(listOfNotNull(Providers[provider], displayName).joinToString(" "), url)
}

@Serializable
internal class ShowcaseNode(
    val hasPinnedItems: Boolean,
    val items: Nodes<ItemNode>,
)

/** 名前だけでは、どのサービスか分からないもの。Web のアイコンの代わりに、名前を付ける */
private val Providers =
    mapOf(
        "BLUESKY" to "Bluesky",
        "FACEBOOK" to "Facebook",
        "INSTAGRAM" to "Instagram",
        "LINKEDIN" to "LinkedIn",
        "MASTODON" to "Mastodon",
        "NPM" to "npm",
        "REDDIT" to "Reddit",
        "THREADS" to "Threads",
        "TWITCH" to "Twitch",
        "TWITTER" to "X",
        "YOUTUBE" to "YouTube",
    )
