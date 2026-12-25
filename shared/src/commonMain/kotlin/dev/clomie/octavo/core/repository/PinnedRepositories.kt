package dev.clomie.octavo.core.repository

import dev.clomie.octavo.core.github.RepositoryRef
import kotlinx.serialization.Serializable

/** 一覧の上に固定した、よく見るリポジトリ。端末だけに保存し、GitHub の star は付けない */
@Serializable
data class PinnedRepositories(
    val repositories: List<RepositoryRef> = emptyList(),
) {
    operator fun contains(repository: RepositoryRef) = repository in repositories

    /** [repository] を固定するか、固定をやめる */
    fun toggle(repository: RepositoryRef) =
        PinnedRepositories(if (repository in this) repositories - repository else repositories + repository)
}
