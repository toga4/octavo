package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckResults
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.text.takeWhole
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Duration

class ChecksApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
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

    /**
     * 失敗した [check] の原因を、確かな順に探す。見つからなければ null を返す。
     *
     * 1. annotation のうち、失敗のもの
     * 2. Actions のジョブのログ
     * 3. Actions 以外のチェックの出力と、ステータスの説明
     *
     * 権限が無い・ログの期限が切れたなどで読めない情報は、無いものとして次へ進む。
     * 通信の失敗は、読み直せるように、そのまま投げる。
     * [changedPaths] は、ファイルと行が見つかったときだけ呼ぶ。
     */
    suspend fun cause(
        ref: PullRequestRef,
        check: Check,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? =
        when (val source = check.source) {
            is CheckSource.ActionsJob -> {
                fromAnnotations(ref, source.jobId, changedPaths) ?: fromLog(ref, source.jobId, changedPaths)
            }

            is CheckSource.CheckRun -> {
                fromAnnotations(ref, source.id, changedPaths) ?: fromOutput(ref, source.id)
            }

            CheckSource.Status -> {
                check.description?.takeIf { it.isNotBlank() }?.let { Cause(listOf(it)) }
            }
        }

    private suspend fun fromAnnotations(
        ref: PullRequestRef,
        checkRunId: Long,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? {
        // 1 回で読むのは、100 個までである。続きは読まない
        val page =
            optional {
                gitHub.get<List<AnnotationNode>>(
                    "repos",
                    ref.owner,
                    ref.repo,
                    "check-runs",
                    "$checkRunId",
                    "annotations",
                    query = mapOf("per_page" to "$PAGE_SIZE"),
                )
            } ?: return null
        val failures = page.filter { it.isFailure }
        if (failures.isEmpty()) return null
        val shown = if (failures.size == 1) failures.single().lines() else failures.take(MAX_LINES).map { it.summary() }
        val located = failures.firstOrNull { it.isLocated }
        val place =
            located?.let { annotation ->
                val position = DiffPosition(annotation.path, line = annotation.startLine)
                CausePlace(
                    annotation.path,
                    annotation.startLine,
                    position.takeIf { annotation.path in changed(changedPaths) },
                )
            }
        return Cause(shown.take(MAX_LINES), more = (failures.size - MAX_LINES).coerceAtLeast(0), place = place)
    }

    private suspend fun fromLog(
        ref: PullRequestRef,
        jobId: Long,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? {
        val log =
            optional {
                gitHub.downloadTail(
                    "repos",
                    ref.owner,
                    ref.repo,
                    "actions",
                    "jobs",
                    "$jobId",
                    "logs",
                    maxBytes = LOG_BYTES,
                )
            } ?: return null
        // ログの行を選ぶ処理は、画面を描くスレッドで動かさない
        val lines = withContext(computation) { excerptOfLog(log) }
        if (lines.isEmpty()) return null
        val locations = lines.flatMap(::locationsIn)
        // ファイルと行は、PR が変更したファイルに決まるときだけ見せる
        val place =
            locations.takeIf { it.isNotEmpty() }?.let { found ->
                val changed = changed(changedPaths)
                found.firstNotNullOfOrNull { location ->
                    resolveChangedPath(location.path, changed)?.let { path ->
                        CausePlace(path, location.line, DiffPosition(path, line = location.line))
                    }
                }
            }
        return Cause(lines, place = place)
    }

    /** PR が変更したファイルを読めなくても、原因の行は見せる。ファイルへのリンクだけを付けない */
    private suspend fun changed(changedPaths: suspend () -> Collection<String>): Collection<String> =
        optional { changedPaths() }.orEmpty()

    private suspend fun fromOutput(
        ref: PullRequestRef,
        checkRunId: Long,
    ): Cause? {
        val output =
            optional {
                gitHub.get<CheckRunNode>("repos", ref.owner, ref.repo, "check-runs", "$checkRunId").output
            } ?: return null
        val lines =
            listOfNotNull(output.title) + output.summary.orEmpty().lines()
        val shown =
            lines
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(MAX_LINES)
                .map { it.takeWhole(MAX_LINE_LENGTH) }
        return shown.takeIf { it.isNotEmpty() }?.let { Cause(it) }
    }

    /** ジョブを再実行する。Actions のジョブだけに使える */
    suspend fun rerun(
        ref: PullRequestRef,
        job: CheckSource.ActionsJob,
    ) = gitHub.post("repos", ref.owner, ref.repo, "actions", "jobs", "${job.jobId}", "rerun")

    /** [runs] のワークフローの実行ごとに、失敗したジョブだけを再実行する */
    suspend fun rerunFailed(
        ref: PullRequestRef,
        runs: List<Long>,
    ) = runs.forEach { gitHub.post("repos", ref.owner, ref.repo, "actions", "runs", "$it", "rerun-failed-jobs") }

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_LINES = 6
        const val MAX_LINE_LENGTH = 240
        const val LOG_BYTES = 256 * 1024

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

@Serializable
private class CheckRunNode(
    val output: Output? = null,
) {
    @Serializable
    class Output(
        val title: String? = null,
        val summary: String? = null,
    )
}

/** 権限が無い・見つからない・読めない形など、時間を空けても読めない情報は、null にする。通信の失敗とログアウトは、そのまま投げる */
private suspend fun <T> optional(block: suspend () -> T): T? =
    try {
        block()
    } catch (e: GitHubException.SignedOut) {
        throw e
    } catch (e: GitHubException) {
        if (e.isTemporary) throw e
        null
    }
