package dev.clomie.octavo.feature.search

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FoundCodeTest {
    private val asked = mutableListOf<String>()

    /** GitHub は、見つけた位置を UTF-8 のバイト数で返す。前に日本語があっても、見つけた文字に印を付ける */
    @Test
    fun marksFoundTextAfterJapanese() =
        runTest {
            val fragment = "/** 検索の [query] に合う PR を読む */\nsuspend fun searchPage(\n    query: String,"
            val start = fragment.substringBefore("searchPage").encodeToByteArray().size

            val snippet = find(match(fragment, "searchPage" to start)).single().snippets.single()

            assertEquals(listOf(emptyList(), listOf(12..21), emptyList()), snippet.matches)
            assertEquals("searchPage", with(snippet.hit) { this.fragment.substring(this.start, end) })
        }

    /** 画面ではタブを空白に広げる。印も、広げた後の位置に付ける */
    @Test
    fun marksFoundTextAfterTab() =
        runTest {
            val snippet = find(match("func a() {\n\tb()\n}", "b" to 12)).single().snippets.single()

            assertEquals("    b()", snippet.lines[1].text)
            assertEquals(listOf(emptyList(), listOf(4..4), emptyList()), snippet.matches)
        }

    /** ファイルの名前だけで見つけたときは、見つけた行が無い */
    @Test
    fun hasNoSnippetForPath() =
        runTest {
            val file = find(match("src/a.kt", "a" to 4, property = "path")).single()

            assertEquals(emptyList(), file.snippets)
            assertEquals("c0ffee", file.commit)
            assertEquals("toga4/octavo", "${file.repository}")
        }

    /** REST の一覧は、ページの番号で続きを読む。GitHub が返す上限より先は読まない */
    @Test
    fun readsNextPageByNumber() =
        runTest {
            val source = source(total = 1200, match("a", "a" to 0))

            assertEquals("1", source.find("a", after = null).nodes.next)
            assertEquals("19", source.find("a", after = "18").nodes.next)
            assertNull(source.find("a", after = "19").nodes.next)
            assertEquals(listOf("page=1", "page=19", "page=20"), asked)
        }

    @Test
    fun tellsIncompleteResult() =
        runTest {
            val found = source(total = 1, match("a", "a" to 0), isIncomplete = true).find("a", after = null)

            assertContains(found.error.orEmpty(), "missing")
        }

    /** 1 分に使える回数を使い切ると、GitHub は 403 で断る。待てば直る失敗として伝える */
    @Test
    fun reportsLimit() =
        runTest {
            val (gitHub, _) =
                fakeRestGitHub { _, _ ->
                    respond(
                        """{"message": "API rate limit exceeded for user ID 1."}""",
                        HttpStatusCode.Forbidden,
                        headersOf("X-RateLimit-Remaining", "0"),
                    )
                }

            assertFailsWith<GitHubException.TooManyRequests> { FoundCode(gitHub, testDispatcher()).find("a", null) }
        }

    private suspend fun find(match: String) = source(total = 1, match).find("a", after = null).nodes.firstPage()

    private suspend fun source(
        total: Int,
        match: String,
        isIncomplete: Boolean = false,
    ): FoundCode {
        val (gitHub, _) =
            fakeRestGitHub { request, _ ->
                asked += "page=${request.url.parameters["page"]}"
                assertContains(request.headers["Accept"].orEmpty(), "text-match")
                respond(
                    """{"total_count": $total, "incomplete_results": $isIncomplete, "items": [{
                      "path": "src/a.kt", "url": "https://api.github.com/repositories/1/contents/src/a.kt?ref=c0ffee",
                      "repository": {"name": "octavo", "owner": {"login": "toga4"}}, "text_matches": [$match]}]}""",
                )
            }
        return FoundCode(gitHub, testDispatcher())
    }

    /** [found] は、見つけた文字と、その始まりのバイト数 */
    private fun match(
        fragment: String,
        found: Pair<String, Int>,
        property: String = "content",
    ): String {
        val (text, start) = found
        val end = start + text.encodeToByteArray().size
        return """{"fragment": ${JsonPrimitive(fragment)}, "property": "$property",
          "matches": [{"text": "$text", "indices": [$start, $end]}]}"""
    }
}
