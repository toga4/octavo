package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.formula.GraalScriptEngine
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** 図のページのスクリプトを、大きさを変えられるだけの見せかけのページで動かす。図は 196 x 386 とする */
class DiagramScriptTest {
    /** 枠が図の比になる前に見せると、縮んだ図が見えてから動く */
    @Test
    fun hidesDiagramUntilFrameFits() =
        runPage(width = 308, height = 160) {
            receive(isZoomable = false)
            assertEquals("196 386", evaluate("sent.join()"))
            assertEquals("hidden", visibility())

            resize(width = 196, height = 160)
            assertEquals("hidden", visibility())

            resize(width = 196, height = 386)
            assertEquals("visible", visibility())
        }

    /** 前に開いたときの大きさを覚えていれば、枠は初めから図の比になっている。画素の数に合わせた丸めは、違いとみなさない */
    @Test
    fun showsDiagramInFittingFrame() =
        runPage(width = 98, height = 194) {
            receive(isZoomable = false)

            assertEquals("undefined", visibility())
        }

    @Test
    fun showsZoomableDiagramInAnyFrame() =
        runPage(width = 412, height = 915) {
            receive(isZoomable = true)

            assertEquals("undefined", visibility())
        }

    @Test
    fun neverKeepsDiagramHidden() =
        runPage(width = 308, height = 160) {
            receive(isZoomable = false)

            run("timers.forEach((run) => run())")

            assertEquals("visible", visibility())
        }

    private fun runPage(
        width: Int,
        height: Int,
        block: suspend GraalScriptEngine.() -> Unit,
    ) = runTest {
        val script = checkNotNull(DiagramPage.fileOf("${DiagramPage.ORIGIN}/diagram.js")).read().decodeToString()
        val engine = GraalScriptEngine()
        try {
            engine.run(PAGE)
            engine.resize(width, height)
            engine.run(script)
            engine.block()
        } finally {
            engine.close()
        }
    }

    private suspend fun GraalScriptEngine.run(script: String) {
        val _ = evaluate(script)
    }

    private suspend fun GraalScriptEngine.receive(isZoomable: Boolean) {
        val message = DiagramRequest("graph TD", emptyMap()).toMessage(isZoomable)
        run("listeners.message[0]({ data: '$message', ports: [{ postMessage: (text) => sent.push(text) }] })")
    }

    private suspend fun GraalScriptEngine.resize(
        width: Int,
        height: Int,
    ) = run("innerWidth = $width; innerHeight = $height; listeners.resize.forEach((run) => run())")

    private suspend fun GraalScriptEngine.visibility() = evaluate("String(drawn.style.visibility)")

    private companion object {
        const val PAGE =
            """
            var innerWidth, innerHeight;
            var listeners = { message: [], resize: [] };
            var timers = [];
            var sent = [];
            var addEventListener = (type, run) => listeners[type].push(run);
            var setTimeout = (run) => timers.push(run);
            var drawn = { style: {}, viewBox: { baseVal: { width: 195.4, height: 385.2 } } };
            var document = { body: {}, querySelector: () => drawn };
            var mermaid = { initialize() {}, render: async () => ({ svg: '' }) };
            """
    }
}
