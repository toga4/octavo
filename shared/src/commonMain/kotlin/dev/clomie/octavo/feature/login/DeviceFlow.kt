package dev.clomie.octavo.feature.login

import dev.clomie.octavo.core.github.Credentials
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.GitHubJson
import dev.clomie.octavo.core.github.OAuthClient
import dev.clomie.octavo.core.github.TokenResponse
import dev.clomie.octavo.core.github.readingResponse
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.seconds

/**
 * OAuth の device flow で、アクセストークンを受け取る。
 *
 * https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps#device-flow
 */
class DeviceFlow(
    private val oauth: OAuthClient,
) {
    /** GitHub の画面に入力するコードを受け取る。[extraScope] があれば、普段の許可に足して頼む */
    suspend fun requestCode(extraScope: String? = null): DeviceCode {
        val scopes = listOfNotNull(SCOPES, extraScope).joinToString(" ")
        val body = oauth.post("https://github.com/login/device/code", "scope" to scopes)
        return readingResponse { GitHubJson.decodeFromString(body) }
    }

    /** 利用者が GitHub の画面で答えるまで待つ */
    suspend fun awaitAnswer(code: DeviceCode): Answer {
        var interval = code.interval
        while (true) {
            delay(interval.seconds)
            val response = poll(code)
            response.credentials?.let { return Answer.Approved(it) }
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
            oauth.requestToken(
                "device_code" to code.deviceCode,
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
            )
        } catch (e: GitHubException) {
            if (e.isTemporary) TokenResponse(error = "authorization_pending") else throw e
        }

    sealed interface Answer {
        class Approved(
            val credentials: Credentials,
        ) : Answer

        data object Denied : Answer

        data object Expired : Answer
    }

    private companion object {
        /** 非公開のリポジトリの読み書き・チームへのレビュー依頼の読み取り・フォローの付け外しに使う権限 */
        const val SCOPES = "repo read:org user:follow project read:packages"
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
