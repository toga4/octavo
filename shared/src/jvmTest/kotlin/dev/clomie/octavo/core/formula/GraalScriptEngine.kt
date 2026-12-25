package dev.clomie.octavo.core.formula

import org.graalvm.polyglot.Context
import org.graalvm.polyglot.PolyglotException

/** 端末の代わりに、テストで JavaScript を動かす。端末と同じく、JavaScript の標準の機能だけを渡す */
class GraalScriptEngine : ScriptEngine {
    // JIT コンパイラーの無い JDK で動かすと、遅いことを警告する
    private val context = Context.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build()

    override suspend fun evaluate(script: String): String =
        try {
            context.eval("js", script).toString()
        } catch (e: PolyglotException) {
            throw ScriptException(e)
        }

    override fun close() = context.close(true)
}
