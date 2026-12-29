package dev.clomie.octavo.feature.branches

import dev.clomie.octavo.core.code.BRANCH_PREFIX
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.WRITERS
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant

/** リポジトリのブランチを読み、作り、消す */
class BranchesApi(
    private val gitHub: GitHubClient,
) {
    private val refs = RefApi(gitHub)

    /** 名前が [word] に合うブランチ。GitHub は、ブランチを名前の順にしか並べないため、すべてを読んでから並べ直す */
    suspend fun list(
        repository: RepositoryRef,
        word: String,
    ): BranchList {
        val first = page(repository, word, after = null)
        val node = first.repository
        val default = node.defaultBranchRef?.name ?: throw GitHubException.Refused("This repository is empty")
        val found = node.refs.firstPage().toMutableList()
        var next = node.refs.next
        while (next != null && found.size < MAX_BRANCHES) {
            val refs = page(repository, word, next).repository.refs
            found += refs.firstPage()
            next = refs.next
        }
        return BranchList(
            node.id,
            default,
            first.viewer.login,
            canWrite = !node.isArchived && node.viewerPermission in WRITERS,
            branches =
                found
                    .mapNotNull { it.toBranch(default) }
                    .sortedWith(compareByDescending(Branch::isDefault).thenByDescending(Branch::committedAt)),
            word,
            isCut = next != null,
        )
    }

    private suspend fun page(
        repository: RepositoryRef,
        word: String,
        after: String?,
    ): BranchesData =
        gitHub
            .graphql<BranchesData>(BRANCHES_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
                put("word", word)
                put("after", after)
            }.complete()

    /** [ids] のブランチの詳細を、ID ごとに返す。[default] は、比べる相手になる既定のブランチである */
    suspend fun details(
        repository: RepositoryRef,
        ids: List<String>,
        default: String,
    ): Map<String, BranchDetail> =
        gitHub
            .graphql<DetailsData>(DETAILS_QUERY) {
                putJsonArray("ids") { ids.forEach(::add) }
                put("default", default)
            }.readable
            .nodes
            .filterNotNull()
            .associate { it.id to it.toDetail(repository) }

    /** [source] の先端から、新しいブランチを作る */
    suspend fun create(
        repository: RepositoryRef,
        repositoryId: String,
        name: String,
        source: String,
    ) {
        val tip =
            gitHub
                .graphql<TipData>(TIP_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("branch", BRANCH_PREFIX + source)
                }.complete()
                .repository.ref ?: throw GitHubException.Refused("The branch $source was not found")
        refs.create(repositoryId, name, tip.target.oid)
    }

    /**
     * ブランチを消す。
     *
     * GitHub は、このブランチから作った PR と、このブランチに取り込む PR が開いていれば、どちらも閉じる。
     * 一覧を読んだ後に開いた PR も閉じないように、消す直前に確かめる。
     */
    suspend fun delete(
        repository: RepositoryRef,
        branch: Branch,
    ) {
        val node =
            gitHub
                .graphql<UsesData>(USES_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("name", branch.name)
                    put("branch", BRANCH_PREFIX + branch.name)
                }.complete()
                .repository
        val from =
            node.ref
                ?.associatedPullRequests
                ?.value
                ?.number
        val into = node.pullRequests.value?.number
        if (from != null) throw GitHubException.Refused("Can't delete: #$from is open from this branch")
        if (into != null) throw GitHubException.Refused("Can't delete: #$into is open into this branch")
        refs.delete(branch.id)
    }

    private companion object {
        /** 読む数の上限。GitHub は 1 回に 100 件までしか返さないため、続けて読むと、件数に応じて待たせる */
        const val MAX_BRANCHES = 500
        const val BRANCHES_QUERY = $$"""
            query($owner: String!, $repo: String!, $word: String!, $after: String) {
              viewer { login }
              repository(owner: $owner, name: $repo) {
                id viewerPermission isArchived defaultBranchRef { name }
                refs(refPrefix: "refs/heads/", first: 100, after: $after, query: $word) {
                  $${Nodes.PAGE_INFO}
                  nodes { id name target { ... on Commit { committedDate author { $${GitActorNode.FIELDS} } } } }
                }
              }
            }
        """

        /** 一覧のブランチを base にして比べるため、既定のブランチが進んでいる数が `aheadBy` になる */
        const val DETAILS_QUERY = $$"""
            query($ids: [ID!]!, $default: String!) {
              nodes(ids: $ids) {
                ... on Ref {
                  id target { oid }
                  compare(headRef: $default) { aheadBy behindBy }
                  open: associatedPullRequests(last: 1, states: OPEN) { nodes { $${PullNode.FIELDS} } }
                  latest: associatedPullRequests(last: 1, orderBy: { field: CREATED_AT, direction: ASC }) {
                    nodes { $${PullNode.FIELDS} }
                  }
                }
              }
            }
        """
        const val TIP_QUERY = $$"""
            query($owner: String!, $repo: String!, $branch: String!) {
              repository(owner: $owner, name: $repo) { ref(qualifiedName: $branch) { target { oid } } }
            }
        """
        const val USES_QUERY = $$"""
            query($owner: String!, $repo: String!, $name: String!, $branch: String!) {
              repository(owner: $owner, name: $repo) {
                ref(qualifiedName: $branch) {
                  associatedPullRequests(last: 1, states: OPEN) { nodes { $${PullNode.FIELDS} } }
                }
                pullRequests(last: 1, states: OPEN, baseRefName: $name) { nodes { $${PullNode.FIELDS} } }
              }
            }
        """
    }
}

