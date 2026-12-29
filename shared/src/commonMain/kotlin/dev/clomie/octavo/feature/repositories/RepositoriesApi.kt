package dev.clomie.octavo.feature.repositories

import dev.clomie.octavo.core.checks.CheckedRow
import dev.clomie.octavo.core.checks.read
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CheckedCommitNode
import dev.clomie.octavo.core.github.CountNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.github.viewerRepositories
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant

/** 一覧の 1 件 */
data class RepositoryItem(
    val id: String,
    val ref: RepositoryRef,
    val owner: Actor,
    val isPrivate: Boolean,
    /** 最後に push があった時刻。空のリポジトリでは、作った時刻 */
    val pushedAt: Instant,
)

/** 一覧の 1 件のうち、GitHub が返すまでに時間がかかる項目。ブランチは、名前だけでも、まとめて読むと数秒かかる */
data class RepositoryStatus(
    /** 既定のブランチ。空のリポジトリでは null */
    val branch: String?,
    /** [branch] の最新のコミットの CI */
    val checks: CheckSummary,
    /** 最新の Release のタグ */
    val version: String?,
    /** 開いている PR と Issue の数 */
    val pulls: Int,
    val issues: Int,
)

class RepositoriesApi(
    private val gitHub: GitHubClient,
) {
    /** 利用者がかかわるリポジトリと、[pinned] のリポジトリ。最後に push があったものから順に並べる */
    suspend fun list(pinned: List<RepositoryRef>): List<RepositoryItem> {
        val own = gitHub.viewerRepositories<ItemNode>(ItemNode.FIELDS).map { it.toItem() }
        val known = own.map { it.ref }.toSet()
        // ほかの人のリポジトリも、リンクから開いて固定できる
        val others = pinned.filter { it !in known }
        if (others.isEmpty()) return own
        val found = coroutineScope { others.map { async { find(it) } }.awaitAll() }
        return (own + found.filterNotNull()).distinctBy { it.id }.sortedByDescending { it.pushedAt }
    }

    /** 消したか、読めなくなったリポジトリは null にする */
    private suspend fun find(ref: RepositoryRef): RepositoryItem? =
        optional {
            gitHub
                .graphql<ItemData>(ITEM_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.name)
                }.complete()
                .repository
                .toItem()
        }

    /** [ids] のリポジトリの状態を、読めたものから [onRead] に渡す。[known] は、前に読んだ状態を見せているリポジトリである。読めないリポジトリは渡さない */
    suspend fun statuses(
        ids: List<String>,
        known: Set<String>,
        onRead: (Map<String, RepositoryStatus>) -> Unit,
    ) = gitHub
        .graphql<StatusesData>(STATUSES_QUERY) { putJsonArray("ids") { ids.forEach(::add) } }
        .readable
        .nodes
        .filterNotNull()
        .map { it.toRow(gitHub) }
        .read(known, onRead)

    private companion object {
        const val ITEM_QUERY = $$"""
            query($owner: String!, $repo: String!) {
              repository(owner: $owner, name: $repo) { $${ItemNode.FIELDS} }
            }
        """
        const val STATUSES_QUERY = $$"""
            query($ids: [ID!]!) {
              nodes(ids: $ids) {
                ... on Repository {
                  id
                  defaultBranchRef { name target { ... on Commit { $${CheckedCommitNode.FIELDS} } } }
                  latestRelease { tagName }
                  pullRequests(states: OPEN) { totalCount }
                  issues(states: OPEN) { totalCount }
                }
              }
            }
        """
    }
}

@Serializable
private class ItemData(
    val repository: ItemNode,
)

@Serializable
private class ItemNode(
    private val id: String,
    private val name: String,
    private val owner: ActorNode,
    private val isPrivate: Boolean,
    private val pushedAt: Instant? = null,
    private val createdAt: Instant,
) {
    fun toItem(): RepositoryItem {
        val owner = owner.toActor()
        return RepositoryItem(
            id = id,
            ref = RepositoryRef(owner.name, name),
            owner = owner,
            isPrivate = isPrivate,
            pushedAt = pushedAt ?: createdAt,
        )
    }

    companion object {
        const val FIELDS =
            "id name owner { ${ActorNode.FIELDS} } isPrivate pushedAt createdAt"
    }
}

@Serializable
private class StatusesData(
    val nodes: List<StatusNode?>,
)

@Serializable
private class StatusNode(
    val id: String,
    private val defaultBranchRef: BranchNode? = null,
    private val latestRelease: ReleaseNode? = null,
    private val pullRequests: CountNode,
    private val issues: CountNode,
) {
    fun toRow(gitHub: GitHubClient): CheckedRow<RepositoryStatus> {
        val commit = defaultBranchRef?.target
        return CheckedRow(
            id,
            commit?.firstChecks() ?: CheckSummary.of(emptyList()),
            readAllChecks = { commit?.allChecks(gitHub).orEmpty() },
            ::toStatus,
        )
    }

    private fun toStatus(checks: CheckSummary) =
        RepositoryStatus(
            branch = defaultBranchRef?.name,
            checks = checks,
            version = latestRelease?.tagName,
            pulls = pullRequests.totalCount,
            issues = issues.totalCount,
        )
}

@Serializable
private class BranchNode(
    val name: String,
    val target: CheckedCommitNode? = null,
)

@Serializable
private class ReleaseNode(
    val tagName: String,
)
