package dev.clomie.octavo.feature.run

import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunNode
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.jobs
import dev.clomie.octavo.core.download.RemoteFile
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.HeldRun
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Duration
import kotlin.time.Instant

/** ワークフローの 1 回の実行 */
data class Run(
    val ref: RunRef,
    val workflow: String,
    val number: Int,
    /** 見せている回。動かし直すと 1 増える */
    val attempt: Int,
    /** 最後の回 */
    val lastAttempt: Int,
    val title: String,
    val state: RunState,
    val actor: Actor,
    val sha: String,
    val branch: String?,
    /** [branch] のあるリポジトリの、`owner/name` の形の名前。fork からの PR では、fork である */
    val headRepository: String? = null,
    /** この回が始まった時刻 */
    val startedAt: Instant,
    val jobs: List<Job>,
    /** 実行したときのワークフローのファイル。無ければ null */
    val file: CodePlace? = null,
    /** 人の承認を待っていて、ジョブをまだ作っていない */
    val isHeld: Boolean = false,
) {
    /** 最後の回が、承認を待っている */
    val awaitsApproval: Boolean get() = isHeld && attempt == lastAttempt

    /** 始まっていて、まだ終わっていない。承認を待っている実行を、GitHub は取り消せない */
    val canCancel: Boolean get() = state.isActive && !isHeld

    /** 最後の回が終わっていて、動かし直せる */
    val canRerun: Boolean get() = !state.isActive && attempt == lastAttempt

    /** 最後の回のジョブが、公開の承認か、決めた時間が経つのを待っている */
    val isWaiting: Boolean get() = attempt == lastAttempt && jobs.any { it.state == RunState.Waiting }

    val failed: List<Job> get() = jobs.filter { it.state == RunState.Failed }

    /** この回で動いたジョブ。失敗したジョブだけを動かし直した回は、前の回で成功したジョブも [jobs] に含む */
    internal val ran: List<Job>
        get() = jobs.filter { it.startedAt != null && it.state != RunState.Skipped && it.startedAt >= startedAt }

    /** この回が始まってから、最後のジョブが終わるまでの時間。動いているジョブがあれば、[now] までの時間。まだ何も動いていなければ null */
    fun elapsed(now: Instant): Duration? = ran.maxOfOrNull { it.completedAt ?: now }?.let { it - startedAt }
}

/** 実行したコミットの PR */
data class RunPull(
    val ref: PullRequestRef,
    val title: String,
    val state: PullState,
    /** PR の最新のコミットを実行した。違えば、PR の差分は、実行したコードと行がずれている */
    val isLatest: Boolean,
    /** 承認を待っている実行を、見ている人が承認できる */
    val canApprove: Boolean = false,
)

/** 失敗の原因として見せない、ジョブへの注意 */
data class RunNotice(
    val message: String,
    /** 同じ注意が付いたジョブの名前 */
    val jobs: List<String>,
)

/** 実行が残したファイル。GitHub は、決めた日数が経つと消す */
data class Artifact(
    val id: Long,
    val name: String,
    val bytes: Long,
    val expiresAt: Instant?,
    /** GitHub が中身を消し、名前だけが残っている */
    val isExpired: Boolean,
) {
    /** [repository] に置いた、この成果物。複数のファイルは、GitHub が zip にまとめる */
    fun toFile(repository: RepositoryRef) =
        RemoteFile(
            key = "artifact:$id",
            path = listOf("repos", repository.owner, repository.name, "actions", "artifacts", "$id", "zip"),
            name = "$name.zip",
        )
}

class RunApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 一覧などで読んだ、[ref] の題名 */
    fun knownTitle(ref: RunRef): String? = gitHub.titles[ref.url]

    /** [attempt] 回目の実行を読む。null なら、最後の回を読む */
    suspend fun load(
        ref: RunRef,
        attempt: Int?,
    ): Run =
        coroutineScope {
            val jobs = async { gitHub.jobs(ref, attempt) }
            val past = attempt?.let { async { gitHub.get<RunNode>(ref.path + listOf("attempts", "$it")) } }
            val last = gitHub.get<RunNode>(ref.path)
            val run = past?.await() ?: last
            Run(
                ref = ref,
                workflow = run.name.orEmpty(),
                number = run.number,
                attempt = run.attempt,
                lastAttempt = last.attempt,
                title = run.title,
                state = run.state,
                actor = run.toActor(),
                sha = run.sha,
                branch = run.branch,
                headRepository = run.headRepositoryName,
                startedAt = run.startedAt,
                jobs = jobs.await(),
                file = run.file(ref.repository),
                isHeld = run.isHeld,
            ).also { gitHub.titles.remember(ref.url, it.title) }
        }

    /**
     * [run] のブランチの PR。無ければ null を返す。
     *
     * PR をマージするかブランチを消すと、実行の情報から PR が消えるため、コミットから探す。
     * main のコミットからは、マージした PR が見つかる。その PR の実行ではないため、ブランチの名前も比べる。
     *
     * GitHub は、fork のコミットからは PR を返さない。その場合は、fork の同じ名前のブランチの、最後の PR を使う。
     */
    suspend fun pull(run: Run): RunPull? {
        val (owner, name) = run.ref.repository
        val repository =
            gitHub
                .graphql<PullData>(PULL_QUERY) {
                    put("owner", owner)
                    put("repo", name)
                    put("sha", run.sha)
                    put("branch", run.branch.orEmpty())
                }.complete()
                .repository
        val node = repository.pullOf(run) ?: return null
        val state = PullState.of(node.state, node.isDraft)
        return RunPull(
            PullRequestRef(owner, name, node.number),
            node.title,
            state,
            isLatest = node.headRefOid == run.sha,
            canApprove =
                HeldRun.canApprove(
                    repository.viewerPermission,
                    isFromFork = node.isCrossRepository,
                    isOpen = state == PullState.Open || state == PullState.Draft,
                ),
        ).also { gitHub.titles.remember(it.ref.url, it.title) }
    }

    /** [run] のワークフローのファイルに書いた、ジョブの依存。ファイルが無いか、図にするものが無ければ null を返す */
    suspend fun plan(run: Run): JobPlan? {
        val file = run.file ?: return null
        val text =
            gitHub
                .graphql<DefinitionData>(DEFINITION_QUERY) {
                    put("owner", file.repository.owner)
                    put("repo", file.repository.name)
                    put("at", "${file.revision ?: "HEAD"}:${file.path}")
                }.complete()
                .repository.`object`
                ?.text
        return text?.let { withContext(computation) { readJobPlan(it) } }
    }

    /** [jobs] に付いた注意。失敗したジョブの失敗は、原因として見せるため除く */
    suspend fun notices(jobs: List<Job>): List<RunNotice> {
        val found =
            jobs.chunked(MAX_IDS).flatMap { chunk ->
                val nodes =
                    gitHub
                        .graphql<NoticesData>(NOTICES_QUERY) {
                            putJsonArray("ids") { chunk.forEach { add(it.nodeId) } }
                        }.readable.nodes
                chunk.zip(nodes).flatMap { (job, node) ->
                    // 1 つのジョブに多くの注意が付いても、続きは読まない
                    node
                        ?.annotations
                        ?.firstPage()
                        .orEmpty()
                        .filter { it.annotationLevel != "FAILURE" || job.state != RunState.Failed }
                        .map { it.message.trim() to job.name }
                }
            }
        return found.groupBy({ it.first }, { it.second }).map { (message, names) ->
            RunNotice(message, names.distinct())
        }
    }

    /** [run] の成果物。失敗したジョブだけを動かし直した回では、前の回の成果物も含む */
    suspend fun artifacts(run: RunRef): List<Artifact> =
        allPages { page ->
            gitHub
                .get<ArtifactsPage>(
                    run.path + "artifacts",
                    mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page"),
                ).artifacts
        }.map { Artifact(it.id, it.name, it.bytes, it.expiresAt, it.isExpired) }

    private companion object {
        /** `nodes` で 1 回に読める数 */
        const val MAX_IDS = 100

        const val PULL_QUERY = $$"""
            query($owner: String!, $repo: String!, $sha: GitObjectID!, $branch: String!) {
              repository(owner: $owner, name: $repo) {
                viewerPermission
                object(oid: $sha) {
                  ... on Commit {
                    associatedPullRequests(first: 20) { $${Nodes.PAGE_INFO} nodes { $${PullNode.FIELDS} } }
                  }
                }
                pullRequests(first: 20, headRefName: $branch, orderBy: { field: CREATED_AT, direction: DESC }) {
                  $${Nodes.PAGE_INFO} nodes { $${PullNode.FIELDS} }
                }
              }
            }
        """

        const val DEFINITION_QUERY = $$"""
            query($owner: String!, $repo: String!, $at: String!) {
              repository(owner: $owner, name: $repo) {
                object(expression: $at) { ... on Blob { text } }
              }
            }
        """

        const val NOTICES_QUERY = $$"""
            query($ids: [ID!]!) {
              nodes(ids: $ids) {
                ... on CheckRun {
                  annotations(first: 20) { $${Nodes.PAGE_INFO} nodes { annotationLevel message } }
                }
              }
            }
        """
    }
}

