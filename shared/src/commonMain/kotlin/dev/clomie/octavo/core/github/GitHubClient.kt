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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.io.IOException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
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

    /** GraphQL を呼び、`data` を [T] として返す。[T] に必ず要る項目が null なら、GitHub が返した理由を添えて失敗にする */
    suspend inline fun <reified T> graphql(
        query: String,
        noinline variables: JsonObjectBuilder.() -> Unit = {},
    ): GraphQlResponse<T> = graphql(query, buildJsonObject(variables), serializer<T>())

    suspend fun <T> graphql(
        query: String,
        variables: JsonObject,
        deserializer: DeserializationStrategy<T>,
    ): GraphQlResponse<T> {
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
        val envelope = readingResponse { GitHubJson.decodeFromString<Envelope>(response) }
        val error = envelope.errors.firstOrNull()?.message
        try {
            return GraphQlResponse(GitHubJson.decodeFromJsonElement(deserializer, envelope.data), error)
        } catch (e: IllegalArgumentException) {
            throw error?.let(GitHubException::Refused) ?: GitHubException.Unreadable(e)
        }
    }

    /** GraphQL の mutation の [name] を呼び、GitHub の状態を変える。GitHub が受け付けなければ、返した理由を添えて失敗にする */
    suspend fun mutate(
        name: String,
        input: JsonObjectBuilder.() -> Unit,
    ) {
        // GitHub の mutation の入力の型は、どれも mutation の名前から決まる
        val type = name.replaceFirstChar(Char::uppercaseChar) + "Input"
        val query = "mutation(\$input: $type!) { $name(input: \$input) { clientMutationId } }"
        val _ = graphql<JsonObject>(query) { putJsonObject("input", input) }.complete()
    }

    @Serializable
    private class Envelope(
        val data: JsonElement = JsonNull,
        val errors: List<Error> = emptyList(),
    ) {
        @Serializable
        class Error(
            val message: String,
        )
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

    /**
     * 同時に送る要求の数を絞る。
     *
     * OkHttp は同じホストへの同時の要求を 5 つまでにして、残りを待たせる。
     * 待つ時間を [HttpTimeout] の時間切れに数えないように、要求を [http] に渡す前に、ここで順番を待つ。
     */
    private val permits = Semaphore(MAX_CONCURRENT_REQUESTS)

    private suspend fun send(
        method: HttpMethod,
        path: List<String>,
        configure: HttpRequestBuilder.() -> Unit,
    ): String {
        val signedIn = session.state.value as? Session.State.SignedIn ?: throw GitHubException.SignedOut()
        try {
            val (status, text) =
                permits.withPermit {
                    val response =
                        http.request {
                            this.method = method
                            url { appendPathSegments(path) }
                            header(HttpHeaders.Accept, "application/vnd.github+json")
                            bearerAuth(signedIn.token)
                            configure()
                        }
                    response.status to response.bodyAsText()
                }
            if (status == HttpStatusCode.Unauthorized) {
                session.expire(signedIn.token)
                throw GitHubException.SignedOut()
            }
            if (!status.isSuccess()) {
                throw GitHubException.BadStatus(status.value, errorMessage(text) ?: status.toString())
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
        const val MAX_CONCURRENT_REQUESTS = 5
    }
}

internal val GitHubJson = Json { ignoreUnknownKeys = true }

/** [block] で GitHub の応答を読む。読めなければ、アプリを落とさずに失敗として扱う */
internal inline fun <T> readingResponse(block: () -> T): T =
    try {
        block()
    } catch (e: IllegalArgumentException) {
        throw GitHubException.Unreadable(e)
    }
