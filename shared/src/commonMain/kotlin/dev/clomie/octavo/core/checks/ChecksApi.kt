package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.optional
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Duration

class ChecksApi(
    private val gitHub: GitHubClient,
    private val causes: CauseApi,
) {
    suspend fun load(ref: PullRequestRef): PullChecks {
        val pull =
            gitHub
                .graphql<ChecksData>(CHECKS_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.repo)
                    put("number", ref.number)
                }.complete()
                .repository.pullRequest
        val nodes = pull.commits.allChecks(gitHub, pull.id, CheckNode.DETAIL_FIELDS)
        return PullChecks(pull.viewerDidAuthor, Checks.of(nodes, pull.commits.value?.oid))
    }

    /**
     * ベースブランチの先頭のコミットで、チェックごとにかかった時間。
     *
     * 実行中のチェックの進み具合を見積もるために、画面を開いてから 1 回だけ読む。
     * 読めなかったときは、見積もらない。
     */
    suspend fun previousDurations(ref: PullRequestRef): Map<Pair<String?, String>, Duration> {
        val base =
            optional {
                gitHub
                    .graphql<BaseData>(BASE_QUERY) {
                        put("owner", ref.owner)
                        put("repo", ref.repo)
                        put("number", ref.number)
                    }.complete()
                    .repository.pullRequest.baseRef
                    ?.target
                    ?.statusCheckRollup
                    ?.contexts
                    ?.firstPage()
            } ?: return emptyMap()
        return Checks
            .of(base, sha = null)
            .passed
            .mapNotNull { check -> check.duration?.let { check.key to it } }
            .toMap()
    }

    /** PR が変更したファイルのパス */
    suspend fun changedPaths(ref: PullRequestRef): List<String> =
        files(ref, after = null).all { files(ref, it) }.map { it.path }

    private suspend fun files(
        ref: PullRequestRef,
        after: String?,
    ): Nodes<FileNode> =
        gitHub
            .graphql<FilesData>(FILES_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }.complete()
            .repository.pullRequest.files

    /** 失敗した [check] の原因。[changedPaths] で、PR の差分の中の場所と結び付ける */
    suspend fun cause(
        repository: RepositoryRef,
        check: Check,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? = causes.find(repository, check, changedPaths)

    private companion object {
        const val CHECKS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  id
                  viewerDidAuthor
                  commits(last: 1) { ${CommitNode.FIELDS_FOR_CHECKS_SCREEN} }
                }
              }
            }
        """

        const val BASE_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  baseRef {
                    target {
                      ... on Commit {
                        statusCheckRollup {
                          contexts(first: 100) { ${Nodes.PAGE_INFO} nodes { ${CheckNode.DETAIL_FIELDS} } }
                        }
                      }
                    }
                  }
                }
              }
            }
        """

        const val FILES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  files(first: 100, after: ${'$'}after) { ${Nodes.PAGE_INFO} nodes { path } }
                }
              }
            }
        """
    }
}

@Serializable
private class ChecksData(
    val repository: ChecksRepository,
)

@Serializable
private class ChecksRepository(
    val pullRequest: ChecksPull,
)

@Serializable
private class ChecksPull(
    val id: String,
    val viewerDidAuthor: Boolean,
    val commits: Last<CommitNode>,
)

@Serializable
private class BaseData(
    val repository: BaseRepository,
)

@Serializable
private class BaseRepository(
    val pullRequest: BasePull,
)

@Serializable
private class BasePull(
    val baseRef: BaseRef? = null,
)

@Serializable
private class BaseRef(
    val target: BaseCommit? = null,
)

@Serializable
private class BaseCommit(
    val statusCheckRollup: BaseRollup? = null,
)

@Serializable
private class BaseRollup(
    val contexts: Nodes<CheckNode>,
)

@Serializable
private class FilesData(
    val repository: FilesRepository,
)

@Serializable
private class FilesRepository(
    val pullRequest: FilesPull,
)

@Serializable
private class FilesPull(
    val files: Nodes<FileNode>,
)

@Serializable
private class FileNode(
    val path: String,
)
