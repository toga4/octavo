package dev.clomie.octavo.feature.search

import kotlinx.serialization.Serializable

/** 前に検索した言葉。新しい順に並べ、端末だけに保存する */
@Serializable
data class RecentSearches(
    val words: List<String> = emptyList(),
) {
    fun add(next: String) = RecentSearches((listOf(next) + (words - next)).take(LIMIT))

    fun remove(old: String) = RecentSearches(words - old)

    companion object {
        private const val LIMIT = 20
    }
}
