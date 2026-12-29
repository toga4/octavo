package dev.clomie.octavo.feature.review

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.nodes
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals

/** レビューを受け付ける GitHub。差分のファイルを 1 ページに 100 件ずつ返す */
internal class FakeReviews {
    var head = "head"
    var isMine = false
    var isOffline = false

    /** 書きかけのレビュー。足したコメントも入れる */
    var pending: PendingReview? = null

    /** GitHub が、書きかけのレビューに足せるコメントの数。超えると接続を切る */
    var room = Int.MAX_VALUE

    /** GitHub が、コメントを付けられないと答える行 */
    var refusedLines = emptySet<Int>()

    /** ファイル名と patch */
    var files = mapOf("src/Line.kt" to PATCH)

    /** 受け取った `addPullRequestReview` の入力 */
    val sent = mutableListOf<JsonObject>()

    /** 受け取った `submitPullRequestReview` の入力 */
    val submitted = mutableListOf<JsonObject>()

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

                        "addPullRequestReviewThread" in body -> {
                            addThread(inputOf(body))
                        }

                        "addPullRequestReview" in body -> {
                            sent += inputOf(body)
                            """{"data": {}}"""
                        }

                        "submitPullRequestReview" in body -> {
                            submitted += inputOf(body)
                            pending = null
                            """{"data": {}}"""
                        }

                        "deletePullRequestReview" in body -> {
                            assertEquals(
                                pending?.id,
                                inputOf(body).getValue("pullRequestReviewId").jsonPrimitive.content,
                            )
                            pending = null
                            """{"data": {}}"""
                        }

                        "node(id:" in body -> {
                            """{"data": {"node": {"comments": ${comments(first = false)}}}}"""
                        }

                        else -> {
                            pull()
                        }
                    },
                )
            }
        return GitHubClient(engine, fakeSession(FakeTokenStore("token-1")).apply { restore() })
    }

    private fun inputOf(body: String) =
        Json
            .parseToJsonElement(body)
            .jsonObject
            .getValue("variables")
            .jsonObject
            .getValue("input")
            .jsonObject

    private fun addThread(input: JsonObject): String {
        val line = input.getValue("line").jsonPrimitive.int
        if (line in refusedLines) return """{"data": {"result": {"thread": null}}}"""
        if (room-- == 0) throw IOException("接続が切れた")
        val review = checkNotNull(pending)
        val text = input.getValue("body").jsonPrimitive.content
        val added = PendingComment("added-${review.comments.size}", "Line.kt:$line", text)
        pending = review.copy(comments = review.comments + added)
        return """{"data": {"result": {"thread": {"id": "thread-1"}}}}"""
    }

    private fun pull(): String {
        val review =
            pending?.let {
                """{"id": "${it.id}", "body": "${it.text}", "comments": ${comments(first = true)}}"""
            }
        return """{"data": {"repository": {"pullRequest": {
            "id": "pull-1", "headRefOid": "$head", "viewerDidAuthor": $isMine,
            "author": {"__typename": "User", "login": "hana-k"}, "reviews": {"nodes": [${review.orEmpty()}]}
        }}}}"""
    }

    /** 1 つ目のコメントと、その後のコメントを、別のページで返す */
    private fun comments(first: Boolean): String {
        val all = pending?.comments.orEmpty()
        val shown = if (first) all.take(1) else all.drop(1)
        val items =
            shown.map {
                val line = it.place.substringAfter(':', "").ifEmpty { null }
                """{"id": "${it.id}", "path": "src/${it.place.substringBefore(':')}", "body": "${it.text}", "line": $line}"""
            }
        return nodes(*items.toTypedArray(), next = "next".takeIf { first && all.size > 1 })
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
