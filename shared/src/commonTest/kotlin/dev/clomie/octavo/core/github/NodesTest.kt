package dev.clomie.octavo.core.github

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class NodesTest {
    /** 要素の数と、続きの位置の形が分かっていれば、前のページを待たない */
    @Test
    fun readsCountedPagesTogether() =
        runTest {
            val requested = mutableListOf<String>()
            val isAllRequested = CompletableDeferred<Unit>()

            val all =
                page("a", "b", next = "Mg==", total = 5).all { after ->
                    requested += after
                    if (requested.size == 2) isAllRequested.complete(Unit)
                    isAllRequested.await()
                    if (after == "Mg==") page("c", "d", next = "NA==") else page("e")
                }

            assertEquals(listOf("a", "b", "c", "d", "e"), all)
            assertEquals(listOf("Mg==", "NA=="), requested)
        }

    /** 続きの位置の形は一覧によって違い、GitHub が変えることもある */
    @Test
    fun readsPagesInOrderWhenPositionIsUnknown() =
        runTest {
            val requested = mutableListOf<String>()

            val all =
                page("a", "b", next = "cursor-1", total = 5).all { after ->
                    requested += after
                    if (after == "cursor-1") page("c", "d", next = "cursor-2") else page("e")
                }

            assertEquals(listOf("a", "b", "c", "d", "e"), all)
            assertEquals(listOf("cursor-1", "cursor-2"), requested)
        }

    /** 数を読んだ後に増えた要素も読む */
    @Test
    fun readsItemsAddedWhileReading() =
        runTest {
            val all =
                page("a", "b", next = "Mg==", total = 3).all { after ->
                    if (after == "Mg==") page("c", "d", next = "NA==") else page("e")
                }

            assertEquals(listOf("a", "b", "c", "d", "e"), all)
        }

    private fun page(
        vararg values: String,
        next: String? = null,
        total: Int? = null,
    ) = Nodes(values.asList(), PageInfo(hasNextPage = next != null, endCursor = next), total)
}
