package dev.clomie.octavo.core.github

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonObject

// 応答に読むものが無い変更。失敗の扱いは、GitHubClient の change にある

/** [path] か、その中の [body] に書いたものを消す */
suspend fun GitHubClient.delete(
    vararg path: String,
    body: JsonObject? = null,
) = change(HttpMethod.Delete, path.asList(), body)

suspend fun GitHubClient.patch(vararg path: String) = change(HttpMethod.Patch, path.asList(), body = null)
