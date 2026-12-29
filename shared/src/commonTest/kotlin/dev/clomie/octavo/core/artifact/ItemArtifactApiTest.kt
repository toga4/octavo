package dev.clomie.octavo.core.artifact

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class ItemArtifactApiTest {
    private val asked = mutableListOf<String>()

    @Test
    fun readsKinds() =
        runTest {
            val api =
                api {
                    respond(
                        listOf(
                            artifactNode(1, "generic", "設計", "# 設計"),
                            artifactNode(2, "plan", "計画", "- [ ] 測る"),
                            artifactNode(3, "link", "資料", " https://example.com/doc "),
                            artifactNode(4, "embedded_html", "報告", "<p>1</p>"),
                            artifactNode(5, "hologram", "知らない種類", "?"),
                        ).toString(),
                    )
                }

            val artifacts = api.list(issue)

            assertEquals(
                listOf(
                    ItemArtifact.Kind.Document,
                    ItemArtifact.Kind.Document,
                    ItemArtifact.Kind.Link("https://example.com/doc"),
                    ItemArtifact.Kind.Page,
                    ItemArtifact.Kind.Other,
                ),
                artifacts.map { it.kind },
            )
            assertEquals("sample-agent[bot]" to false, artifacts.first().editor.let { it.name to it.isPerson })
            assertEquals("設計", api.knownName(ItemArtifactRef(issue, 1)))
            assertNull(api.knownName(ItemArtifactRef(pull, 1)))
            assertEquals(listOf("/repos/toga4/octavo/issues/7/artifacts"), asked)
        }

    /** コミットを指定しないと、GitHub は、push する前に添えたものを返さない */
    @Test
    fun readsArtifactsOfEveryCommit() =
        runTest {
            val old = artifactNode(1, "embedded_html", "報告", "<p>1</p>", commit = "old")
            val current = artifactNode(2, "generic", "設計", "# 設計", commit = "head")
            val unbound = artifactNode(3, "generic", "計画", "# 計画")
            val (gitHub) =
                fakeRestGitHub { request, _ ->
                    val isAll = request.url.parameters["commit_oid"] == "all"
                    respond((if (isAll) listOf(old, current, unbound) else listOf(current, unbound)).toString())
                }

            val artifacts = ItemArtifactApi(gitHub).list(pull)

            assertEquals(listOf("報告" to "old", "設計" to "head", "計画" to null), artifacts.map { it.name to it.commit })
        }

    /** リンクの中身には、だれでも好きな文を書ける */
    @Test
    fun opensOnlyWebLinks() =
        runTest {
            listOf("javascript:alert(1)", "intent://x#Intent;end", "file:///data", "https://a b", "メモ").forEach { url ->
                val api = api { respond("[${artifactNode(1, "link", "資料", url)}]") }

                assertEquals(ItemArtifact.Kind.Other, api.list(issue).single().kind, url)
            }
        }

    /** public preview の API が変わっても、Issue と PR は見られるようにする */
    @Test
    fun ignoresFailures() =
        runTest {
            val failures =
                listOf<MockRequestHandleScope.() -> HttpResponseData>(
                    { status(HttpStatusCode.NotFound, "Not Found") },
                    { status(HttpStatusCode.Forbidden, "Resource not accessible") },
                    { status(HttpStatusCode.BadGateway, "Bad Gateway") },
                    { respond("""{"artifacts": []}""") },
                    { respond("""[{"number": "one"}]""") },
                )
            failures.forEach { answer -> assertEquals(emptyList(), api { answer() }.list(pull)) }
        }

    @Test
    fun reportsSigningOut() =
        runTest {
            val api = api { status(HttpStatusCode.Unauthorized, "Bad credentials") }

            assertFailsWith<GitHubException.SignedOut> { api.list(issue) }
        }

    @Test
    fun loadsDocumentOfIssue() =
        runTest {
            val node = artifactNode(1, "generic", "設計", "# 設計", html = "<h1>設計</h1><p>案</p>")
            val loaded = api { respond(artifactDetail(node)) }.load(ItemArtifactRef(issue, 1))

            assertEquals("設計", loaded.artifact.name)
            assertEquals(2, assertIs<LoadedArtifact.Content.Document>(loaded.content).blocks.size)
            assertEquals(listOf("/repos/toga4/octavo/issues/7/artifacts/1"), asked)
        }

    /** PR の artifact は HTML を含まないため、GitHub に直してもらう */
    @Test
    fun rendersDocumentOfPull() =
        runTest {
            val api =
                api { body ->
                    if (body.isEmpty()) {
                        respond(artifactDetail(artifactNode(2, "plan", "計画", "```mermaid\ngraph TD; A-->B\n```")))
                    } else {
                        assertContains(body, """"mode":"gfm","context":"toga4/octavo"""")
                        assertContains(body, "graph TD")
                        respond(DIAGRAM)
                    }
                }

            val loaded = api.load(ItemArtifactRef(pull, 2))

            val blocks = assertIs<LoadedArtifact.Content.Document>(loaded.content).blocks
            assertEquals("graph TD; A-->B", assertIs<MarkdownBlock.Diagram>(blocks.single()).code.source.trim())
            assertEquals(listOf("/repos/toga4/octavo/pulls/42/artifacts/2", "/markdown"), asked)
        }

    /** HTML のページの `body_html` は、文書として整えたもので、元の形を失っている */
    @Test
    fun keepsPageOutOfMarkdown() =
        runTest {
            val node = artifactNode(4, "embedded_html", "報告", "<script>run()</script>", html = "<p>run()</p>")
            val loaded = api { respond(artifactDetail(node)) }.load(ItemArtifactRef(issue, 4))

            assertEquals("<script>run()</script>", assertIs<LoadedArtifact.Content.Page>(loaded.content).html)
        }

    /** 見られないものは、リンクなら先を、ほかは GitHub の画面をブラウザで開く */
    @Test
    fun sendsOthersOutside() =
        runTest {
            val link = artifactNode(3, "link", "資料", "https://example.com/doc")
            val unknown = artifactNode(5, "hologram", "知らない種類", "?")

            val urls =
                listOf(link to issue, unknown to issue, unknown to pull).map { (node, item) ->
                    val loaded = api { respond(artifactDetail(node)) }.load(ItemArtifactRef(item, 5))
                    assertIs<LoadedArtifact.Content.Outside>(loaded.content).url
                }

            assertEquals(
                listOf(
                    "https://example.com/doc",
                    "https://github.com/toga4/octavo/issues/7/artifacts/5",
                    "https://github.com/toga4/octavo/pull/42/artifacts/5",
                ),
                urls,
            )
        }

    private suspend fun api(answer: suspend MockRequestHandleScope.(body: String) -> HttpResponseData) =
        ItemArtifactApi(
            fakeRestGitHub { request, body ->
                asked += request.url.encodedPath
                answer(body)
            }.first,
        )

    private companion object {
        val issue = IssueRef("toga4", "octavo", 7)
        val pull = PullRequestRef("toga4", "octavo", 42)

        /** `POST /markdown` が返す図の形。描くために見ない部分を除いた */
        const val DIAGRAM =
            """<section class="js-render-needs-enrichment render-needs-enrichment" data-type="mermaid">""" +
                """<div class="js-render-enrichment-target" data-plain="graph TD; A--&gt;B" dir="auto">""" +
                """<div class="render-plaintext-hidden" dir="auto">""" +
                """<pre lang="mermaid" aria-label="Raw mermaid code">graph TD; A--&gt;B\n</pre></div></div>""" +
                """<span class="js-render-enrichment-loader"><span class="sr-only">Loading</span></span></section>"""
    }
}
