package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.commitUrl
import io.ktor.http.encodeURLPath

/** 差分を見せる対象 */
sealed interface DiffSubject {
    val repository: RepositoryRef

    /** GitHub の Web で、同じ差分を見せる URL */
    val url: String

    /** この差分の行に書いたコメントを付ける PR。PR の外の差分では null */
    val commentedPull: PullRequestRef? get() = null

    /** PR の変更の全体 */
    data class Pull(
        val ref: PullRequestRef,
    ) : DiffSubject {
        override val repository get() = ref.repository
        override val url get() = "${ref.url}/files"
        override val commentedPull get() = ref
    }

    /** 1 つのコミットが加えた変更 */
    data class Commit(
        override val repository: RepositoryRef,
        val sha: String,
        /** PR のコミットの一覧から開いたときの、その PR */
        val pull: PullRequestRef? = null,
    ) : DiffSubject {
        override val url
            get() = if (pull == null) repository.commitUrl(sha) else "${pull.url}/commits/$sha"
        override val commentedPull get() = pull
    }

    /** PR の、続いた 2 つ以上のコミットが加えた変更 */
    data class Range(
        val pull: PullRequestRef,
        val range: CommitRange,
    ) : DiffSubject {
        override val repository get() = pull.repository
        override val url get() = "${pull.url}/files/" + listOfNotNull(range.previous, range.newest).joinToString("..")
        override val commentedPull get() = pull
    }

    /** 2 つの版を比べた変更 */
    data class Comparison(
        override val repository: RepositoryRef,
        /** 比べるコミット・ブランチ・タグの名前 */
        val before: String,
        val after: String,
        /** 2 つの版を直接比べる。false なら、2 つが分かれた所から [after] までの変更を見せる */
        val isDirect: Boolean = false,
        /** この PR の、force push の前と後を比べる */
        val pull: PullRequestRef? = null,
    ) : DiffSubject {
        override val url
            get() =
                "https://github.com/$repository/compare/" +
                    before.encodeURLPath() + (if (isDirect) ".." else "...") + after.encodeURLPath()
    }
}
