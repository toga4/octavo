package dev.clomie.octavo.core.markdown

import kotlin.test.Test
import kotlin.test.assertEquals

class HtmlTest {
    @Test
    fun readsTree() {
        assertEquals(
            listOf(
                element("p", mapOf("class" to "a b", "hidden" to ""), text("1"), element("br"), text("2")),
                text("\n"),
                element("img", mapOf("src" to "x?a=1&b=2")),
            ),
            parseHtml("""<p class="a b" hidden>1<br>2</p>${"\n"}<!-- <b>説明</b> --><IMG src='x?a=1&amp;b=2' />"""),
        )
    }

    @Test
    fun decodesEntities() =
        assertEquals(
            listOf(text("<a> & \"' \u00A0🎉🎉 &unknown; &#xD800; & 1")),
            parseHtml("&lt;a&gt; &amp; &quot;&#39; &nbsp;&#127881;&#x1F389; &unknown; &#xD800; & 1"),
        )

    @Test
    fun keepsTextOfBrokenHtml() {
        assertEquals(
            listOf(element("b", emptyMap(), text("a"), element("i", emptyMap(), text("b"))), text("c")),
            parseHtml("<b>a<i>b</b>c</i>"),
        )
        assertEquals(listOf(text("1 "), text("< 2 "), text("<")), parseHtml("1 < 2 <"))
        assertEquals("ab", parseHtml("a<b title=\"閉じない").text() + "b")
    }

    /** 入れ子の深い HTML でも、木をたどる処理がスタックを使い切らない */
    @Test
    fun limitsDepth() {
        val nodes = parseHtml("<div>".repeat(100_000) + "文" + "</div>".repeat(100_000))

        assertEquals("文", nodes.text())
        assertEquals(
            listOf(MarkdownBlock.Paragraph(listOf(MarkdownSpan("文")))),
            readMarkdown("<div>".repeat(100_000) + "文"),
        )
    }

    private fun List<HtmlNode>.text() = joinToString("") { it.text }

    private fun text(value: String) = HtmlNode.Text(value)

    private fun element(
        tag: String,
        attributes: Map<String, String> = emptyMap(),
        vararg children: HtmlNode,
    ) = HtmlNode.Element(tag, attributes, children.toList())
}
