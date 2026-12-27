package dev.clomie.octavo.core.github

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * github.com の OAuth の窓口を、このアプリとして呼ぶ。
 *
 * https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps
 */
class OAuthClient(
    engine: HttpClientEngine,
    private val clientId: String,
) {
    private val http =
        HttpClient(engine) {
            install(HttpTimeout) { requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS }
        }

    /** [refreshToken] を、新しいトークンの組に替える。GitHub が受け付けなければ null を返す */
    suspend fun refresh(refreshToken: String): Credentials? =
        requestToken("grant_type" to "refresh_token", "refresh_token" to refreshToken).credentials

    internal suspend fun requestToken(vararg values: Pair<String, String>): TokenResponse {
        val body = post("https://github.com/login/oauth/access_token", *values)
        return readingResponse { GitHubJson.decodeFromString(body) }
    }

    internal suspend fun post(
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

    private companion object {
        const val REQUEST_TIMEOUT_MILLIS = 30_000L
    }
}

/** トークンを頼んだ応答。GitHub は、断るときも HTTP の成功で返す */
@Serializable
internal class TokenResponse(
    @SerialName("access_token") private val accessToken: String? = null,
    @SerialName("refresh_token") private val refreshToken: String? = null,
    val error: String? = null,
    @SerialName("error_description") private val errorDescription: String? = null,
    val interval: Int? = null,
) {
    val credentials get() = accessToken?.let { Credentials(it, refreshToken) }
    val reason get() = errorDescription ?: error ?: "No token in the response from GitHub"
}
