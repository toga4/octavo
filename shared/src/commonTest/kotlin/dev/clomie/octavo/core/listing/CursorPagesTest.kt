package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PageInfo
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CursorPagesTest {
    @Test
    fun readsNextFromLastPosition() =
        runTest {
            val asked = mutableListOf<String?>()
            val pages =
                CursorPages { after ->
                    asked += after
                    Nodes(
                        listOf("$after"),
                        PageInfo(hasNextPage = after != "b", endCursor = if (after == null) "a" else "b"),
                    )
                }

            assertEquals(listOf("null"), pages.items(1))
            assertEquals(listOf("a"), pages.items(2))
            assertEquals(listOf("b"), pages.items(3))
            // 最後のページの後には、何も無い
            assertEquals(emptyList(), pages.items(4))
            // 先頭から読み直しても、続きの位置を引き継ぐ
            assertEquals(listOf("null"), pages.items(1))
            assertEquals(listOf("a"), pages.items(2))
            assertEquals(listOf(null, "a", "b", null, "a"), asked)
        }

    private suspend fun CursorPages<String>.items(page: Int) = page(page).items
}
