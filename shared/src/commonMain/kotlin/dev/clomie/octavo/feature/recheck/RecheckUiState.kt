package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.task.Progress

data class RecheckUiState(
    val ref: PullRequestRef,
    /** PR の先端のコミット。まだ読んでいなければ null */
    val headCommit: String? = null,
    /** 自分が作った PR。まだ読んでいなければ null */
    val isMine: Boolean? = null,
    /** 新しい順のコミット。まだ読んでいなければ null */
    val commits: List<Commit>? = null,
    /** コピーしたコメント */
    val notes: List<Note> = emptyList(),
    /** コメントを付けた行がどう直ったか。まだ調べていないコメントは含まない */
    val traces: Map<Note, Trace> = emptyMap(),
    val progress: Progress = Progress(),
) {
    /** もう一度コピーするときの [note]。直した後の行が分かれば、その行に付け直す */
    fun renewed(note: Note): Note {
        val place = traces[note]?.place ?: return note
        return if (headCommit == null) note else note.movedTo(place, headCommit)
    }

    /** [note] の行を見せる場所。[commit] が null なら、PR 全体の差分で見せる */
    fun destinationOf(note: Note): Destination {
        val trace = traces[note]
        val place = trace?.place
        val commit = (trace as? Trace.Changed)?.commit
        // 後のコミットで行番号がずれるため、先端でないコミットでは、ファイルの見出しを見せる
        val line = place?.start.takeIf { commit == null || commit == headCommit }
        return Destination(commit, DiffPosition(note.path, (place ?: note.anchor).side, line))
    }

    class Destination(
        val commit: String?,
        val position: DiffPosition,
    )
}
