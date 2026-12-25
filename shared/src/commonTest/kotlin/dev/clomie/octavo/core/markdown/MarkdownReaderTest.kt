package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.diff.SyntaxSpan
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine
import dev.clomie.octavo.core.markdown.MarkdownBlock.CodeLine.Change
import dev.clomie.octavo.core.markdown.MarkdownBlock.Item
import dev.clomie.octavo.core.markdown.MarkdownBlock.Marker
import dev.clomie.octavo.core.markdown.MarkdownBlock.Paragraph
import kotlin.test.Test
import kotlin.test.assertEquals

/** HTML の見本は、GitHub の `bodyHTML` から取った */
class MarkdownReaderTest {
    @Test
    fun readsStyles() =
        assertEquals(
            listOf(
                Paragraph(
                    listOf(
                        MarkdownSpan("a "),
                        MarkdownSpan("b", MarkdownStyle(isBold = true)),
                        MarkdownSpan("c", MarkdownStyle(isBold = true, isItalic = true)),
                        MarkdownSpan("d", MarkdownStyle(isStruck = true)),
                        MarkdownSpan("e", MarkdownStyle(isCode = true)),
                        MarkdownSpan("2", MarkdownStyle(script = MarkdownStyle.Script.Superscript)),
                    ),
                ),
            ),
            readMarkdown(
                "<p dir=\"auto\">a <strong>b<em>c</em></strong><del>d</del><code class=\"notranslate\">e</code><sup>2</sup></p>",
            ),
        )

    /** GitHub は、改行を `<br>` にした後ろにも改行を置く */
    @Test
    fun collapsesSpaces() =
        assertEquals(
            listOf(paragraph("1 行目\n2 行目 の続き"), paragraph("次")),
            readMarkdown("<p>\n 1 行目 <br>\n2 行目\n  の続き\n</p>\n\n<p> 次<br></p><p> </p>"),
        )

    @Test
    fun opensOnlyWebLinks() {
        fun url(href: String) =
            readMarkdown("<a href=\"$href\">a</a>")
                .filterIsInstance<Paragraph>()
                .single()
                .text
                .single()
                .style.url

        assertEquals("https://example.com/a?b=1&c=(2)", url("https://example.com/a?b=1&amp;c=(2)"))
        assertEquals("https://github.com/toga4/octavo/commit/f888ca2", url("/toga4/octavo/commit/f888ca2"))
        listOf("#user-content-fn-1", "./README.md", "mailto:a@example.com", "javascript:alert(1)").forEach {
            assertEquals(null, url(it), it)
        }
    }

