package dev.clomie.octavo

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlin.coroutines.ContinuationInterceptor

/**
 * テストと同じスレッドと仮想の時計で応答する、偽の GitHub。
 *
 * `MockEngine` は、既定では問い合わせごとに別のスレッドで応答する。
 * そのため、同時に届いた問い合わせをテストのリストに残すと、書き込みが重なって記録が消えることがある。
 *
 * どんな問い合わせにも [handler] の応答を返すと、実際の GitHub が断る問い合わせに気付かない。
 * そのため、GraphQL の問い合わせは先に検査し、誤りがあれば、応答を待っているテストをその場で失敗させる。
 */
suspend fun testEngine(handler: MockRequestHandler): MockEngine {
    val clock = testDispatcher()
    val test = currentCoroutineContext().job
    return MockEngine(
        MockEngineConfig().apply {
            dispatcher = clock
            addHandler { request ->
                if (request.url.encodedPath == "/graphql") {
                    val problem = findGraphQlProblem(request.body.toByteArray().decodeToString())
                    if (problem != null) {
                        test.cancel(CancellationException(problem))
                        throw AssertionError(problem)
                    }
                }
                handler(request)
            }
        },
    )
}

/** GraphQL の要求の本文 [body] を GitHub のスキーマと照らし、GitHub が断る理由を返す。誤りが無ければ null を返す */
internal expect fun findGraphQlProblem(body: String): String?

/** `runTest` の中の処理を動かしている、仮想の時計 */
suspend fun testDispatcher(): CoroutineDispatcher =
    currentCoroutineContext()[ContinuationInterceptor] as CoroutineDispatcher
