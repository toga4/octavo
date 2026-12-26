package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.Serializable

/** GraphQL の `ContributionsCollection` を受け取る形。問い合わせには [FIELDS] を使う */
@Serializable
internal class ActivityNode(
    private val restrictedContributionsCount: Int,
    private val totalCommitContributions: Int,
    private val totalPullRequestContributions: Int,
    private val totalIssueContributions: Int,
    private val totalPullRequestReviewContributions: Int,
    private val commitContributionsByRepository: List<PlaceNode>,
    private val pullRequestContributionsByRepository: List<PlaceNode>,
    private val issueContributionsByRepository: List<PlaceNode>,
    private val pullRequestReviewContributionsByRepository: List<PlaceNode>,
    private val repositoryContributions: CreatedNode,
) {
    fun toActivity(
        login: String,
        month: ActiveMonth,
    ): MonthActivity {
        fun search(
            type: String,
            condition: String,
        ) = { place: String ->
            val query = "repo:$place $condition"
            "https://github.com/search?type=$type&q=${query.encodeURLParameter()}"
        }
        val created = "author:$login created:${month.first}..${month.last}"
        val groups =
            listOf(
                ActivityGroup(
                    ActivityKind.Commit,
                    totalCommitContributions,
                    commitContributionsByRepository.map { it.toPlace() },
                ),
                ActivityGroup(
                    ActivityKind.Repository,
                    repositoryContributions.totalCount,
                    repositoryContributions.nodes.mapNotNull { it?.repository?.toPlace(count = null) },
                ),
                ActivityGroup(
                    ActivityKind.Pull,
                    totalPullRequestContributions,
                    pullRequestContributionsByRepository.map { it.toPlace(search("pullrequests", created)) },
                ),
                ActivityGroup(
                    ActivityKind.Review,
                    totalPullRequestReviewContributions,
                    pullRequestReviewContributionsByRepository.map {
                        // 検索では、レビューした日で絞れない
                        it.toPlace(search("pullrequests", "reviewed-by:$login"))
                    },
                ),
                ActivityGroup(
                    ActivityKind.Issue,
                    totalIssueContributions,
                    issueContributionsByRepository.map { it.toPlace(search("issues", created)) },
                ),
            )
        return MonthActivity(month, groups.filter { it.total > 0 }, restrictedContributionsCount)
    }

    companion object {
        private const val REPOSITORY = "repository { nameWithOwner url }"
        private const val PULL = "pullRequest { number title url pullState: state isDraft }"
        const val FIELDS =
            "restrictedContributionsCount totalCommitContributions totalPullRequestContributions " +
                "totalIssueContributions totalPullRequestReviewContributions " +
                "commitContributionsByRepository(maxRepositories: 25) { $REPOSITORY contributions { totalCount } } " +
                "pullRequestContributionsByRepository(maxRepositories: 25) " +
                "{ $REPOSITORY contributions(first: 10) { totalCount nodes { $PULL } } } " +
                "issueContributionsByRepository(maxRepositories: 25) " +
                "{ $REPOSITORY contributions(first: 10) " +
                "{ totalCount nodes { issue { number title url issueState: state stateReason } } } } " +
                "pullRequestReviewContributionsByRepository(maxRepositories: 25) " +
                "{ $REPOSITORY contributions(first: 10) { totalCount nodes { $PULL } } } " +
                "repositoryContributions(first: 25) { totalCount nodes { $REPOSITORY } }"
    }
}

/** リポジトリごとの活動 */
@Serializable
internal class PlaceNode(
    private val repository: PlaceRepository,
    private val contributions: PlaceContributions,
) {
    /** [searchUrl] は、リポジトリの名前から、同じ活動を GitHub で探す URL を作る */
    fun toPlace(searchUrl: ((String) -> String)? = null): ActivityPlace {
        val items = contributions.nodes.mapNotNull { (it?.pullRequest ?: it?.issue)?.toItem() }
        return repository
            .toPlace(contributions.totalCount)
            .copy(items = items, restUrl = searchUrl?.invoke(repository.nameWithOwner))
    }
}

@Serializable
internal class PlaceRepository(
    val nameWithOwner: String,
    private val url: String,
) {
    fun toPlace(count: Int?) = ActivityPlace(nameWithOwner, url, count)
}

@Serializable
internal class PlaceContributions(
    val totalCount: Int,
    val nodes: List<ContributionNode?> = emptyList(),
)

@Serializable
internal class ContributionNode(
    val pullRequest: ActivityItemNode? = null,
    val issue: ActivityItemNode? = null,
)

@Serializable
internal class CreatedNode(
    val totalCount: Int,
    val nodes: List<CreatedRepository?> = emptyList(),
)

@Serializable
internal class CreatedRepository(
    val repository: PlaceRepository,
)

/** PR か Issue。`state` は型が違い、同じ名前では問い合わせられない */
@Serializable
internal class ActivityItemNode(
    private val number: Int,
    private val title: String,
    private val url: String,
    private val pullState: String? = null,
    private val isDraft: Boolean = false,
    private val issueState: String? = null,
    private val stateReason: String? = null,
) {
    fun toItem(): ActivityItem {
        if (pullState == null) {
            return ActivityItem(number, title, url, IssueStatus.of(issueState.orEmpty(), stateReason)::look)
        }
        val state = PullState.of(pullState, isDraft)
        return ActivityItem(number, title, url) { StateLook(state.name, state.glyph, state.color(it)) }
    }
}
