package dev.clomie.octavo.feature.search

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.toSearchGroup
import dev.clomie.octavo.core.listing.ItemKind

/** 探すものの種類 */
enum class SearchKind(
    internal val label: String,
    /** 1 つのリポジトリの中でも探せる */
    internal val isInRepository: Boolean,
) {
    Pulls("PRs", isInRepository = true),
    Issues("Issues", isInRepository = true),
    Repositories("Repositories", isInRepository = false),
    People("People", isInRepository = false),
}

/** 検索の言葉と、探す範囲 */
data class SearchRequest(
    /** 利用者が書いたもの。GitHub の検索の書き方も使える */
    val words: String,
    /** null なら GitHub の全体 */
    val repository: RepositoryRef? = null,
) {
    /** PR か Issue を探す検索の文 */
    fun toQuery(kind: ItemKind): String =
        listOfNotNull(repository?.let { "repo:$it" }, kind.qualifier, words.toSearchGroup()).joinToString(" ")
}
