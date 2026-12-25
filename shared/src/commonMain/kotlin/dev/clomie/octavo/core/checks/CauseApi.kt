package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.text.takeWhole
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** 失敗したチェックの原因を探す */
class CauseApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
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
    suspend fun find(
        repository: RepositoryRef,
        check: Check,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? =
        when (val source = check.source) {
            is CheckSource.ActionsJob -> {
                fromAnnotations(repository, source.jobId, changedPaths)
                    ?: fromLog(repository, source.jobId, changedPaths)
            }

            is CheckSource.CheckRun -> {
                fromAnnotations(repository, source.id, changedPaths) ?: fromOutput(repository, source.id)
            }

            CheckSource.Status -> {
                check.description?.takeIf { it.isNotBlank() }?.let { Cause(listOf(it)) }
            }
        }

    private suspend fun fromAnnotations(
        repository: RepositoryRef,
        checkRunId: Long,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? {
        // 1 回で読むのは、100 個までである。続きは読まない
        val page =
            optional {
                gitHub.get<List<AnnotationNode>>(
                    "repos",
                    repository.owner,
                    repository.name,
                    "check-runs",
                    "$checkRunId",
                    "annotations",
                    query = mapOf("per_page" to "$REST_PAGE_SIZE"),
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
        repository: RepositoryRef,
        jobId: Long,
        changedPaths: suspend () -> Collection<String>,
    ): Cause? {
        val log =
            optional {
                gitHub.downloadTail(
                    "repos",
                    repository.owner,
                    repository.name,
                    "actions",
                    "jobs",
                    "$jobId",
                    "logs",
                    maxBytes = LOG_BYTES,
                )
            } ?: return null
        // ログの行を選ぶ処理は、画面を描くスレッドで動かさない
        val lines = withContext(computation) { excerptOfLog(log.text) }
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
        repository: RepositoryRef,
        checkRunId: Long,
    ): Cause? {
        val output =
            optional {
                gitHub.get<CheckRunNode>("repos", repository.owner, repository.name, "check-runs", "$checkRunId").output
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

    private companion object {
        const val MAX_LINES = 6
        const val MAX_LINE_LENGTH = 240
        const val LOG_BYTES = 256 * 1024
    }
}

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
