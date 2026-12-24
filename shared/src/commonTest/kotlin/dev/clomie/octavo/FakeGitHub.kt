package dev.clomie.octavo

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Session
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray

/** 問い合わせの本文から [answer] が決めた応答を返す GitHub */
suspend fun fakeGitHub(answer: suspend (body: String) -> String): GitHubClient {
    val session = Session(FakeTokenStore("token-1")).apply { restore() }
    return GitHubClient(MockEngine { respond(answer(it.body.toByteArray().decodeToString())) }, session)
}

/** GraphQL の一覧の 1 ページ。[next] は、続きがあるときの位置 */
fun nodes(
    vararg nodes: String,
    next: String? = null,
): String {
    val pageInfo = """{"hasNextPage": ${next != null}, "endCursor": ${next?.let { "\"$it\"" }}}"""
    return """{"pageInfo": $pageInfo, "nodes": [${nodes.joinToString()}]}"""
}
