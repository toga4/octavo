package dev.clomie.octavo.core.formula

import android.content.Context
import androidx.concurrent.futures.await
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.JavaScriptException
import androidx.javascriptengine.JavaScriptIsolate
import androidx.javascriptengine.JavaScriptSandbox
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** WebView の JavaScript エンジンを、権限も通信も無い、アプリとは別のプロセスで動かす */
class SandboxScriptEngine private constructor(
    private val sandbox: JavaScriptSandbox,
    private val isolate: JavaScriptIsolate,
) : ScriptEngine {
    override suspend fun evaluate(script: String): String =
        try {
            isolate.evaluateJavaScriptAsync(script).await()
        } catch (e: JavaScriptException) {
            throw ScriptException(e)
        }

    override fun close() {
        isolate.close()
        sandbox.close()
    }

    companion object {
        private const val MAX_HEAP_BYTES = 128L * 1024 * 1024

        /**
         * 同時に 1 つしか開けない。途中でやめて閉じ忘れることが無いように、開き終わるまで待つ。
         *
         * WebView の更新中のように、プロセスを開けないときの例外の型は、RuntimeException としか決まっていない。
         */
        @Suppress("TooGenericExceptionCaught")
        suspend fun open(context: Context): ScriptEngine =
            withContext(NonCancellable) {
                try {
                    val sandbox = JavaScriptSandbox.createConnectedInstanceAsync(context).await()
                    SandboxScriptEngine(sandbox, sandbox.createIsolate(settings(sandbox)))
                } catch (e: RuntimeException) {
                    throw ScriptException(e)
                }
            }

        private fun settings(sandbox: JavaScriptSandbox) =
            IsolateStartupParameters().apply {
                if (sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE)) {
                    maxHeapSizeBytes = MAX_HEAP_BYTES
                }
            }
    }
}
