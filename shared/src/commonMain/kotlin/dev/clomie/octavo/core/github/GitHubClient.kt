package dev.clomie.octavo.core.github

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.io.IOException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer

/** api.github.com を、ログイン中の利用者として呼ぶ */
class GitHubClient(
    engine: HttpClientEngine,
    private val session: Session,
) {
    private val http =
        HttpClient(engine) {
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
            defaultRequest {
                url("https://api.github.com/")
                header("X-GitHub-Api-Version", "2022-11-28")
            }
        }

    /**
     * GraphQL を呼び、`data` を [T] として返す。
     *
     * [allowPartial] を true にすると、一部の項目だけが読めないときに、読めた項目を返す。
     */
    suspend inline fun <reified T> graphql(
        query: String,
        allowPartial: Boolean = false,
        noinline variables: JsonObjectBuilder.() -> Unit = {},
    ): T = graphql(query, buildJsonObject(variables), allowPartial, serializer<T>())

    suspend fun <T> graphql(
        query: String,
        variables: JsonObject,
        allowPartial: Boolean,
        deserializer: DeserializationStrategy<T>,
    ): T {
        val body =
            buildJsonObject {
                put("query", query)
                put("variables", variables)
            }
        val response =
            send(HttpMethod.Post, listOf("graphql")) {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        return readingResponse { read(response, allowPartial, deserializer) }
    }

    private fun <T> read(
        response: String,
        allowPartial: Boolean,
        deserializer: DeserializationStrategy<T>,
    ): T {
        val root = GitHubJson.parseToJsonElement(response).jsonObject
        val data = root["data"]?.takeUnless { it is JsonNull }
        val error =
            root["errors"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("message")
                ?.jsonPrimitive
                ?.contentOrNull
        if (data == null || (error != null && !allowPartial)) {
            throw GitHubException.Failed(HttpStatusCode.OK.value, error ?: "GitHub の応答に data が無い")
        }
        return GitHubJson.decodeFromJsonElement(deserializer, data)
    }

    /** REST API を読み、応答を [T] として返す */
    suspend inline fun <reified T> get(
        vararg path: String,
        query: Map<String, String> = emptyMap(),
    ): T = get(path.asList(), query, serializer<T>())

    suspend fun <T> get(
        path: List<String>,
        query: Map<String, String>,
        deserializer: DeserializationStrategy<T>,
    ): T {
        val response = send(HttpMethod.Get, path) { query.forEach { (name, value) -> parameter(name, value) } }
        return readingResponse { GitHubJson.decodeFromString(deserializer, response) }
    }

    /** [commit] の時点の [path] の中身を返す */
    suspend fun fileContent(
        owner: String,
        repo: String,
        path: String,
        commit: String,
    ): String =
        send(HttpMethod.Get, listOf("repos", owner, repo, "contents") + path.split('/')) {
            parameter("ref", commit)
            headers[HttpHeaders.Accept] = "application/vnd.github.raw+json"
        }

    private suspend fun send(
        method: HttpMethod,
        path: List<String>,
        configure: HttpRequestBuilder.() -> Unit,
    ): String {
        val signedIn = session.state.value as? Session.State.SignedIn ?: throw GitHubException.SignedOut()
        try {
            val response =
                http.request {
                    this.method = method
                    url { appendPathSegments(path) }
                    header(HttpHeaders.Accept, "application/vnd.github+json")
                    bearerAuth(signedIn.token)
                    configure()
                }
            val text = response.bodyAsText()
            if (response.status == HttpStatusCode.Unauthorized) {
                session.signOut()
                throw GitHubException.SignedOut()
            }
            if (!response.status.isSuccess()) {
                throw GitHubException.Failed(response.status.value, errorMessage(text) ?: response.status.toString())
            }
            return text
        } catch (e: IOException) {
            throw GitHubException.Offline(e)
        }
    }

    private fun errorMessage(body: String): String? =
        try {
            GitHubJson
                .parseToJsonElement(body)
                .jsonObject["message"]
                ?.jsonPrimitive
                ?.contentOrNull
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 10_000L
        const val REQUEST_TIMEOUT_MILLIS = 30_000L
    }
}

internal val GitHubJson = Json { ignoreUnknownKeys = true }

/** [block] で GitHub の応答を読む。読めなければ、アプリを落とさずに失敗として扱う */
internal inline fun <T> readingResponse(block: () -> T): T =
    try {
        block()
    } catch (_: IllegalArgumentException) {
        throw GitHubException.Failed(HttpStatusCode.OK.value, "GitHub の応答を読めない")
    }
