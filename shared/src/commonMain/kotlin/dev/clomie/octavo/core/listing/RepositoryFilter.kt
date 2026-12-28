package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.storage.JsonFile
import kotlinx.serialization.Serializable

/** 一覧で見る範囲 */
@Serializable
data class RepositoryScope(
    val owner: String,
    /** null なら、[owner] のすべてのリポジトリ */
    val repo: String? = null,
) {
    fun contains(ref: RepositoryRef): Boolean = owner == ref.owner && (repo == null || repo == ref.name)
}

/** 選んだ範囲の持ち主の見た目 */
@Serializable
data class ScopeOwner(
    val name: String,
    val avatarUrl: String?,
    val isPerson: Boolean,
) {
    fun toActor() = Actor(name, avatarUrl, isPerson)
}

/** 一覧を絞る条件。どの範囲も選ばなければ、すべてを見せる */
@Serializable
data class RepositoryFilter(
    val scopes: List<RepositoryScope> = emptyList(),
    /** [scopes] の持ち主。一覧に 1 件も無いときも、アイコンを見せられるように覚えておく */
    val owners: List<ScopeOwner> = emptyList(),
) {
    fun shows(ref: RepositoryRef): Boolean = scopes.isEmpty() || scopes.any { it.contains(ref) }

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
                copy(scopes = scopes.flatMap { if (it == whole) rest else listOf(it) })
            }

            scope == whole -> {
                copy(scopes = scopes.filter { it.owner != scope.owner } + whole)
            }

            else -> {
                copy(scopes = scopes + scope)
            }
        }
    }

    fun remove(scope: RepositoryScope) = copy(scopes = scopes - scope)

    /** 選んだ範囲の持ち主のうち、[actors] にも、覚えたものにも無い名前 */
    fun unknownOwners(actors: List<Actor>): List<String> =
        scopes.map { it.owner }.distinct() - actors.map { it.name }.toSet() - owners.map { it.name }.toSet()

    /** 選んだ範囲の持ち主を、[actors] から覚える。[actors] に無い持ち主は、前に覚えたものを残す */
    fun withOwners(actors: List<Actor>): RepositoryFilter {
        val known = owners + actors.map { ScopeOwner(it.name, it.avatarUrl, it.isPerson) }
        val latest = known.associateBy { it.name }
        return copy(owners = scopes.map { it.owner }.distinct().mapNotNull { latest[it] })
    }
}

/** 選んだ範囲の持ち主を、読んだ一覧の [items] から覚える。一覧に無く、覚えてもいない持ち主は、GitHub から読む */
suspend fun JsonFile<RepositoryFilter>.learnOwners(
    items: List<ListedItem>,
    api: OwnerApi,
) {
    val listed = items.map { it.owner }
    val actors = listed + state.value.unknownOwners(listed).mapNotNull { api.load(it) }
    if (state.value.withOwners(actors) != state.value) update { it.withOwners(actors) }
}

/** 選べる organization か利用者と、そのリポジトリ */
data class FilterOwner(
    val actor: Actor,
    val repos: List<String>,
)

/** 一覧の 1 件があるリポジトリと、その持ち主 */
data class OwnedRepository(
    val ref: RepositoryRef,
    val owner: Actor,
)

/** 一覧にあるリポジトリ。[filter] で選んだまま 1 件も無くなったものも、外せるように並べる */
fun List<OwnedRepository>.owners(filter: RepositoryFilter): List<FilterOwner> {
    val actors = filter.owners.associate { it.name to it.toActor() } + associate { it.ref.owner to it.owner }
    val scopes = map { RepositoryScope(it.ref.owner, it.ref.name) } + filter.scopes
    return scopes
        .groupBy { it.owner }
        .map { (owner, scopesOfOwner) ->
            FilterOwner(
                actors[owner] ?: Actor(owner, avatarUrl = null, isPerson = false),
                scopesOfOwner.mapNotNull { it.repo }.distinct().sortedBy { it.lowercase() },
            )
        }.sortedBy { it.actor.name.lowercase() }
}
