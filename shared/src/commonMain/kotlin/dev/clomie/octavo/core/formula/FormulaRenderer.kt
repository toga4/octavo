package dev.clomie.octavo.core.formula

import dev.clomie.octavo.resources.Res
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.time.Duration.Companion.seconds

/**
 * GitHub の Web と同じ MathJax で、数式を SVG にする。
 *
 * MathJax を動かす [ScriptEngine] は、数式を初めて描くときに [openEngine] で開き、しばらく使わなければ [scope] の中で閉じる。
 */
class FormulaRenderer(
    private val scope: CoroutineScope,
    private val openEngine: suspend () -> ScriptEngine,
) {
    private val mutex = Mutex()
    private var engine: ScriptEngine? = null
    private var closing: Job? = null

    suspend fun render(formula: Formula): FormulaResult =
        mutex.withLock {
            closing?.cancel()
            var isDone = false
            try {
                // 数式は、PR を書いただれかの入力である。終わらない処理を待ち続けない
                val reply = withTimeout(Timeout) { engine().evaluate("convert(${Json.encodeToString(formula)})") }
                isDone = true
                if (reply.isEmpty()) FormulaResult.Failed else Json.decodeFromString<FormulaResult.Drawn>(reply)
            } catch (_: ScriptException) {
                FormulaResult.Failed
            } catch (_: TimeoutCancellationException) {
                FormulaResult.Failed
            } finally {
                // 画面を閉じてやめたときも、読み込みの途中や、動いている途中のものを、次の数式に使わない
                if (isDone) closeLater() else close()
            }
        }

    private fun closeLater() {
        closing =
            scope.launch {
                delay(IdleTime)
                mutex.withLock { close() }
            }
    }

    private suspend fun engine(): ScriptEngine =
        engine ?: openEngine().also {
            engine = it
            for (file in listOf("mathjax.js", "convert.js")) {
                val _ = it.evaluate(Res.readBytes("files/formula/$file").decodeToString())
            }
        }

    private fun close() {
        engine?.close()
        engine = null
    }

    private companion object {
        val Timeout = 10.seconds
        val IdleTime = 30.seconds
    }
}
