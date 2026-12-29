package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.commit.CommitApi
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SuggestionApiTest {
    private var body = "まとめませんか?\r\n\r\n```suggestion\r\nval xy = 1 to 2\r\n```"
    private var author = """{"__typename": "User", "login": "hana-k", "databaseId": 12, "name": "花"}"""
    private var isMine = false
    private var isOutdated = false
    private var head: String? = """{"name": "octavo", "owner": {"__typename": "User", "login": "hana-k"}}"""
    private val commits = mutableListOf<JsonObject>()

    /** PR のブランチが fork にあれば、そこにコミットする。提案した人を、共同の作者にする */
    @Test
    fun commitsToHeadBranch() =
        runTest {
            apply("val xy = 1 to 2")

            val input = commits.single()
            val branch = input.getValue("branch").jsonObject
            assertEquals("hana-k/octavo" to "fix", branch.text("repositoryNameWithOwner") to branch.text("branchName"))
            val message = input.getValue("message").jsonObject
            assertEquals("Apply suggestion from @hana-k", message.text("headline"))
            assertEquals("Co-authored-by: 花 <12+hana-k@users.noreply.github.com>", message.text("body"))
            assertEquals("a\nval xy = 1 to 2\nd\n", input.committed())
        }

    @Test
    fun namesCoAuthorOnlyForOthers() =
        runTest {
            author = """{"__typename": "Bot", "login": "reviewer", "databaseId": 7}"""
            apply("val xy = 1 to 2")
            isMine = true
            apply("val xy = 1 to 2")

            assertEquals(
                listOf("Co-authored-by: reviewer[bot] <7+reviewer[bot]@users.noreply.github.com>", ""),
                commits.map { it.getValue("message").jsonObject.text("body") },
            )
        }

    /** 中身の無い提案は、行を消す */
    @Test
    fun removesLines() =
        runTest {
            body = "```suggestion\n```"

            apply("")

            assertEquals("a\nd\n", commits.single().committed())
        }

    /** 1 つのコメントに提案が並んでいれば、押したものを取り込む */
    @Test
    fun choosesShownSuggestion() =
        runTest {
            body = "```suggestion\nx\n```\nか\n```suggestion\n\ty\n\nz\n```"

            // HTML では、空の行に改行が入る
            apply("\ty\n\n\nz")

            assertEquals("a\n\ty\n\nz\nd\n", commits.single().committed())
        }

    /** 見ていない変更を取り込まない */
    @Test
    fun refusesChangedSuggestion() =
        runTest {
            val _ = assertFailsWith<GitHubException.Refused> { apply("別の提案") }
            isOutdated = true
            val _ = assertFailsWith<GitHubException.Refused> { apply("val xy = 1 to 2") }
            isOutdated = false
            // push の直後で、行の番号が前のコミットのまま残っている
            val _ = assertFailsWith<GitHubException.Refused> { apply("val xy = 1 to 2", before = "a\nb") }
            head = null
            val _ = assertFailsWith<GitHubException.Refused> { apply("val xy = 1 to 2") }

            assertEquals(emptyList(), commits)
        }

    @Test
    fun readsSuggestions() {
        assertEquals(listOf(listOf("a", "", "  b")), suggestionsIn("文\n~~~ suggestion\na\n\n  b\n~~~\n文"))
        assertEquals(listOf(emptyList(), listOf("")), suggestionsIn("```suggestion\n```\n```suggestion\n\n```"))
        // 長い記号で囲めば、中に短い記号を書ける。閉じなければ、終わりまで続く
        assertEquals(listOf(listOf("```", "a", "```")), suggestionsIn("````suggestion\n```\na\n```\n````"))
        assertEquals(listOf(listOf("a", "b")), suggestionsIn("```suggestion\na\nb"))
        assertEquals(listOf(listOf("    ```", "~~~", "")), suggestionsIn("```suggestion\n    ```\n~~~\n\n```` \nb"))
        // 字下げした囲みは、中の行からも同じだけ字下げを除く
        assertEquals(listOf(listOf("a", " b", "c")), suggestionsIn("  ```suggestion\n  a\n   b\nc\n  ```"))
        // ほかのコードブロックの中と、文の中の `suggestion` は、提案ではない
        assertEquals(
            emptyList(),
            suggestionsIn("````md\n```suggestion\na\n```\n````\n```suggestion:-0+1\nb\n```\n```suggestion``` の文"),
        )
    }

    private suspend fun apply(
        after: String,
        before: String = "b\nc",
    ) {
        val (gitHub, _) =
            fakeRestGitHub { request, sent ->
                respond(
                    when {
                        request.url.encodedPath != "/graphql" -> {
                            "a\nb\nc\nd\n"
                        }

                        "createCommitOnBranch" in sent -> {
                            val variables = Json.parseToJsonElement(sent).jsonObject.getValue("variables")
                            commits += variables.jsonObject.getValue("input").jsonObject
                            """{"data": {"result": {"commit": {"oid": "c0ffee2"}}}}"""
                        }

                        "comment: node" in sent -> {
                            """{"data": {
                              "thread": {"path": "src/a.kt", "startLine": 2, "line": 3, "isOutdated": $isOutdated,
                                "pullRequest": {"headRefOid": "head", "headRefName": "fix", "headRepository": $head}},
                              "comment": {"body": ${JsonPrimitive(body)}, "viewerDidAuthor": $isMine, "author": $author}
                            }}"""
                        }

                        else -> {
                            """{"data": {"repository": {"ref": {"target": {"oid": "head"}},
                              "read": {"oid": "blob-1"}, "latest": {"oid": "blob-1"}}}}"""
                        }
                    },
                )
            }
        SuggestionApi(gitHub, CommitApi(gitHub)).apply("thread", "comment", MarkdownBlock.Suggestion(before, after))
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun JsonObject.committed(): String {
        val additions = getValue("fileChanges").jsonObject.getValue("additions").jsonArray
        return Base64.decode(additions.single().jsonObject.text("contents")).decodeToString()
    }
}