@Serializable
private class ArtifactsPage(
    val artifacts: List<ArtifactNode>,
)

@Serializable
private class ArtifactNode(
    val id: Long,
    val name: String,
    @SerialName("size_in_bytes") val bytes: Long,
    @SerialName("expires_at") val expiresAt: Instant? = null,
    @SerialName("expired") val isExpired: Boolean = false,
)

@Serializable
private class PullData(
    val repository: PullRepository,
)

@Serializable
private class PullRepository(
    val viewerPermission: String? = null,
    private val `object`: PullCommit? = null,
    /** 実行したブランチと、同じ名前のブランチからの PR */
    private val pullRequests: Nodes<PullNode>? = null,
) {
    fun pullOf(run: Run): PullNode? =
        `object`?.associatedPullRequests?.firstPage()?.firstOrNull { it.headRefName == run.branch }
            ?: pullRequests?.firstPage()?.firstOrNull {
                it.headRefName == run.branch && it.isCrossRepository &&
                    it.headRepository?.nameWithOwner == run.headRepository
            }
}

@Serializable
private class PullCommit(
    val associatedPullRequests: Nodes<PullNode>? = null,
)

@Serializable
private class PullNode(
    val number: Int,
    val title: String,
    val state: String,
    val isDraft: Boolean,
    val headRefName: String,
    val headRefOid: String,
    val isCrossRepository: Boolean = false,
    /** fork を消していれば null */
    val headRepository: HeadRepositoryNode? = null,
) {
    companion object {
        const val FIELDS =
            "number title state isDraft headRefName headRefOid isCrossRepository headRepository { nameWithOwner }"
    }
}

@Serializable
private class HeadRepositoryNode(
    val nameWithOwner: String,
)

@Serializable
private class DefinitionData(
    val repository: DefinitionRepository,
)

@Serializable
private class DefinitionRepository(
    val `object`: DefinitionNode? = null,
)

@Serializable
private class DefinitionNode(
    /** 文字のファイルでなければ null */
    val text: String? = null,
)

@Serializable
private class NoticesData(
    val nodes: List<NoticesNode?>,
)

@Serializable
private class NoticesNode(
    val annotations: Nodes<NoticeNode>? = null,
)

@Serializable
private class NoticeNode(
    val annotationLevel: String? = null,
    val message: String,
)
