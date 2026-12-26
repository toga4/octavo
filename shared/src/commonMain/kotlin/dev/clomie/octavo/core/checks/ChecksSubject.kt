package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef

/** CI の結果を見せる対象 */
sealed interface ChecksSubject {
    val repository: RepositoryRef

    /** PR の最新のコミット */
    data class Pull(
        val ref: PullRequestRef,
    ) : ChecksSubject {
        override val repository get() = ref.repository
    }

    data class Commit(
        override val repository: RepositoryRef,
        val sha: String,
    ) : ChecksSubject
}
