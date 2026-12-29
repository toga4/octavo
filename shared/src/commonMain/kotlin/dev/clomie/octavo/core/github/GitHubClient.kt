package dev.clomie.octavo.core.github

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.Buffer

/** api.github.com を、ログイン中の利用者として呼ぶ。応答は大きいことがあるため、画面を描くスレッドではなく、[engine] のスレッドで読む */
class GitHubClient(
    private val engine: HttpClientEngine,
    private val session: Session,
) {
    /** 読んだものの題名 */
    val titles: KnownTitles get() = session.titles

    /** ログイン中の利用者の名前 */
    val viewerLogin: MutableStateFlow<String?> get() = session.viewerLogin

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

    /** 転送先を自分で読む要求に使う。ktor が転送をたどると、転送先に送る項目を ktor の実装に任せることになる */
    private val noRedirect = http.config { followRedirects = false }

    /**
     * GitHub が転送するファイル (Actions のログなど) の取得に使う。
     *
     * 転送先は GitHub の API とは別のホストなので、トークンを送らないように、認証と既定の項目を持たせない。
     */
    private val bare =
        HttpClient(engine) {
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }

    /** GraphQL を呼び、`data` を [deserializer] で読む。必ず要る項目が null なら、GitHub が返した理由を添えて失敗にする */
    suspend fun <T> graphql(
        query: String,
        variables: JsonObject,
        deserializer: DeserializationStrategy<T>,
        /** 普段のログインでは頼まない許可が要るときの、その名前 */
        scope: String? = null,
    ): GraphQlResponse<T> =
        withContext(engine.dispatcher) {
            val body =
                buildJsonObject {
                    put("query", query)
                    put("variables", variables)
                }
            val response =
                send(HttpMethod.Post, listOf("graphql"), scope) {
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
            val envelope = readingResponse { GitHubJson.decodeFromString<Envelope>(response) }
            try {
                GraphQlResponse(GitHubJson.decodeFromJsonElement(deserializer, envelope.data), envelope.errors)
            } catch (e: IllegalArgumentException) {
                throw envelope.errors.firstOrNull()?.toException() ?: GitHubException.Unreadable(e)
            }
        }

    /** 権限が足りないために [request] が失敗したら、利用者に許可を足してもらうまで待ち、もう 1 回だけ送る */
    suspend fun <T> askingScopes(request: suspend () -> T): T =
        try {
            request()
        } catch (e: GitHubException.MissingScope) {
            if (!session.addScopes(e.scope)) throw e
            request()
        }

    @Serializable
    private class Envelope(
        val data: JsonElement = JsonNull,
        val errors: List<GraphQlError> = emptyList(),
    )

    /** REST API を読み、応答を [deserializer] で読む */
    suspend fun <T> get(
        path: List<String>,
        query: Map<String, String>,
        deserializer: DeserializationStrategy<T>,
        /** 項目を足した形で受け取るときの、応答の形式 */
        accept: String = JSON,
        /** 読むのに要る許可。アプリが頼む許可を増やす前からのログインに無いことがあるものだけを渡す */
        scope: String? = null,
    ): T =
        withContext(engine.dispatcher) {
            val response =
                send(HttpMethod.Get, path, scope) {
                    query.forEach { (name, value) -> parameter(name, value) }
                    headers[HttpHeaders.Accept] = accept
                }
            readingResponse { GitHubJson.decodeFromString(deserializer, response) }
        }

    /** REST API が [accept] の形式で返す中身を、文字に直さずに返す */
    suspend fun read(
        path: List<String>,
        query: Map<String, String>,
        accept: String,
    ): ByteArray {
        val reply =
            call(http, HttpMethod.Get, path) {
                query.forEach { (name, value) -> parameter(name, value) }
                headers[HttpHeaders.Accept] = accept
            }
        failUnlessSuccess(reply.status, reply.text)
        return reply.bytes
    }

    /**
     * REST API の PUT で、GitHub の状態を変え、応答を [deserializer] で読む。
     *
     * GitHub が受け付けなければ、返した理由を添えて失敗にする。
     * [alsoReads] の状態コードは失敗にせず、成功と同じように応答を読む。
     */
    suspend fun <T> put(
        path: List<String>,
        alsoReads: Set<Int>,
        body: JsonObject,
        deserializer: DeserializationStrategy<T>,
    ): T {
        val reply =
            call(http, HttpMethod.Put, path) {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        if (reply.status.value !in alsoReads) failUnlessSuccess(reply.status, reply.text)
        return readingResponse { GitHubJson.decodeFromString(deserializer, reply.text) }
    }

    /** REST API の [method] で、GitHub の状態を変える。既に変わっていれば、何もしない。GitHub が受け付けなければ、返した理由を添えて失敗にする */
    suspend fun change(
        method: HttpMethod,
        path: List<String>,
        body: JsonObject?,
    ) {
        val reply =
            call(http, method, path) {
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
            }
        if (reply.status != HttpStatusCode.NotModified) failUnlessSuccess(reply.status, reply.text)
    }

    /** REST API の POST。応答の文をそのまま返す。GitHub が受け付けなければ、返した理由を添えて失敗にする */
    suspend fun post(
        path: List<String>,
        body: JsonObject,
    ): String =
        send(HttpMethod.Post, path) {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }

    /**
     * GitHub が別のホストへ転送するファイル (Actions のジョブのログなど) の、後ろの [maxBytes] バイトまでを返す。
     *
     * ファイルは数 MB から数十 MB になることがある。
     * 転送先が範囲の指定に応じれば後ろだけを読み、応じなければ、読みながら後ろだけを残す。
     * 転送先のホストにはトークンを送らない。転送先の URL は署名を含むため、失敗の文にも含めない。
     * 始まりが途中で切れた最初の行は捨てる。
     */
    suspend fun downloadTail(
        vararg path: String,
        maxBytes: Int,
    ): FileTail {
        val location = locate(path.asList(), JSON)
        try {
            // 転送先が使う Azure Blob は、末尾からの範囲 (`bytes=-N`) を無視するため、大きさを先に調べる
            val probe =
                permits.withPermit {
                    bare.prepareGet(location) { header(HttpHeaders.Range, "bytes=0-0") }.execute { response ->
                        if (response.status == HttpStatusCode.PartialContent) {
                            Probe(
                                size = response.headers[HttpHeaders.ContentRange]?.substringAfter('/')?.toLongOrNull(),
                            )
                        } else {
                            failUnlessSuccess(response.status, "")
                            // 範囲の指定を無視した応答は、ファイル全体である
                            Probe(whole = response.bodyAsChannel().readTail(maxBytes))
                        }
                    }
                }
            val start = maxOf(0L, (probe.size ?: 0L) - maxBytes)
            val tail =
                probe.whole
                    ?: permits.withPermit {
                        bare.prepareGet(location) { header(HttpHeaders.Range, "bytes=$start-") }.execute { response ->
                            failUnlessSuccess(response.status, "")
                            response.bodyAsChannel().readTail(maxBytes)
                        }
                    }
            val isCut = start > 0 || tail.isCut
            return FileTail((if (isCut) tail.text.substringAfter('\n', "") else tail.text).removePrefix(BOM), isCut)
        } catch (e: IOException) {
            // 時間切れの例外は、署名つきの URL を文に含む
            throw GitHubException.Offline(IOException("Can't download the file (${e::class.simpleName})"))
        }
    }

    /**
     * [accept] の形式で頼んだ [path] のファイルの、転送先の URL を返す。
     *
     * URL は署名を含み、知っている人ならだれでも、しばらくの間ファイルを読める。画面やログに出さない。
     * リポジトリの名前を変えた後は、GitHub の API が別のパスの API へ転送する。
     * その転送先は、トークンを付けて読み直す。
     */
    suspend fun locate(
        path: List<String>,
        accept: String,
    ): String {
        var current = path
        repeat(MAX_API_REDIRECTS) { _ ->
            val reply = call(noRedirect, HttpMethod.Get, current) { headers[HttpHeaders.Accept] = accept }
            if (reply.status.value !in REDIRECT_STATUSES) failUnlessSuccess(reply.status, reply.text)
            // 転送先が https でなければ、署名つきの URL を暗号化せずに送ることになる
            val location =
                reply.headers[HttpHeaders.Location]?.takeIf { it.startsWith("https://") }
                    ?: throw GitHubException.Unreadable(IllegalArgumentException("Redirect without a location"))
            val url = Url(location)
            if (url.host != API_HOST) return location
            current = url.segments
        }
        throw GitHubException.Unreadable(IllegalArgumentException("Too many redirects"))
    }

    /** 範囲を指定した問い合わせの応答。範囲を無視した転送先は、ファイル全体を [whole] に残す */
    private class Probe(
        val size: Long? = null,
        val whole: Tail? = null,
    )

    private class Reply(
        val status: HttpStatusCode,
        val headers: Headers,
        val bytes: ByteArray,
    ) {
        val text by lazy { bytes.decodeToString() }

        /** 使える回数を使い切った。GitHub は、403 か 429 で断る */
        val isLimited: Boolean
            get() =
                status == HttpStatusCode.TooManyRequests ||
                    (status == HttpStatusCode.Forbidden && headers["X-RateLimit-Remaining"] == "0")

        /**
         * トークンの持つ許可に [scope] が無い。GitHub は、トークンの許可を応答のヘッダーで返す。
         *
         * 成功の応答でも確かめる。見せられないものを除いた一覧が返ると、足りないことに気付けないためである。
         */
        fun lacks(scope: String): Boolean {
            val granted = headers["X-OAuth-Scopes"]?.split(',')?.map { it.trim() } ?: return false
            return scope !in granted
        }
    }

    /**
     * 同時に送る要求の数を絞る。
     *
     * OkHttp も、同じホストへの同時の要求を決まった数までにして、残りを待たせる。
     * 待つ時間を [HttpTimeout] の時間切れに数えないように、要求を [http] に渡す前に、ここで順番を待つ。
     */
    private val permits = Semaphore(MAX_CONCURRENT_REQUESTS)

    private suspend fun send(
        method: HttpMethod,
        path: List<String>,
        scope: String? = null,
        configure: HttpRequestBuilder.() -> Unit,
    ): String {
        val reply = call(http, method, path, configure)
        if (reply.isLimited) throw GitHubException.TooManyRequests()
        if (scope != null && reply.lacks(scope)) throw GitHubException.MissingScope(scope)
        failUnlessSuccess(reply.status, reply.text)
        return reply.text
    }

    /** 利用者のトークンを付けて GitHub の API を呼ぶ。応答が成功かどうかは確かめない */
    private suspend fun call(
        client: HttpClient,
        method: HttpMethod,
        path: List<String>,
        configure: HttpRequestBuilder.() -> Unit,
    ): Reply {
        val signedIn = session.state.value as? Session.State.SignedIn ?: throw GitHubException.SignedOut()

        suspend fun request(token: String): Reply =
            permits.withPermit {
                val response =
                    client.request {
                        this.method = method
                        // 名前が `/` を含むもの (container の Package など) を、別の区切りに分けさせない
                        url { appendPathSegments(path, encodeSlash = true) }
                        header(HttpHeaders.Accept, JSON)
                        bearerAuth(token)
                        configure()
                    }
                Reply(response.status, response.headers, response.bodyAsBytes())
            }
        try {
            val token = signedIn.token
            val reply = request(token)
            if (reply.status != HttpStatusCode.Unauthorized) return reply
            // GitHub は拒んだ要求を実行していないため、送り直しても、変更が二重にならない
            session.renew(token)?.let { return request(it) }
            if (http.rejects(token)) {
                session.expire(token)
                throw GitHubException.SignedOut()
            }
            return request(token)
        } catch (e: IOException) {
            throw GitHubException.Offline(e)
        }
    }

    companion object {
        /** GitHub が勧める、REST API の応答の形式 */
        const val JSON = "application/vnd.github+json"

        /** ファイルの中身を、そのまま返させる形式 */
        const val RAW = "application/vnd.github.raw+json"

        /** Markdown などを、GitHub の Web と同じ HTML にして返させる形式 */
        const val HTML = "application/vnd.github.html+json"
        private const val CONNECT_TIMEOUT_MILLIS = 10_000L
        private const val REQUEST_TIMEOUT_MILLIS = 30_000L

        /**
         * 同時に送る要求の数の上限。
         *
         * 1 つの画面を開くときと、一覧の見えている行の状態を分けて読むときに、待たせずに送れる数にする。
         * GitHub は、同時の要求が 100 を超えると断る。
         */
        const val MAX_CONCURRENT_REQUESTS = 16
        private val REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)
        private const val MAX_API_REDIRECTS = 3
        private const val API_HOST = "api.github.com"
        private const val BOM = "\uFEFF"
    }
}

/** ファイルの後ろの部分 */
class FileTail(
    val text: String,
    /** 大きすぎて、前を省いた */
    val isCut: Boolean,
)

internal val GitHubJson = Json { ignoreUnknownKeys = true }

/** [block] で GitHub の応答を読む。読めなければ、アプリを落とさずに失敗として扱う */
internal inline fun <T> readingResponse(block: () -> T): T =
    try {
        block()
    } catch (e: IllegalArgumentException) {
        throw GitHubException.Unreadable(e)
    }

private fun failUnlessSuccess(
    status: HttpStatusCode,
    body: String,
) {
    if (!status.isSuccess()) {
        throw GitHubException
            .BadStatus(status.value, ErrorBody.reasonIn(body) ?: status.toString())
    }
}

/** 後ろの [maxBytes] バイトまでを残しながら、最後まで読む */
private suspend fun ByteReadChannel.readTail(maxBytes: Int): Tail {
    val tail = Buffer()
    val chunk = ByteArray(CHUNK_BYTES)
    var isCut = false
    while (true) {
        val count = readAvailable(chunk)
        if (count < 0) return Tail(tail.readUtf8(), isCut)
        tail.write(chunk, 0, count)
        if (tail.size > maxBytes) {
            tail.skip(tail.size - maxBytes)
            isCut = true
        }
    }
}

private class Tail(
    val text: String,
    val isCut: Boolean,
)

private const val CHUNK_BYTES = 8192
