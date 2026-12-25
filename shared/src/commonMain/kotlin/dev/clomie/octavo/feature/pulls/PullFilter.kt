package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.serialization.Serializable

/** 一覧で見る範囲 */
@Serializable
data class PullScope(
    val owner: String,
    /** null なら、[owner] のすべてのリポジトリ */
    val repo: String? = null,
) {
    fun contains(ref: PullRequestRef): Boolean = owner == ref.owner && (repo == null || repo == ref.repo)
}

/** 一覧を絞る条件。どの範囲も選ばなければ、すべてを見せる */
@Serializable
data class PullFilter(
    val scopes: List<PullScope> = emptyList(),
) {
    fun shows(ref: PullRequestRef): Boolean = scopes.isEmpty() || scopes.any { it.contains(ref) }

    /** [scope] を選んでいるか、[scope] のリポジトリを含む organization を選んでいる */
    fun includes(scope: PullScope): Boolean = scope in scopes || PullScope(scope.owner) in scopes

    /** [scope] を選ぶか、外す。[repos] は、同じ organization の選べるリポジトリである */
    fun toggle(
        scope: PullScope,
        repos: List<String>,
    ): PullFilter {
        val whole = PullScope(scope.owner)
        return when {
            scope in scopes -> {
                remove(scope)
            }

            // organization の中の 1 つを外すと、残りのリポジトリを選んだことにする
            whole in scopes -> {
                val rest = repos.filter { it != scope.repo }.map { PullScope(scope.owner, it) }
                PullFilter(scopes.flatMap { if (it == whole) rest else listOf(it) })
            }

            scope == whole -> {
                PullFilter(scopes.filter { it.owner != scope.owner } + whole)
            }

            else -> {
                PullFilter(scopes + scope)
            }
        }
    }

    fun remove(scope: PullScope) = PullFilter(scopes - scope)
}

/** 選べる organization か利用者と、そのリポジトリ */
data class FilterOwner(
    val actor: Actor,
    val repos: List<String>,
)

/** 一覧にある PR のリポジトリ。[filter] で選んだまま PR が無くなったものも、外せるように並べる */
fun PullLists.owners(filter: PullFilter): List<FilterOwner> {
    val items = mine + requested
    val actors = items.associate { it.ref.owner to it.owner }
    val scopes = items.map { PullScope(it.ref.owner, it.ref.repo) } + filter.scopes
    return scopes
        .groupBy { it.owner }
        .map { (owner, scopesOfOwner) ->
            FilterOwner(
                actors[owner] ?: Actor(owner, avatarUrl = null, isPerson = false),
                scopesOfOwner.mapNotNull { it.repo }.distinct().sortedBy { it.lowercase() },
            )
        }.sortedBy { it.actor.name.lowercase() }
}
