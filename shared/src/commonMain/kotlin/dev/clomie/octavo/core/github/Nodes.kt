package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** GraphQL の `nodes` を持つ一覧。読む権限の無い要素は null になるため、[values] で除く */
@Serializable
class Nodes<T>(
    private val nodes: List<T?> = emptyList(),
    val pageInfo: PageInfo = PageInfo(),
) {
    val values: List<T> get() = nodes.filterNotNull()
}

@Serializable
class PageInfo(
    val hasNextPage: Boolean = false,
    val endCursor: String? = null,
)
