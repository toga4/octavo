package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef

/** 差分を見せる対象 */
sealed interface DiffSubject {
    val repository: RepositoryRef

    /** GitHub の Web で、同じ差分を見せる URL */
    val url: String

    /** PR の変更の全体 */
    data class Pull(
        val ref: PullRequestRef,
    ) : DiffSubject {
        override val repository get() = ref.repository
        override val url get() = "${ref.url}/files"
    }

    /** 1 つのコミットが加えた変更 */
    data class Commit(
        override val repository: RepositoryRef,
        val sha: String,
        /** PR のコミットの一覧から開いたときの、その PR */
        val pull: PullRequestRef? = null,
    ) : DiffSubject {
        override val url
            get() = if (pull == null) "https://github.com/$repository/commit/$sha" else "${pull.url}/commits/$sha"
    }
}
