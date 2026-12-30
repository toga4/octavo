package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckedCommitNode
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.HeldRun
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.github.shortCommit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.time.Duration

class ChecksApi(
    private val gitHub: GitHubClient,
    private val causes: CauseApi,
) {
    suspend fun load(subject: ChecksSubject): SubjectChecks =
        when (subject) {
            is ChecksSubject.Pull -> {
                val pull = pull<CheckedPull>(PULL_QUERY, subject.ref)
                val nodes = pull.commits.allChecks(gitHub, pull.id, CheckNode.DETAIL_FIELDS)
                SubjectChecks(pull.viewerDidAuthor, Checks.of(nodes, pull.commits.value?.oid), pull.toHeldRuns())
            }

            is ChecksSubject.Commit -> {
                val commit = commit<CheckedCommitNode>(COMMIT_QUERY, subject)
                val nodes = commit.allChecks(gitHub, CheckNode.DETAIL_FIELDS)
                SubjectChecks(isMine = false, Checks.of(nodes, commit.oid))
            }
        }

    /**
     * 前に動いたときに、チェックごとにかかった時間。PR ではベースブランチの先頭を、コミットでは 1 つ目の親を見る。
     *
     * 実行中のチェックの進み具合を見積もるために、画面を開いてから 1 回だけ読む。
     * 読めなかったときは、見積もらない。
     */
    suspend fun previousDurations(subject: ChecksSubject): Map<Pair<String?, String>, Duration> {
        val previous =
            optional {
                when (subject) {
                    is ChecksSubject.Pull -> pull<BasePull>(BASE_QUERY, subject.ref).baseRef?.target
                    is ChecksSubject.Commit -> commit<ChildCommit>(PARENT_QUERY, subject).parent
                }
            }
        val nodes = previous?.statusCheckRollup?.contexts?.firstPage() ?: return emptyMap()
        return Checks
            .of(nodes, sha = null)
            .passed
            .mapNotNull { check -> check.duration?.let { check.key to it } }
            .toMap()
    }

    /** 変更したファイルのパス */
    suspend fun changedPaths(subject: ChecksSubject): List<String> =
        when (subject) {
            is ChecksSubject.Pull -> {
                files(subject.ref, after = null).all { files(subject.ref, it) }.map { it.path }
            }

            is ChecksSubject.Commit -> {
                val path = with(subject) { listOf("repos", repository.owner, repository.name, "commits", sha) }
                allPages { page ->
                    gitHub
                        .get<ChangedCommit>(path, mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page"))
                        .files
                }.map { it.filename }
            }
        }

    private suspend fun files(
        ref: PullRequestRef,
        after: String?,
    ): Nodes<FileNode> = pull<FilesPull>(FILES_QUERY, ref) { put("after", after) }.files

    private suspend inline fun <reified T> pull(
        query: String,
        ref: PullRequestRef,
        noinline variables: JsonObjectBuilder.() -> Unit = {},
    ): T =
        gitHub
            .graphql<PullData<T>>(query) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                variables()
            }.complete()
            .repository.pullRequest

    private suspend inline fun <reified T : Any> commit(
        query: String,
        subject: ChecksSubject.Commit,
    ): T =
        gitHub
            .graphql<CommitData<T>>(query) {
                put("owner", subject.repository.owner)
                put("repo", subject.repository.name)
                put("commit", subject.sha)
            }.complete()
            .repository.commit
            ?: throw GitHubException.Refused("${subject.sha.shortCommit()} not found")

    /** 失敗した [check] の原因。[changedPaths] で、差分の中の場所と結び付ける */
    suspend fun cause(
        repository: RepositoryRef,
        check: Check,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? = causes.find(repository, check, changedPaths)

    private companion object {
        const val PREVIOUS_FIELDS =
            "statusCheckRollup { contexts(first: 100) { ${Nodes.PAGE_INFO} nodes { ${CheckNode.DETAIL_FIELDS} } } }"

        const val PULL_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                pullRequest(number: $number) {
                  id
                  viewerDidAuthor isCrossRepository closed
                  repository { viewerPermission }
                  commits(last: 1) { $${CommitNode.FIELDS_FOR_CHECKS_SCREEN} }
                }
              }
            }
        """

        /** 短い番号でも読めるように、`oid` ではなく `expression` で探す */
        const val COMMIT_QUERY = $$"""
            query($owner: String!, $repo: String!, $commit: String!) {
              repository(owner: $owner, name: $repo) {
                object(expression: $commit) { ... on Commit { oid $${CheckedCommitNode.DETAIL_FIELDS} } }
              }
            }
        """

        const val PARENT_QUERY = $$"""
            query($owner: String!, $repo: String!, $commit: String!) {
              repository(owner: $owner, name: $repo) {
                object(expression: $commit) {
                  ... on Commit { parents(first: 1) { $${Nodes.PAGE_INFO} nodes { $$PREVIOUS_FIELDS } } }
                }
              }
            }
        """

        const val BASE_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                pullRequest(number: $number) {
                  baseRef {
                    target { ... on Commit { $$PREVIOUS_FIELDS } }
                  }
                }
              }
            }
        """

        const val FILES_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!, $after: String) {
              repository(owner: $owner, name: $repo) {
                pullRequest(number: $number) {
                  files(first: 100, after: $after) { $${Nodes.COUNTED_PAGE_INFO} nodes { path } }
                }
              }
            }
        """
    }
}

/** PR を 1 つ読む問い合わせへの応答 */
@Serializable
private class PullData<T>(
    val repository: PullRepository<T>,
)

@Serializable
private class PullRepository<T>(
    val pullRequest: T,
)

/** コミットを 1 つ読む問い合わせへの応答 */
@Serializable
private class CommitData<T>(
    val repository: CommitRepository<T>,
)

@Serializable
private class CommitRepository<T>(
    @SerialName("object") val commit: T? = null,
)

@Serializable
private class CheckedPull(
    val id: String,
    val viewerDidAuthor: Boolean,
    private val isCrossRepository: Boolean,
    private val closed: Boolean,
    private val repository: PermissionNode,
    val commits: Last<CommitNode>,
) {
    fun toHeldRuns() =
        HeldRuns(
            commits.value?.heldRuns.orEmpty(),
            HeldRun.canApprove(repository.viewerPermission, isFromFork = isCrossRepository, isOpen = !closed),
        )
}

@Serializable
private class PermissionNode(
    val viewerPermission: String? = null,
)

@Serializable
private class BasePull(
    val baseRef: BaseRef? = null,
)

@Serializable
private class BaseRef(
    val target: PreviousCommit? = null,
)

@Serializable
private class ChildCommit(
    private val parents: Nodes<PreviousCommit>,
) {
    val parent: PreviousCommit? get() = parents.firstPage().firstOrNull()
}

@Serializable
private class PreviousCommit(
    val statusCheckRollup: CommitNode.Rollup? = null,
)

@Serializable
private class FilesPull(
    val files: Nodes<FileNode>,
)

@Serializable
private class FileNode(
    val path: String,
)

/** REST API のコミット */
@Serializable
private class ChangedCommit(
    val files: List<ChangedFile> = emptyList(),
)

@Serializable
private class ChangedFile(
    val filename: String,
)