    @Test
    fun readsNestedItems() =
        assertEquals(
            listOf(
                MarkdownBlock.Items(
                    listOf(
                        Item(
                            Marker.Bullet,
                            listOf(
                                paragraph("a"),
                                MarkdownBlock.Items(
                                    listOf(
                                        Item(Marker.Number(3), listOf(paragraph("b"))),
                                        Item(Marker.Number(4), listOf(paragraph("c"), paragraph("d"))),
                                    ),
                                    isLoose = true,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            readMarkdown(
                "<ul>\n<li>a\n<ol start=\"3\">\n<li>b</li>\n<li>\n<p>c</p>\n<p>d</p>\n</li>\n</ol>\n</li>\n</ul>",
            ),
        )

    @Test
    fun readsTasks() {
        val box = "<input type=\"checkbox\" disabled=\"\" class=\"task-list-item-checkbox\""
        val nested = "<ul><li class=\"task-list-item\">$box> 入れ子</li></ul>"

        assertEquals(
            listOf(
                MarkdownBlock.Items(
                    listOf(
                        Item(Marker.Task(isDone = true, index = 0), listOf(paragraph("済み"))),
                        Item(
                            Marker.Bullet,
                            listOf(paragraph("印は無い"), tasks(Marker.Task(isDone = false, index = 1), "入れ子")),
                        ),
                        Item(Marker.Task(isDone = false, index = 2), listOf(paragraph("段落"))),
                    ),
                    isLoose = true,
                ),
            ),
            readMarkdown(
                "<ul><li class=\"task-list-item\">$box checked=\"\"> 済み</li><li>印は無い$nested</li>" +
                    "<li class=\"task-list-item\">\n<p>$box> 段落</p></li></ul>",
            ),
        )
    }

    @Test
    fun readsTable() =
        assertEquals(
            listOf(
                MarkdownBlock.Table(
                    listOf(
                        listOf(
                            MarkdownBlock.Cell(listOf(paragraph("左")), isHeader = true),
                            MarkdownBlock.Cell(listOf(paragraph("右", MarkdownAlignment.End)), isHeader = true),
                        ),
                        listOf(
                            MarkdownBlock.Cell(listOf(paragraph("1"))),
                            MarkdownBlock.Cell(emptyList()),
                        ),
                    ),
                ),
            ),
            readMarkdown(
                "<markdown-accessiblity-table><table role=\"table\"><thead><tr><th align=\"left\">左</th>" +
                    "<th align=\"right\">右</th></tr></thead><tbody><tr><td>1</td><td></td></tr></tbody></table>" +
                    "</markdown-accessiblity-table>",
            ),
        )

    @Test
    fun readsAlertAndDetails() =
        assertEquals(
            listOf(
                MarkdownBlock.Alert(MarkdownBlock.Alert.Kind.Warning, listOf(paragraph("注意"))),
                MarkdownBlock.Details(listOf(MarkdownSpan("題")), isOpen = true, listOf(paragraph("中"))),
                MarkdownBlock.Details(listOf(MarkdownSpan("Details")), isOpen = false, listOf(paragraph("題が無い"))),
                MarkdownBlock.Quote(listOf(paragraph("引用"))),
                MarkdownBlock.Divider,
            ),
            readMarkdown(
                "<div class=\"markdown-alert markdown-alert-warning\">" +
                    "<p class=\"markdown-alert-title\"><svg></svg>Warning</p>" +
                    "<p>注意</p></div><details open=\"\"><summary>題</summary><p>中</p></details><details>題が無い</details>" +
                    "<blockquote><p>引用</p></blockquote><hr>",
            ),
        )

    @Test
    fun readsHighlightedCode() =
        assertEquals(
            listOf(
                MarkdownBlock.Code(
                    listOf(
                        CodeLine(listOf(MarkdownSpan("// c", MarkdownStyle(syntax = SyntaxSpan.Kind.Comment)))),
                        CodeLine(emptyList()),
                        CodeLine(
                            listOf(
                                MarkdownSpan("val", MarkdownStyle(syntax = SyntaxSpan.Kind.Keyword)),
                                MarkdownSpan(" a   b"),
                            ),
                        ),
                    ),
                    source = "// c\n\nval a\tb",
                ),
            ),
            readMarkdown(
                "<div class=\"highlight highlight-source-kotlin\"><pre class=\"notranslate\"><span class=\"pl-c\">" +
                    "<span class=\"pl-c\">//</span> c</span>\n\n<span class=\"pl-k\">val</span> a\tb\n</pre></div>",
            ),
        )

    @Test
    fun marksChangedLines() {
        val code =
            readMarkdown(
                "<div class=\"highlight highlight-source-diff\"><pre>" +
                    "<span class=\"pl-md\"><span class=\"pl-md\">-</span> a</span>\n" +
                    "<span class=\"pl-mi1\"><span class=\"pl-mi1\">+</span> b</span>\n c</pre></div>",
            ).single() as MarkdownBlock.Code

        assertEquals(listOf(Change.Removed, Change.Added, null), code.lines.map { it.change })
        // 差分ではないコードの、行頭の記号には色を付けない
        assertEquals(
            listOf(null),
            (readMarkdown("<pre>- a</pre>").single() as MarkdownBlock.Code).lines.map { it.change },
        )
    }

    /** 知らない要素の中の文を失わない */
    @Test
    fun readsUnknownElements() =
        assertEquals(
            listOf(paragraph("a b"), paragraph("c"), paragraph("d")),
            readMarkdown("<new-inline>a <x>b</x></new-inline><new-block><div>c</div>d</new-block>"),
        )

    @Test
    fun readsFormulas() {
        val html =
            """
            <p>幅は <math-renderer class="js-inline-math">${'$'}n &lt; 2^k${'$'}</math-renderer> で、</p>
            <p>前<math-renderer class="js-display-math">${'$'}${'$'}\frac{a}{b}${'$'}${'$'}</math-renderer>後</p>
            """

        assertEquals(
            listOf(
                Paragraph(
                    listOf(
                        MarkdownSpan("幅は "),
                        MarkdownSpan("${'$'}n < 2^k${'$'}", formula = Formula("n < 2^k", isBlock = false)),
                        MarkdownSpan(" で、"),
                    ),
                ),
                paragraph("前"),
                MarkdownBlock.Equation(Formula("\\frac{a}{b}", isBlock = true)),
                paragraph("後"),
            ),
            readMarkdown(html),
        )
    }

    private fun paragraph(
        text: String,
        alignment: MarkdownAlignment = MarkdownAlignment.Start,
    ) = Paragraph(listOf(MarkdownSpan(text)), alignment)

    private fun tasks(
        marker: Marker,
        text: String,
    ) = MarkdownBlock.Items(listOf(Item(marker, listOf(paragraph(text)))))
}
