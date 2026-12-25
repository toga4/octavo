package dev.clomie.octavo.core.formula

/** JavaScript を、アプリの機能にも通信にも触れられない場所で動かす */
interface ScriptEngine {
    /**
     * [script] を動かし、最後の式の文字列を返す。前に動かした [script] が作った関数を使える。
     *
     * 動かせなければ [ScriptException] を投げる。
     */
    suspend fun evaluate(script: String): String

    /** 使っているメモリーを解放し、動いている途中の処理をやめる */
    fun close()
}

class ScriptException(
    cause: Throwable,
) : Exception(cause)
