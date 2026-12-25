package dev.clomie.octavo.core.pick

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class ChoiceFinderTest {
    private val searched = mutableListOf<String>()
    private var shown = Choices<String>()
    private var isRefused = false

    /** 1 文字ごとには探さず、同じ言葉は 1 回だけ探す */
    @Test
    fun searchesAfterTypingPauses() =
        runTest {
            val finder = finder()
            finder.find("r")
            advanceTimeBy(100.milliseconds)
            finder.find("re")
            advanceUntilIdle()
            finder.find("re")
            advanceUntilIdle()

            assertEquals(listOf("re"), searched)
            assertEquals(Choices(listOf("re-1"), isSearching = false), shown)
        }

    /** 次の言葉を探す間は、前の候補を残す */
    @Test
    fun keepsItemsWhileSearching() =
        runTest {
            val finder = finder()
            finder.find("")
            advanceUntilIdle()

            finder.find("re")
            assertEquals(Choices(listOf("-1"), isSearching = true), shown)

            isRefused = true
            advanceUntilIdle()
            assertEquals(Choices(listOf("-1"), isSearching = false, error = "refused"), shown)
        }

    @Test
    fun searchesAgainAfterFailure() =
        runTest {
            val finder = finder()
            isRefused = true
            finder.find("")
            advanceUntilIdle()
            isRefused = false
            finder.find("")
            advanceUntilIdle()

            assertEquals(Choices(listOf("-1"), isSearching = false), shown)
        }

    private fun TestScope.finder() =
        ChoiceFinder(
            scope = this,
            search = { word ->
                searched += word
                if (isRefused) throw GitHubException.Refused("refused")
                listOf("$word-1")
            },
        ) { shown = it }
}
