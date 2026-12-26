package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Nodes

/** GraphQL の一覧を、[PagedReader] のページの番号で読む。GraphQL は続きを位置で読むため、番号ごとの位置を覚える */
class CursorPages<T>(
    private val load: suspend (after: String?) -> Nodes<T>,
) {
    private val cursors = mutableMapOf<Int, String?>()

    suspend fun page(number: Int): ListPage<T> {
        val after = if (number == 1) null else cursors[number] ?: return ListPage(emptyList(), hasMore = false)
        val nodes = load(after)
        cursors[number + 1] = nodes.next
        return ListPage(nodes.firstPage(), hasMore = nodes.next != null)
    }
}