@Serializable
private class BranchesData(
    val viewer: ViewerNode,
    val repository: RepositoryNode,
)

@Serializable
private class ViewerNode(
    val login: String,
)

@Serializable
private class RepositoryNode(
    val id: String,
    val viewerPermission: String? = null,
    val isArchived: Boolean = false,
    val defaultBranchRef: NameNode? = null,
    val refs: Nodes<BranchNode> = Nodes.none(),
)

@Serializable
private class NameNode(
    val name: String,
)

@Serializable
private class BranchNode(
    private val id: String,
    private val name: String,
    private val target: CommitNode? = null,
) {
    /** ブランチは、いつもコミットを指す */
    fun toBranch(default: String): Branch? {
        val date = target?.committedDate ?: return null
        return Branch(id, name, target.author?.toActor() ?: Actor.Ghost, date, isDefault = name == default)
    }
}

@Serializable
private class CommitNode(
    val committedDate: Instant? = null,
    val author: GitActorNode? = null,
)

@Serializable
private class DetailsData(
    val nodes: List<DetailNode?>,
)

@Serializable
private class DetailNode(
    val id: String,
    private val target: TargetNode? = null,
    private val compare: ComparisonNode? = null,
    private val open: Last<PullNode>,
    private val latest: Last<PullNode>,
) {
    fun toDetail(repository: RepositoryRef): BranchDetail {
        val pull = open.value ?: latest.value
        return BranchDetail(
            ahead = compare?.behindBy ?: 0,
            behind = compare?.aheadBy ?: 0,
            pull?.toPull(repository),
            isMerged = pull?.mergedCommit != null && pull.mergedCommit == target?.oid,
        )
    }
}

@Serializable
private class ComparisonNode(
    val aheadBy: Int,
    val behindBy: Int,
)

@Serializable
private class PullNode(
    val number: Int,
    private val state: String,
    private val isDraft: Boolean,
    private val headRefOid: String,
) {
    /** マージした PR の、最後のコミット。マージした後に push したコミットは、PR に入らない */
    val mergedCommit: String? get() = headRefOid.takeIf { state == "MERGED" }

    fun toPull(repository: RepositoryRef) =
        BranchPull(PullRequestRef(repository.owner, repository.name, number), PullState.of(state, isDraft))

    companion object {
        const val FIELDS = "number state isDraft headRefOid"
    }
}

@Serializable
private class TipData(
    val repository: TipRepository,
)

@Serializable
private class TipRepository(
    val ref: TipRef? = null,
)

@Serializable
private class TipRef(
    val target: TargetNode,
)

@Serializable
private class TargetNode(
    val oid: String,
)

@Serializable
private class UsesData(
    val repository: UsesRepository,
)

@Serializable
private class UsesRepository(
    val ref: UsesRef? = null,
    val pullRequests: Last<PullNode>,
)

@Serializable
private class UsesRef(
    val associatedPullRequests: Last<PullNode>,
)
