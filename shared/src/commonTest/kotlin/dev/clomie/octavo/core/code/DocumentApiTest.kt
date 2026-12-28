package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownImage
import dev.clomie.octavo.core.markdown.MarkdownSpan
import dev.clomie.octavo.core.markdown.headings
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DocumentApiTest {
    private val repository = RepositoryRef("toga4", "octavo")

    /** REST API が返す HTML は、PR の本文の `bodyHTML` と形が違う。文書で使う書き方を、どれも読めることを確かめる */
    @Test
    fun readsEveryKindOfBlock() =
        runTest {
            val (gitHub, engine) = fakeRestGitHub { _, _ -> respond(PAGE) }

            val document =
                DocumentApi(gitHub, testDispatcher()).read(CodePlace(repository, "main", "samples/README.md"), "c0ffee")

            val request = engine.requestHistory.single()
            assertEquals("/repos/toga4/octavo/contents/samples/README.md", request.url.encodedPath)
            assertEquals("c0ffee", request.url.parameters["ref"])
            assertEquals("application/vnd.github.html+json", request.headers[HttpHeaders.Accept])
            assertEquals(
                listOf(
                    "Heading",
                    "Paragraph",
                    "Images",
                    "Images",
                    "Images",
                    "Alert",
                    "Heading",
                    "Diagram",
                    "Paragraph",
                    "Equation",
                    "Code",
                    "Items",
                    "Table",
                    "Paragraph",
                    "Footnotes",
                ),
                document.blocks.map { it::class.simpleName },
            )
        }

    /** 脚注の番号には文書の URL を付けず、同じ文書の脚注を指したままにする */
    @Test
    fun keepsLinksToFootnotes() =
        runTest {
            val (gitHub, _) = fakeRestGitHub { _, _ -> respond(PAGE) }

            val blocks =
                DocumentApi(gitHub, testDispatcher())
                    .read(CodePlace(repository, "main", "samples/README.md"), "c0ffee")
                    .blocks

            val notes = blocks.filterIsInstance<MarkdownBlock.Footnotes>().single().notes
            assertEquals(listOf("user-content-fn-1-0123abcd"), notes.map { it.id })
            val links = blocks.filterIsInstance<MarkdownBlock.Paragraph>().flatMap { it.text.links().entries }
            assertEquals(listOf("#user-content-fn-1-0123abcd"), links.filter { it.key == "1" }.map { it.value })
        }

    /** 同じ題名が続くと、GitHub は後の見出しの名前に番号を付ける。題名からは作り直せない */
    @Test
    fun readsNamesOfHeadings() =
        runTest {
            val headings =
                heading("設計", "設計") + "<details><summary>詳細</summary>${heading("設計", "設計-1")}</details>" +
                    "<h2>名前の無い見出し</h2>"
            val (gitHub, _) = fakeRestGitHub { _, _ -> respond(headings + """<p><a href="#nowhere">無い所</a></p>""") }

            val document = DocumentApi(gitHub, testDispatcher()).read(CodePlace(repository, "main", "a.md"), "c0ffee")

            assertEquals("https://github.com/toga4/octavo/blob/main/a.md", document.url)
            assertEquals(listOf("設計", "設計-1", null), document.blocks.headings().map { it.id })
            assertEquals(emptyMap(), (document.blocks.last() as MarkdownBlock.Paragraph).text.links())
        }

    private fun heading(
        text: String,
        id: String,
    ) = """<div class="markdown-heading"><h2 class="heading-element">$text</h2>""" +
        """<a id="user-content-$id" class="anchor" href="#$id"><svg class="octicon"></svg></a></div>"""

    /** 相対パスは、Web と同じく文書のある場所からたどる。画像は、文書と同じコミットのものにする */
    @Test
    fun resolvesRelativeLinks() =
        runTest {
            val (gitHub, _) = fakeRestGitHub { _, _ -> respond(PAGE) }
            val blocks =
                DocumentApi(gitHub, testDispatcher())
                    .read(CodePlace(repository, "main", "samples/README.md"), "c0ffee")
                    .blocks

            val links = (blocks[1] as MarkdownBlock.Paragraph).text.links()
            assertEquals(
                mapOf(
                    "フォルダー" to "https://github.com/toga4/octavo/blob/main/samples/images",
                    "別の文書" to "https://github.com/toga4/octavo/blob/main/samples/more.md#%E7%B6%9A%E3%81%8D",
                    "根のファイル" to "https://github.com/toga4/octavo/blob/main/README.md",
                    "ページの中" to
                        "https://github.com/toga4/octavo/blob/main/samples/README.md#%E5%9B%B3%E3%81%A8%E6%95%B0%E5%BC%8F",
                    "外" to "https://example.com/a?b=c#d",
                ),
                links,
            )
            val images = blocks.filterIsInstance<MarkdownBlock.Images>().flatMap { it.images }
            val folder = "https://github.com/toga4/octavo/raw/c0ffee/samples/images"
            assertEquals(
                listOf(
                    // 画像そのものへのリンクは、リンクとして扱わず、押したら拡大する
                    MarkdownImage("$folder/sample.png", "見本の画像"),
                    MarkdownImage("$folder/sample.svg", "SVG の画像", width = MarkdownImage.Length.Dp(80)),
                    MarkdownImage("$folder/sample.png", "暗い画面の画像", darkUrl = "$folder/dark.png"),
                ),
                images,
            )
        }

    /** 版の名前に `/` があっても、根と、その上へは出ないことを守る */
    @Test
    fun resolvesLinksFromRoot() =
        runTest {
            val links = """<p><a href="/a.md">根</a><a href="../../../b.md?plain=1">上</a></p>"""
            val (gitHub, _) = fakeRestGitHub { _, _ -> respond(links) }

            val blocks =
                DocumentApi(gitHub, testDispatcher())
                    .read(CodePlace(repository, "feature/x", "docs/guide.md"), "c0ffee")
                    .blocks

            assertEquals(
                mapOf(
                    "根" to "https://github.com/toga4/octavo/blob/feature/x/a.md",
                    "上" to "https://github.com/toga4/octavo/blob/feature/x/b.md?plain=1",
                ),
                (blocks.single() as MarkdownBlock.Paragraph).text.links(),
            )
        }

    @Test
    fun findsReadme() =
        runTest {
            val (gitHub, engine) = fakeRestGitHub { _, _ -> respond(PAGE) }

            val readme = DocumentApi(gitHub, testDispatcher()).readme(CodePlace(repository, "main"), "c0ffee")

            assertEquals("samples/README.md", readme?.path)
            assertEquals(
                "/repos/toga4/octavo/readme",
                engine.requestHistory
                    .single()
                    .url.encodedPath,
            )
        }

    @Test
    fun allowsRepositoryWithoutReadme() =
        runTest {
            val (gitHub, _) = fakeRestGitHub { _, _ -> status(HttpStatusCode.NotFound, "Not Found") }

            assertNull(DocumentApi(gitHub, testDispatcher()).readme(CodePlace(repository, "main"), "c0ffee"))
        }

    @Test
    fun knowsDocuments() {
        assertTrue(DocumentApi.canRead("docs/README.MD"))
        assertFalse(DocumentApi.canRead("docs/README.kt"))
        assertFalse(DocumentApi.canRead("md"))
    }

    private fun List<MarkdownSpan>.links() =
        filter { it.style.url != null }.groupBy({ it.style.url!! }, { it.text }).entries.associate { (url, texts) ->
            texts.joinToString("") to url
        }

    private companion object {
        /** GitHub が見本の文書から作った HTML */
        val PAGE =
            """<div id="file" class="md" data-path="samples/README.md"><article class="markdown-body entry-content container-lg" itemprop="text"><div class="markdown-heading" dir="auto"><h1 class="heading-element" dir="auto">見本の文書</h1><a id="user-content-見本の文書" class="anchor" aria-label="Permalink: 見本の文書" href="#見本の文書"><svg class="octicon"><path d="m0 0"></path></svg></a></div>
<p dir="auto">アプリで <a href="images">フォルダー</a> と <a href="./more.md#%E7%B6%9A%E3%81%8D">別の文書</a> と <a href="/README.md">根のファイル</a> へのリンクを確かめる。
<a href="#%E5%9B%B3%E3%81%A8%E6%95%B0%E5%BC%8F">ページの中</a> と <a href="https://example.com/a?b=c#d" rel="nofollow">外</a> へのリンクもある。</p>
<p dir="auto"><a target="_blank" rel="noopener noreferrer" href="images/sample.png"><img src="images/sample.png" alt="見本の画像" style="max-width: 100%;"></a></p>
<p dir="auto"><a target="_blank" rel="noopener noreferrer" href="images/sample.svg"><img src="images/sample.svg" width="80" alt="SVG の画像" style="max-width: 100%;"></a></p>
<themed-picture data-catalyst-inline="true"><picture>
  <source media="(prefers-color-scheme: dark)" srcset="images/dark.png">
  <img src="images/sample.png" alt="暗い画面の画像">
</picture></themed-picture>
<div class="markdown-alert markdown-alert-note" dir="auto"><p class="markdown-alert-title" dir="auto"><svg class="octicon"><path d="m0 0"></path></svg>Note</p><p dir="auto">囲みの中の <code>コード</code> を見せる。</p>
</div>
<div class="markdown-heading" dir="auto"><h2 class="heading-element" dir="auto">図と数式</h2><a id="user-content-図と数式" class="anchor" aria-label="Permalink: 図と数式" href="#図と数式"><svg class="octicon"><path d="m0 0"></path></svg></a></div>
<section class="js-render-needs-enrichment render-needs-enrichment position-relative" data-identity="0123" data-host="https://viewscreen.githubusercontent.com" data-src="https://viewscreen.githubusercontent.com/markdown/mermaid?docs_host=https%3A%2F%2Fdocs.github.com" data-type="mermaid" aria-label="mermaid rendered output container">
  <div class="js-render-enrichment-target" data-json="{&quot;data&quot;:&quot;graph LR\n  A --&gt; B\n&quot;}" data-plain="graph LR
  A --&gt; B
" dir="auto">
    <div class="render-plaintext-hidden" dir="auto">
      <pre lang="mermaid" aria-label="Raw mermaid code">graph LR
  A --&gt; B
</pre>
    </div>
  </div>
  <span class="js-render-enrichment-loader d-flex flex-justify-center flex-items-center width-full" style="min-height:100px" role="presentation">
    <span data-view-component="true">
  <svg><circle></circle></svg>    <span class="sr-only">Loading</span>
</span>
  </span>
</section>

<p dir="auto">文の中の <math-renderer class="js-inline-math" style="display: inline-block" data-run-id="0123abcd">${'$'}a^2 + b^2${'$'}</math-renderer> と、1 行の数式を見せる。</p>
<p dir="auto"><math-renderer class="js-display-math" style="display: block" data-run-id="0123abcd">${'$'}${'$'}
\int_0^1 x,dx
${'$'}${'$'}</math-renderer></p>
<div class="highlight highlight-source-kotlin notranslate position-relative overflow-auto" dir="auto" data-snippet-clipboard-copy-content="val answer = 42"><pre><span class="pl-k">val</span> answer <span class="pl-k">=</span> <span class="pl-c1">42</span></pre></div>
<ul class="contains-task-list">
<li class="task-list-item"><input type="checkbox" id="" disabled="" class="task-list-item-checkbox" aria-label="Completed task" checked=""> 済んだこと</li>
<li class="task-list-item"><input type="checkbox" id="" disabled="" class="task-list-item-checkbox" aria-label="Incomplete task"> 残ったこと</li>
</ul>
<markdown-accessiblity-table><table>
<thead>
<tr>
<th>名前</th>
<th align="right">値</th>
</tr>
</thead>
<tbody>
<tr>
<td>a</td>
<td align="right">1</td>
</tr>
</tbody>
</table></markdown-accessiblity-table>
<p dir="auto">脚注を付ける<sup><a href="#user-content-fn-1-0123abcd" id="user-content-fnref-1-0123abcd" data-footnote-ref="" aria-describedby="footnote-label">1</a></sup>。</p>
<section data-footnotes="" class="footnotes"><h2 id="footnote-label" class="sr-only" dir="auto">Footnotes</h2>
<ol dir="auto">
<li id="user-content-fn-1-0123abcd">
<p dir="auto">脚注の <a href="more.md">文</a>。 <a href="#user-content-fnref-1-0123abcd" data-footnote-backref="" aria-label="Back to reference 1" class="data-footnote-backref">↩</a></p>
</li>
</ol>
</section>
</article></div>"""
    }
}
