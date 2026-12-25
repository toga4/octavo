package dev.clomie.octavo.core.github

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/**
 * GitHub が [token] を無効にしたかを確かめる。
 *
 * 有効なトークンも、GitHub の不調で拒まれることがある。
 * 1 回の応答で消すと、利用者が認証をやり直すことになるため、間を空けて何度か確かめ、すべて拒まれたときだけ true を返す。
 */
internal suspend fun HttpClient.rejects(token: String): Boolean {
    for (wait in CHECK_INTERVALS) {
        delay(wait)
        // この API を呼んでも、利用者が 1 時間に送れる要求の数は減らない
        if (get("rate_limit") { bearerAuth(token) }.status != HttpStatusCode.Unauthorized) return false
    }
    return true
}

private val CHECK_INTERVALS = listOf(1.seconds, 3.seconds)
