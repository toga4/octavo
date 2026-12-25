package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemRef
import kotlinx.serialization.Serializable

/** 一覧で見る範囲 */
@Serializable
data class RepositoryScope(
    val owner: String,
    /** null なら、[owner] のすべてのリポジトリ */
    val repo: String? = null,
) {
    fun contains(ref: ItemRef): Boolean = owner == ref.owner && (repo == null || repo == ref.repo)
}

/** 一覧を絞る条件。どの範囲も選ばなければ、すべてを見せる */
@Serializable
data class RepositoryFilter(
    val scopes: List<RepositoryScope> = emptyList(),
) {
    fun shows(ref: ItemRef): Boolean = scopes.isEmpty() || scopes.any { it.contains(ref) }

    /** [scope] を選んでいるか、[scope] のリポジトリを含む organization を選んでいる */
    fun includes(scope: RepositoryScope): Boolean = scope in scopes || RepositoryScope(scope.owner) in scopes

    /** [scope] を選ぶか、外す。[repos] は、同じ organization の選べるリポジトリである */
    fun toggle(
        scope: RepositoryScope,
        repos: List<String>,
    ): RepositoryFilter {
        val whole = RepositoryScope(scope.owner)
        return when {
            scope in scopes -> {
                remove(scope)
            }

            // organization の中の 1 つを外すと、残りのリポジトリを選んだことにする
            whole in scopes -> {
                val rest = repos.filter { it != scope.repo }.map { RepositoryScope(scope.owner, it) }
                RepositoryFilter(scopes.flatMap { if (it == whole) rest else listOf(it) })
            }

            scope == whole -> {
                RepositoryFilter(scopes.filter { it.owner != scope.owner } + whole)
            }

            else -> {
                RepositoryFilter(scopes + scope)
            }
        }
    }

    fun remove(scope: RepositoryScope) = RepositoryFilter(scopes - scope)
}

/** 選べる organization か利用者と、そのリポジトリ */
data class FilterOwner(
    val actor: Actor,
    val repos: List<String>,
)

/** 一覧にある PR か Issue のリポジトリ。[filter] で選んだまま 1 件も無くなったものも、外せるように並べる */
fun List<ListedItem>.owners(filter: RepositoryFilter): List<FilterOwner> {
    val actors = associate { it.ref.owner to it.owner }
    val scopes = map { RepositoryScope(it.ref.owner, it.ref.repo) } + filter.scopes
    return scopes
        .groupBy { it.owner }
        .map { (owner, scopesOfOwner) ->
            FilterOwner(
                actors[owner] ?: Actor(owner, avatarUrl = null, isPerson = false),
                scopesOfOwner.mapNotNull { it.repo }.distinct().sortedBy { it.lowercase() },
            )
        }.sortedBy { it.actor.name.lowercase() }
}
