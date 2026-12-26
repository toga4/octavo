package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.commit.PullHistory
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * コピーしたコメントの行が、どう直ったかを調べる。
 *
 * GitHub の比較の API は、force push の後は共通の祖先からの差分を返し、書いた時点の行を追えない。
 * そのため、書いた時点と今のファイルを読み、端末で比べる。
 */
internal class NoteTracer(
    private val ref: PullRequestRef,
    private val api: RecheckApi,
    private val computation: CoroutineDispatcher,
) {
    suspend fun trace(
        notes: List<Note>,
        history: PullHistory,
    ): Map<Note, Trace> =
        coroutineScope {
            // 同じファイルに付けたコメントは、1 度の読み込みで調べる
            val files = mutableMapOf<Pair<String, String>, Deferred<List<String>?>>()
            val versions = mutableMapOf<Pair<String?, String>, Deferred<FileVersions>>()
            val blames = mutableMapOf<String, Deferred<List<BlameRange>>>()

            fun read(
                commit: String,
                path: String,
            ) = files.getOrPut(commit to path) { async { api.lines(ref, commit, path) } }

            fun compare(
                commit: String?,
                path: String,
            ) = versions.getOrPut(commit to path) {
                async {
                    val then = commit?.let { read(it, path) }
                    val now = read(history.headCommit, path)
                    FileVersions(then?.await(), now.await())
                }
            }

            fun blame(path: String) = blames.getOrPut(path) { async { blameOrEmpty(history.headCommit, path) } }

            suspend fun trace(note: Note): Trace {
                if (note.commit == history.headCommit) return Trace.Kept(note.anchor)
                val file = compare(note.commit, note.path).await()
                val trace = withContext(computation) { note.traceIn(file) }
                if (trace !is Trace.Changed) return trace
                val changer =
                    if (trace.added.isEmpty()) {
                        // 消しただけの行は、今のファイルに無いため、どのコミットが消したかを GitHub に聞けない
                        history.onlyCommitAfter(note.commit)
                    } else {
                        blame(note.path).await().newestOf(trace.added)
                    }
                return trace.copy(commit = changer)
            }
            notes.map { note -> async { note to trace(note) } }.awaitAll().toMap()
        }

    /** 変えたコミットは補助の情報で、分からなくても行の変化は見せられるため、読めなければ空にする */
    private suspend fun blameOrEmpty(
        commit: String,
        path: String,
    ): List<BlameRange> =
        try {
            api.blame(ref, commit, path)
        } catch (e: GitHubException.SignedOut) {
            throw e
        } catch (_: GitHubException) {
            emptyList()
        }
}

/** [lines] のどれかを変えたコミットのうち、いちばん新しいもの */
private fun List<BlameRange>.newestOf(lines: List<Int>): String? =
    filter { range -> lines.any { it in range.lines } }.maxByOrNull { it.committedAt }?.commit
