package dev.clomie.octavo.core.formula

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class FormulaRendererTest {
    private val log = mutableListOf<String>()

    /** 数式を受け取ったときの応答 */
    private var reply: suspend () -> String = { """{"svg": "", "width": 1, "ascent": 1, "descent": 0}""" }

    @Test
    fun reusesEngineUntilIdle() =
        runTest {
            val renderer = renderer()

            val _ = assertIs<FormulaResult.Drawn>(renderer.render(formula))
            advanceTimeBy(20.seconds)
            val _ = renderer.render(formula)
            advanceTimeBy(20.seconds)
            assertEquals(listOf("open"), log)

            advanceTimeBy(20.seconds)
            assertEquals(listOf("open", "close"), log)
            val _ = renderer.render(formula)
            assertEquals(listOf("open", "close", "open"), log)
        }

    /** 数式 1 つの失敗で、ほかの数式を描けなくしない */
    @Test
    fun reopensAfterFailure() =
        runTest {
            val renderer = renderer()
            val success = reply

            reply = { throw ScriptException(IllegalStateException("メモリーが足りない")) }
            assertEquals(FormulaResult.Failed, renderer.render(formula))
            reply = { awaitCancellation() }
            assertEquals(FormulaResult.Failed, renderer.render(formula))
            reply = success
            val _ = assertIs<FormulaResult.Drawn>(renderer.render(formula))

            assertEquals(listOf("open", "close", "open", "close", "open"), log)
        }

    /** 描いている途中で画面を閉じても、待っている別の画面の数式を描く */
    @Test
    fun drawsNextAfterCancellation() =
        runTest {
            val renderer = renderer()
            val success = reply
            val started = CompletableDeferred<Unit>()
            reply = {
                started.complete(Unit)
                awaitCancellation()
            }
            val abandoned = launch { val _ = renderer.render(formula) }
            started.await()
            val next = async { renderer.render(formula) }
            runCurrent()
            reply = success

            abandoned.cancel()

            val _ = assertIs<FormulaResult.Drawn>(next.await())
            assertEquals(listOf("open", "close", "open"), log)
        }

    private val formula = Formula("x", isBlock = false)

    private fun TestScope.renderer() =
        FormulaRenderer(backgroundScope) {
            log += "open"
            object : ScriptEngine {
                override suspend fun evaluate(script: String) = if (script.startsWith("convert(")) reply() else ""

                override fun close() {
                    log += "close"
                }
            }
        }
}
