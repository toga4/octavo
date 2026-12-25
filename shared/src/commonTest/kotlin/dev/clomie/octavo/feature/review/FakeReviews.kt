package dev.clomie.octavo.feature.review

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** レビューを受け付ける GitHub。差分のファイルを 1 ページに 100 件ずつ返す */
internal class FakeReviews {
    var head = "head"
    var pendingReviews = 0
    var isOffline = false

    /** ファイル名と patch */
    var files = mapOf("src/Line.kt" to PATCH)

    /** 受け取った `addPullRequestReview` の入力 */
    val sent = mutableListOf<JsonObject>()

    suspend fun client(): GitHubClient {
        val engine =
            testEngine { request ->
                if (isOffline) throw IOException("接続できない")
                val body = request.body.toByteArray().decodeToString()
                respond(
                    when {
                        request.url.encodedPath.endsWith("/files") -> {
                            val page = request.url.parameters["page"]!!.toInt()
                            files.entries.drop((page - 1) * PAGE_SIZE).take(PAGE_SIZE).joinToString(",", "[", "]") {
                                """{"filename": "${it.key}", "patch": ${Json.encodeToString(it.value)}}"""
                            }
                        }

                        "addPullRequestReview" in body -> {
                            val variables =
                                Json
                                    .parseToJsonElement(body)
                                    .jsonObject
                                    .getValue("variables")
                                    .jsonObject
                            sent += variables.getValue("input").jsonObject
                            """{"data": {}}"""
                        }

                        else -> {
                            """{"data": {"repository": {"pullRequest": {
                                "id": "pull-1", "headRefOid": "$head",
                                "author": {"__typename": "User", "login": "hana-k"},
                                "reviews": {"totalCount": $pendingReviews}
                            }}}}"""
                        }
                    },
                )
            }
        return GitHubClient(engine, Session(FakeTokenStore("token-1")).apply { restore() })
    }

    companion object {
        val ref = PullRequestRef("toga4", "octavo", 42)

        const val PATCH = "@@ -10,3 +10,4 @@\n fun a() {\n-    old()\n+    first()\n+    second()\n }"
        private const val PAGE_SIZE = 100

        fun note(
            id: Int,
            code: List<String>,
            start: Int,
            path: String = "src/Line.kt",
            side: DiffSide = DiffSide.After,
        ) = Note(id, ref, path, side, start, start + code.size - 1, code, text = "コメント $id")
    }
}
