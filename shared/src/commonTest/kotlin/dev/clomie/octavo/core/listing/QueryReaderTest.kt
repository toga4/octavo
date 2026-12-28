package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PageInfo
import dev.clomie.octavo.core.github.SEARCH_LIMIT
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class QueryReaderTest {
    private var result = QueryResult<String>()
    private var total = 3
    private var error: String? = null
    private val asked = mutableListOf<String>()

    /** 初めの文は、読み直すまで探さない。同じ文でもう一度探しても、読んだものを残す */
    @Test
    fun waitsForReload() =
        runTest {
            val reader = reader(query = "a")
            reader.search("a")
            advanceUntilIdle()
            assertEquals(emptyList(), asked)

            reader.reload()
            assertEquals(listOf("a 1"), result.list?.items)
        }

    /** 先頭のページで読めなかったものの説明を、続きを読んでも残し、読み直すと消す */
    @Test
    fun keepsErrorOfFirstPage() =
        runTest {
            val reader = reader()
            error = "restricted"
            reader.search("a")
            advanceUntilIdle()
            error = null
            reader.readMore()
            advanceUntilIdle()
            assertEquals("restricted", result.error)
            assertEquals(listOf("a 1", "a 2"), result.list?.items)

            reader.reload()
            assertEquals(null, result.error)
        }

    /** GitHub が返す分をすべて読んでから、残りがあることを見せる */
    @Test
    fun tellsLimitAfterLastPage() =
        runTest {
            total = SEARCH_LIMIT + 1
            val reader = reader()
            reader.search("a")
            advanceUntilIdle()
            assertEquals(false, result.isCut)

            reader.readMore()
            advanceUntilIdle()
            assertEquals(true, result.isCut)
        }

    private fun TestScope.reader(query: String? = null) =
        QueryReader(
            TaskRunner(this) {},
            key = { it },
            find = { words, after ->
                asked += words
                val page = if (after == null) 1 else 2
                val next = PageInfo(hasNextPage = page == 1, endCursor = "$page")
                FoundPage(Nodes(listOf("$words $page"), next), total, error)
            },
            onChange = { result = it },
            query = query,
        )
}
