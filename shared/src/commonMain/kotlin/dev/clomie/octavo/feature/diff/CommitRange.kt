package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.serialization.Serializable

/** PR の差分のうち、見るコミットの範囲 */
@Serializable
data class CommitRange(
    val newest: String,
    val oldest: String = newest,
    /**
     * 比べる元のコミット。PR の最初のコミットからの範囲と、1 つのコミットだけを見るときは null。
     *
     * 前回のレビューの後の範囲では、force push で PR から外れたコミットのことがある。
     */
    val previous: String? = null,
) {
    /** 1 つのコミットが加えた変更だけを見る */
    val isSingle: Boolean get() = newest == oldest && previous == null

    companion object {
        internal val Saver: Saver<CommitRange?, *> =
            listSaver(
                save = { range -> range?.let { listOf(it.newest, it.oldest, it.previous) }.orEmpty() },
                restore = { (newest, oldest, previous) -> CommitRange(newest.orEmpty(), oldest.orEmpty(), previous) },
            )
    }
}

/** [pull] の中で、この範囲の差分。null なら、すべての変更になる */
internal fun CommitRange?.subjectIn(pull: PullRequestRef): DiffSubject =
    when {
        this == null -> DiffSubject.Pull(pull)
        isSingle -> DiffSubject.Commit(pull.repository, newest, pull)
        else -> DiffSubject.Range(pull, this)
    }

/** PR のコミットと、その中で見ている範囲 */
class PickedCommits(
    /** 新しい順のコミット。まだ読んでいなければ null */
    val all: List<Commit>?,
    /** すべての変更を見ているときは null */
    val range: CommitRange?,
    /** 見ている人が、前回のレビューで見たコミット */
    reviewed: String? = null,
) {
    private val newestIndex = indexOf(range?.newest)
    private val oldestIndex = indexOf(range?.oldest)

    /** 見ている範囲のコミット。すべての変更を見ているか、一覧に見つからなければ空になる */
    val picked: List<Commit> =
        if (newestIndex < 0 || oldestIndex < newestIndex) emptyList() else all.orEmpty().slice(newestIndex..oldestIndex)

    /** 前回のレビューの後に加わった変更。まだレビューしていなければ null */
    val sinceReview: SinceReview? = reviewed?.let(::sinceReviewOf)

    /** 前回のレビューの後に加わった変更を見ている */
    val isSinceReview: Boolean get() = range != null && range == sinceReview?.range

    /** 古い方から数えた、範囲の位置。「2/4」か「2–3/4」になる */
    val place: String?
        get() {
            if (picked.isEmpty()) return null
            val size = all.orEmpty().size
            val places = listOf(size - oldestIndex, size - newestIndex).distinct()
            return places.joinToString("–", postfix = "/$size")
        }

    /** 見ている 1 つのコミットの、1 つ前と後 */
    val older: CommitRange? get() = beside(1)
    val newer: CommitRange? get() = beside(-1)

    private fun beside(step: Int): CommitRange? {
        if (range?.isSingle != true || newestIndex < 0) return null
        return all?.getOrNull(newestIndex + step)?.let { CommitRange(it.sha) }
    }

    /** [from] から [to] までのコミット。どちらが新しくてもよい */
    fun rangeOf(
        from: Commit,
        to: Commit,
    ): CommitRange {
        val (newest, oldest) = listOf(indexOf(from.sha), indexOf(to.sha)).sorted()
        val commits = all.orEmpty()
        if (newest == oldest) return CommitRange(commits[newest].sha)
        return CommitRange(commits[newest].sha, commits[oldest].sha, commits.getOrNull(oldest + 1)?.sha)
    }

    /** rebase や force push で [reviewed] が PR から外れていると、どこまで見たかを決められないため、すべてのコミットを含める */
    private fun sinceReviewOf(reviewed: String): SinceReview? {
        val commits = all.orEmpty()
        val count = commits.indexOfFirst { it.sha == reviewed }.let { if (it < 0) commits.size else it }
        return when {
            commits.isEmpty() -> null
            count == 0 -> SinceReview(0, range = null)
            else -> SinceReview(count, CommitRange(commits.first().sha, commits[count - 1].sha, reviewed))
        }
    }

    /** リンクは、短く省いた番号を含むことがある */
    private fun indexOf(sha: String?): Int =
        if (sha == null) -1 else all.orEmpty().indexOfFirst { it.sha.startsWith(sha) }
}

/** 前回のレビューの後に加わった変更 */
class SinceReview(
    /** 加わったコミットの数 */
    val commits: Int,
    /** 加わったコミットが無ければ null */
    val range: CommitRange?,
)
