package dev.clomie.octavo.feature.login

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.GitHubJson
import dev.clomie.octavo.core.github.readingResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.accept
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.coroutines.delay
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.seconds

/**
 * OAuth の device flow で、アクセストークンを受け取る。
 *
 * https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps#device-flow
 */
class DeviceFlow(
    engine: HttpClientEngine,
    private val clientId: String,
) {
    private val http = HttpClient(engine)

    /** GitHub の画面に入力するコードを受け取る */
    suspend fun requestCode(): DeviceCode {
        val body = post("https://github.com/login/device/code", "scope" to SCOPES)
        return readingResponse { GitHubJson.decodeFromString(body) }
    }

    /** 利用者が GitHub の画面で答えるまで待つ */
    suspend fun awaitAnswer(code: DeviceCode): Answer {
        var interval = code.interval
        while (true) {
            delay(interval.seconds)
            val response = poll(code)
            if (response.accessToken != null) return Answer.Approved(response.accessToken)
            when (response.error) {
                "authorization_pending" -> Unit
                "slow_down" -> interval = response.interval ?: (interval + SLOW_DOWN_SECONDS)
                "expired_token" -> return Answer.Expired
                "access_denied" -> return Answer.Denied
                else -> throw GitHubException.Refused(response.reason)
            }
        }
    }

    /** 一時的な失敗は、まだ答えていないものとして扱う。ブラウザで操作している間は、OS がアプリの通信を止めることがある */
    private suspend fun poll(code: DeviceCode): TokenResponse =
        try {
            val body =
                post(
                    "https://github.com/login/oauth/access_token",
                    "device_code" to code.deviceCode,
                    "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                )
            readingResponse { GitHubJson.decodeFromString(body) }
        } catch (e: GitHubException) {
            if (e.isTemporary) TokenResponse(error = "authorization_pending") else throw e
        }

    private suspend fun post(
        url: String,
        vararg values: Pair<String, String>,
    ): String {
        val form =
            parameters {
                append("client_id", clientId)
                values.forEach { (name, value) -> append(name, value) }
            }
        try {
            val response = http.submitForm(url, form) { accept(ContentType.Application.Json) }
            if (!response.status.isSuccess()) {
                throw GitHubException.BadStatus(response.status.value, response.status.toString())
            }
            return response.bodyAsText()
        } catch (e: IOException) {
            throw GitHubException.Offline(e)
        }
    }

    sealed interface Answer {
        // data class にすると toString がトークンを含み、ログに出るおそれがある
        class Approved(
            val token: String,
        ) : Answer

        data object Denied : Answer

        data object Expired : Answer
    }

    @Serializable
    private class TokenResponse(
        @SerialName("access_token") val accessToken: String? = null,
        val error: String? = null,
        @SerialName("error_description") private val errorDescription: String? = null,
        val interval: Int? = null,
    ) {
        val reason get() = errorDescription ?: error ?: "GitHub の応答にトークンが無い"
    }

    private companion object {
        /** 非公開のリポジトリの読み書き・チームへのレビュー依頼の読み取り・フォローの付け外しに使う権限 */
        const val SCOPES = "repo read:org user:follow"
        const val SLOW_DOWN_SECONDS = 5
    }
}

@Serializable
class DeviceCode(
    @SerialName("device_code") internal val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    internal val interval: Int,
)
