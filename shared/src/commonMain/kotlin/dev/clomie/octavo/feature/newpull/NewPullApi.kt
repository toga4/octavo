package dev.clomie.octavo.feature.newpull

import dev.clomie.octavo.core.code.BRANCH_PREFIX
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** PR を作るリポジトリ */
data class PullTarget(
    val repository: RepositoryRef,
    val id: String,
    val defaultBranch: String,
    val templates: List<PullTemplate>,
)

/** 作る PR */
data class NewPull(
    /** 取り込む先のブランチ */
    val base: String,
    /** 取り込んでもらうブランチ */
    val head: String,
    val title: String,
    val body: String,
    val isDraft: Boolean,
)

/** PR の本文の雛形 */
data class PullTemplate(
    /** ファイルの名前 */
    val name: String,
    val body: String,
) {
    /** GitHub の Web が、選ばなくても使う雛形 */
    val isDefault: Boolean get() = name.substringBeforeLast('.').equals("pull_request_template", ignoreCase = true)
}

/** 取り込む先のブランチとの違い */
data class BranchComparison(
    /** 取り込む先に無いコミットの数 */
    val commits: Int,
    /** コミットが 1 つだけのときの、そのコミットの文 */
    val message: String? = null,
    /** 同じ 2 つのブランチの、開いている PR。GitHub は、2 つ目を作らせない */
    val pull: PullRequestRef? = null,
) {
    val canCreate: Boolean get() = commits > 0 && pull == null
}

class NewPullApi(
    private val gitHub: GitHubClient,
) {
    private val refs = RefApi(gitHub)

    suspend fun target(repository: RepositoryRef): PullTarget {
        val node =
            gitHub
                .graphql<TargetData>(TARGET_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                }.complete()
                .repository
        return PullTarget(
            repository,
            node.id,
            defaultBranch = node.defaultBranchRef?.name ?: throw GitHubException.Refused("This repository is empty"),
            // GitHub の Web で書いた文の改行は CRLF になる
            templates =
                node.pullRequestTemplates.orEmpty().map {
                    PullTemplate(it.filename.orEmpty(), it.body.orEmpty().replace("\r\n", "\n"))
                },
        )
    }

    /** 利用者が最近 push したブランチのうち、まだ PR の無いもの。新しい順に並べる */
    suspend fun pushedBranches(repository: RepositoryRef): List<String> {
        val data =
            gitHub
                .graphql<PushedData>(PUSHED_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                }.complete()
        val opened =
            data.repository.pullRequests
                .firstPage()
                .filterNot { it.isCrossRepository }
                .map { it.headRefName }
        val activities: List<ActivityNode> =
            gitHub.get(
                "repos",
                repository.owner,
                repository.name,
                "activity",
                query = mapOf("actor" to data.viewer.login, "time_period" to "month", "per_page" to "$PAGE_SIZE"),
            )
        return activities
            .distinctBy { it.ref }
            .filter { it.type != "branch_deletion" && it.ref.startsWith(BRANCH_PREFIX) }
            .map { it.ref.removePrefix(BRANCH_PREFIX) }
            .filterNot { it == data.repository.defaultBranchRef?.name || it in opened }
    }

    /** 名前が [word] に合うブランチ */
    suspend fun branches(
        repository: RepositoryRef,
        word: String,
    ): List<String> = refs.branches(repository, word)

    suspend fun compare(
        repository: RepositoryRef,
        base: String,
        head: String,
    ): BranchComparison {
        val node =
            gitHub
                .graphql<ComparisonData>(COMPARISON_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("baseRef", BRANCH_PREFIX + base)
                    put("headRef", BRANCH_PREFIX + head)
                    put("base", base)
                    put("head", head)
                }.complete()
                .repository
        val comparison = node.ref?.compare ?: throw GitHubException.Refused("The branch $base was not found")
        return BranchComparison(
            comparison.aheadBy,
            message =
                comparison.commits.nodes
                    .singleOrNull()
                    ?.message
                    ?.takeIf { comparison.aheadBy == 1 },
            // fork にある同じ名前のブランチの PR とは、重ならない
            pull =
                node.pullRequests
                    .firstPage()
                    .find { !it.isCrossRepository }
                    ?.let { PullRequestRef(repository.owner, repository.name, it.number) },
        )
    }

    /** PR を作り、その場所を返す */
    suspend fun create(
        target: PullTarget,
        pull: NewPull,
    ): PullRequestRef {
        val created =
            gitHub.mutate<CreatedNode>("createPullRequest", "pullRequest { number }") {
                put("repositoryId", target.id)
                put("baseRefName", pull.base)
                put("headRefName", pull.head)
                put("title", pull.title)
                put("body", pull.body)
                put("draft", pull.isDraft)
            }
        return PullRequestRef(target.repository.owner, target.repository.name, created.pullRequest.number)
    }

    private companion object {
        const val PAGE_SIZE = 100

        const val TARGET_QUERY = $$"""
            query($owner: String!, $repo: String!) {
              repository(owner: $owner, name: $repo) {
                id defaultBranchRef { name }
                pullRequestTemplates { filename body }
              }
            }
        """
        const val PUSHED_QUERY = $$"""
            query($owner: String!, $repo: String!) {
              viewer { login }
              repository(owner: $owner, name: $repo) {
                defaultBranchRef { name }
                pullRequests(states: OPEN, first: 100, orderBy: { field: CREATED_AT, direction: DESC }) {
                  $${Nodes.PAGE_INFO} nodes { headRefName isCrossRepository }
                }
              }
            }
        """
        const val COMPARISON_QUERY = $$"""
            query(
              $owner: String!, $repo: String!,
              $baseRef: String!, $headRef: String!, $base: String!, $head: String!
            ) {
              repository(owner: $owner, name: $repo) {
                ref(qualifiedName: $baseRef) {
                  compare(headRef: $headRef) { aheadBy commits(first: 1) { nodes { message } } }
                }
                pullRequests(states: OPEN, first: 20, baseRefName: $base, headRefName: $head) {
                  $${Nodes.PAGE_INFO} nodes { number isCrossRepository }
                }
              }
            }
        """
    }
}

