package dev.clomie.octavo.core.listing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class TypingPauseTest {
    @Test
    fun readsOnceAfterTyping() =
        runTest {
            val read = mutableListOf<String>()
            val typing = TypingPause(this)

            for (word in listOf("w", "wr", "wra")) {
                typing.change(isTyping = true) { read += word }
                advanceTimeBy(100.milliseconds)
            }
            assertEquals(emptyList(), read)
            advanceUntilIdle()

            assertEquals(listOf("wra"), read)
        }

    /** 打った言葉は、後から変えた条件にも入っている。待っていた分を読むと、同じ一覧を 2 回読む */
    @Test
    fun readsAtOnceWhenOtherConditionChanges() =
        runTest {
            val read = mutableListOf<String>()
            val typing = TypingPause(this)

            typing.change(isTyping = true) { read += "words" }
            typing.change(isTyping = false) { read += "words and label" }
            assertEquals(listOf("words and label"), read)
            advanceUntilIdle()

            assertEquals(listOf("words and label"), read)
        }
}
