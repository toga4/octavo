package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CheckedCommitNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.UserNode
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.github.path
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.put

class OverviewApi(
    private val gitHub: GitHubClient,
) {
    suspend fun load(repository: RepositoryRef): Overview =
        gitHub
            .graphql<OverviewData>(OVERVIEW_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
            }.readable
            .repository
            .toOverview(repository)

    /** 1 つを読めなくても、ほかのものは見せる */
    suspend fun credits(repository: RepositoryRef): OverviewCredits =
        coroutineScope {
            val contributors = async { optional { contributors(repository) }.orEmpty() }
            val license = async { optional { gitHub.get<LicenseFileNode>(repository.path("license")).toLicense() } }
            OverviewCredits(contributors.await(), license.await())
        }

    suspend fun details(
        repository: RepositoryRef,
        commit: LatestCommit,
    ): OverviewDetails {
        val data =
            gitHub
                .graphql<DetailsData>(DETAILS_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("commit", commit.id)
                }.readable
        return OverviewDetails(
            checks = data.commit?.let { CheckSummary.of(it.allChecks(gitHub)) },
            commits = data.counted?.history?.totalCount,
            branches = data.repository?.refs?.totalCount,
            releases = data.repository?.releases?.totalCount,
        )
    }

    /**
     * コミットの多い人。とても大きいリポジトリでは、GitHub が一覧を返さず、失敗する。
     *
     * 人数は読まない。GitHub は、最初の 500 個のメールアドレスだけを利用者に結び付けるため、大きいリポジトリでは実際より少なく数える。
     */
    private suspend fun contributors(repository: RepositoryRef): List<Actor> =
        gitHub
            .get<List<UserNode>>(repository.path("contributors"), mapOf("per_page" to "$MAX_PEOPLE"))
            .map { it.toActor() }

    suspend fun setStarred(
        overview: Overview,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "addStar" else "removeStar") { put("starrableId", overview.id) }

    private companion object {
        /** 幅が 360 dp の画面に並ぶ数 */
        const val MAX_PEOPLE = 8
        const val OVERVIEW_QUERY = $$"""
            query($owner: String!, $repo: String!) {
              repository(owner: $owner, name: $repo) { $${OverviewNode.FIELDS} }
            }
        """

        /** 最新のコミットは、[OVERVIEW_QUERY] で読んだものを指す。読み直すと、間に push があったときに、別のコミットになる */
        const val DETAILS_QUERY = $$"""
            query($owner: String!, $repo: String!, $commit: ID!) {
              repository(owner: $owner, name: $repo) { releases { totalCount } refs(refPrefix: "refs/heads/") { totalCount } }
              commit: node(id: $commit) { ... on Commit { $${CheckedCommitNode.FIELDS} } }
              counted: node(id: $commit) { ... on Commit { history { totalCount } } }
            }
        """
    }
}