@Serializable
private class TargetData(
    val repository: TargetNode,
)

@Serializable
private class TargetNode(
    val id: String,
    /** コミットの無いリポジトリでは null */
    val defaultBranchRef: BranchNode? = null,
    val pullRequestTemplates: List<TemplateNode>? = null,
)

@Serializable
private class BranchNode(
    val name: String,
)

@Serializable
private class TemplateNode(
    val filename: String? = null,
    val body: String? = null,
)

@Serializable
private class PushedData(
    val viewer: ViewerNode,
    val repository: PushedRepository,
)

@Serializable
private class ViewerNode(
    val login: String,
)

@Serializable
private class PushedRepository(
    val defaultBranchRef: BranchNode? = null,
    val pullRequests: Nodes<OpenedNode>,
)

@Serializable
private class OpenedNode(
    val headRefName: String,
    val isCrossRepository: Boolean,
)

@Serializable
private class ActivityNode(
    val ref: String,
    @SerialName("activity_type") val type: String,
)

@Serializable
private class ComparisonData(
    val repository: ComparisonRepository,
)

@Serializable
private class ComparisonRepository(
    val ref: BaseNode? = null,
    val pullRequests: Nodes<SamePullNode>,
)

@Serializable
private class BaseNode(
    val compare: ComparisonNode? = null,
)

@Serializable
private class ComparisonNode(
    val aheadBy: Int,
    val commits: ComparedCommits,
)

@Serializable
private class ComparedCommits(
    val nodes: List<MessageNode>,
)

@Serializable
private class MessageNode(
    val message: String,
)

@Serializable
private class SamePullNode(
    val number: Int,
    val isCrossRepository: Boolean,
)

@Serializable
private class CreatedNode(
    val pullRequest: NumberNode,
)

@Serializable
private class NumberNode(
    val number: Int,
)
