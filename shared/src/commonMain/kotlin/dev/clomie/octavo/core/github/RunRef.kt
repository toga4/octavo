package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** GitHub Actions のワークフローの、1 回の実行の場所 */
@Serializable
data class RunRef(
    val repository: RepositoryRef,
    val id: Long,
) {
    val url: String get() = "https://github.com/$repository/actions/runs/$id"

    /** REST API のパス */
    internal val path: List<String>
        get() = listOf("repos", repository.owner, repository.name, "actions", "runs", "$id")
}

/** 実行の中の、1 つのジョブの場所 */
@Serializable
data class JobRef(
    val run: RunRef,
    val id: Long,
) {
    val url: String get() = "${run.url}/job/$id"
}
