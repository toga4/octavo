package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.listing.CursorPages
import dev.clomie.octavo.core.listing.ListPage
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.core.repository.RepositorySummaryNode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/**
 * 利用者が star を付けたリポジトリ。
 *
 * GitHub は、star を付けた順に返すことしかできない。条件を付けたときだけ、すべてを読み、端末の中で絞って並べる。
 */
class StarredRepositories(
    private val login: String,
    private val gitHub: GitHubClient,
) : SummarySource {
    override val orders = listOf(SummaryOrder.Starred, SummaryOrder.Updated, SummaryOrder.Stars)

    private val reading = Mutex()
    private var known: Everything? = null

    override fun open(filter: SummaryFilter): SummaryPages {
        if (filter.isPlain && filter.order == SummaryOrder.Starred) {
            val pages = CursorPages { after -> read(after, PagedReader.PAGE_SIZE) }
            return SummaryPages { number -> SummaryPage(pages.page(number).map { it.toSummary() }) }
        }
        return SummaryPages {
            val all = everything()
            val found = all.items.filter(filter::matches)
            val sorted = filter.order.comparator?.let(found::sortedWith) ?: found
            SummaryPage(ListPage(sorted, hasMore = false), all.isCut)
        }
    }

    override suspend fun languages(): List<String> = everything().items.map { it.language?.name }.byFrequency()

    override fun forget() {
        known = null
    }

    /** 新しいものから [MAX_PAGES] ページまで。続けて条件を変えても、1 回だけ読む */
    private suspend fun everything(): Everything =
        reading.withLock {
            known ?: run {
                val items = mutableListOf<RepositorySummary>()
                var after: String? = null
                var pages = 0
                do {
                    val nodes = read(after, MAX_PAGE_SIZE)
                    items += nodes.firstPage().map { it.toSummary() }
                    after = nodes.next
                    pages++
                } while (after != null && pages < MAX_PAGES)
                Everything(items, isCut = after != null).also { known = it }
            }
        }

    private suspend fun read(
        after: String?,
        size: Int,
    ): Nodes<RepositorySummaryNode> =
        gitHub
            .graphql<StarsData>(STARS_QUERY) {
                put("login", login)
                put("after", after)
                put("size", size)
            }.readable
            .user
            ?.starredRepositories ?: Nodes.none()

    private class Everything(
        val items: List<RepositorySummary>,
        val isCut: Boolean,
    )

    private companion object {
        /** GitHub が 1 回に返す数の上限 */
        const val MAX_PAGE_SIZE = 100

        /** 続きは前のページの後にしか読めず、多いと時間がかかる */
        const val MAX_PAGES = 20
        const val STARS_QUERY = """
            query(${'$'}login: String!, ${'$'}after: String, ${'$'}size: Int!) {
              user(login: ${'$'}login) {
                starredRepositories(
                  first: ${'$'}size, after: ${'$'}after, orderBy: {field: STARRED_AT, direction: DESC}
                ) { ${Nodes.PAGE_INFO} nodes { ${RepositorySummaryNode.FIELDS} } }
              }
            }
        """
    }
}

@Serializable
private class StarsData(
    val user: StarsUser? = null,
)

@Serializable
private class StarsUser(
    val starredRepositories: Nodes<RepositorySummaryNode>,
)
