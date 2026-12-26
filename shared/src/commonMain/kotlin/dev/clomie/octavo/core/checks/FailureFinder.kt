package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.FailedCheck
import dev.clomie.octavo.core.task.SharedRead
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

/**
 * PR の最新のコミットで失敗したチェックを、原因も含めてすべて読み、[onFound] に渡す。
 *
 * コメントと一緒にコピーするために使う。読めなくてもコメントはコピーできるため、GitHub の失敗は見せず、失敗したチェックは無いものとする。
 */
class FailureFinder(
    private val ref: PullRequestRef,
    private val api: ChecksApi,
    private val scope: CoroutineScope,
    private val onFound: (List<FailedCheck>) -> Unit,
) {
    private var finding: Job? = null

    /** 前に始めた、まだ終わっていない読み込みはやめる */
    fun find() {
        finding?.cancel()
        finding =
            scope.launch {
                val found =
                    try {
                        read()
                    } catch (_: GitHubException) {
                        emptyList()
                    }
                onFound(found)
            }
    }

    private suspend fun read(): List<FailedCheck> {
        val failed = api.load(ref).checks.failed
        return supervisorScope {
            val changedPaths = SharedRead(this) { api.changedPaths(ref) }
            failed
                .mapIndexed { index, check ->
                    async { check.toFailedCheck(if (index < MAX_CAUSES) causeOf(check, changedPaths) else null) }
                }.awaitAll()
        }
    }

    /** 原因を読めなければ、チェックの名前とログの URL だけを渡す */
    private suspend fun causeOf(
        check: Check,
        changedPaths: SharedRead<List<String>>,
    ): Cause? =
        try {
            api.cause(ref.repository, check, changedPaths::get)
        } catch (_: GitHubException) {
            null
        }

    private companion object {
        /** 同じ失敗が多くのジョブに出たときに、GitHub へ問い合わせすぎない */
        const val MAX_CAUSES = 10
    }
}
