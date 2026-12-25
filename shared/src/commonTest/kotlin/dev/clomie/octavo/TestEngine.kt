package dev.clomie.octavo

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.ContinuationInterceptor

/**
 * テストと同じスレッドと仮想の時計で応答する、偽の GitHub。
 *
 * `MockEngine` は、既定では問い合わせごとに別のスレッドで応答する。
 * そのため、同時に届いた問い合わせをテストのリストに残すと、書き込みが重なって記録が消えることがある。
 */
suspend fun testEngine(handler: MockRequestHandler): MockEngine {
    val clock = testDispatcher()
    return MockEngine(
        MockEngineConfig().apply {
            dispatcher = clock
            addHandler(handler)
        },
    )
}

/** `runTest` の中の処理を動かしている、仮想の時計 */
suspend fun testDispatcher(): CoroutineDispatcher =
    currentCoroutineContext()[ContinuationInterceptor] as CoroutineDispatcher
