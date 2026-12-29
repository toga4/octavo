package dev.clomie.octavo

import dev.clomie.octavo.core.attribute.MilestoneApi
import dev.clomie.octavo.core.discussion.CategoryApi
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.github.TokenStore
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.listing.ItemFilterApi
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.query.QueryApi
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** トークンの期限が切れないログイン */
fun fakeSession(store: TokenStore = FakeTokenStore("token-1")) = Session(store, refresh = { null })

/** 問い合わせの本文から [answer] が決めた応答を返す GitHub */
suspend fun fakeGitHub(answer: suspend (body: String) -> String): GitHubClient {
    val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
    return GitHubClient(testEngine { respond(answer(it.body.toByteArray().decodeToString())) }, session)
}

/** GraphQL の問い合わせの本文と、REST の要求を見て応答を決める GitHub。要求の記録を読むために、通信の部分も返す */
suspend fun fakeRestGitHub(
    handler: suspend MockRequestHandleScope.(request: HttpRequestData, body: String) -> HttpResponseData,
): Pair<GitHubClient, MockEngine> {
    val engine = testEngine { handler(it, it.body.toByteArray().decodeToString()) }
    val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
    return GitHubClient(engine, session) to engine
}

/** 失敗の応答 */
fun MockRequestHandleScope.status(
    status: HttpStatusCode,
    message: String,
): HttpResponseData = respond("""{"message": "$message"}""", status)

/** GraphQL の一覧の 1 ページ。[next] は、続きがあるときの位置 */
fun nodes(
    vararg nodes: String,
    next: String? = null,
): String {
    val pageInfo = """{"hasNextPage": ${next != null}, "endCursor": ${next?.let { "\"$it\"" }}}"""
    return """{"pageInfo": $pageInfo, "nodes": [${nodes.joinToString()}]}"""
}

/** 検索の応答の 1 ページ。[total] は、条件に合う数である */
fun found(
    vararg items: String,
    next: String? = null,
    total: Int = items.size,
): String = """{"total": $total, """ + nodes(*items, next = next).drop(1)

/** GraphQL の要求の本文から、`$ids` に渡した ID を読む */
fun String.sentIds(): List<String> =
    Json
        .parseToJsonElement(this)
        .jsonObject
        .getValue("variables")
        .jsonObject["ids"]
        ?.jsonArray
        .orEmpty()
        .map { it.jsonPrimitive.content }

/** 検索の条件の値の候補を [gitHub] から読む */
fun queryApi(gitHub: GitHubClient) =
    QueryApi(gitHub, LabelApi(gitHub), MilestoneApi(gitHub), PeopleApi(gitHub), CategoryApi(gitHub))

fun itemFilterApi(gitHub: GitHubClient) = ItemFilterApi(gitHub, LabelApi(gitHub), CategoryApi(gitHub), queryApi(gitHub))
