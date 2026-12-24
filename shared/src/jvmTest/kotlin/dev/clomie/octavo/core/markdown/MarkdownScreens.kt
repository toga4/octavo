package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.renderScreen
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** GitHub の `bodyHTML` をそのまま取った見本 (`resources/markdown`) を描く */
class MarkdownScreens {
    @Test
    fun comment() = render("comment")

    @Test
    fun commentLight() = render("comment", "markdown-comment-light", darkTheme = false)

    /** 1 画面に収まらない見本の、続きを描く */
    @Test
    fun commentRest() = render("comment", "markdown-comment-rest", scroll = 860)

    @Test
    fun links() = render("links")

    @Test
    fun suggestion() = render("suggestion")

    /** GitHub が HTML の形を変えたときや、読む要素を足し忘れたときに、文を失わない */
    @Test
    fun keepsEveryText() {
        val samples = checkNotNull(Samples.listFiles()).toList()

        assertTrue(samples.isNotEmpty())
        for (sample in samples) {
            val shown = readMarkdown(sample.readText()).joinToString("") { it.toString() }.withoutSpaces()
            val lost =
                parseHtml(sample.readText()).flatMap { it.visibleTexts() }.filter { it.withoutSpaces() !in shown }
            assertEquals(emptyList(), lost, sample.name)
        }
    }

    /** 埋め込んだコードは、ファイルの名前へのリンクから、行番号と一緒に読む */
    @Test
    fun readsEmbeddedCode() {
        val code = readMarkdown(Samples.resolve("links.html").readText()).filterIsInstance<MarkdownBlock.Code>().first()

        assertEquals("octavo/README.md", code.title.single().text)
        assertNotNull(
            code.title
                .single()
                .style.url,
        )
        assertEquals(listOf(1, 2, 3), code.lines.map { it.number })
        assertEquals("# Octavo\n\nGitHub を手元で読み書きするための、自分用の Android アプリ。", code.source)
    }

    @Test
    fun readsSuggestion() {
        val code =
            readMarkdown(Samples.resolve("suggestion.html").readText()).filterIsInstance<MarkdownBlock.Code>().single()

        assertEquals(
            listOf("-        with:", "+val x = 1", "+val y = 2"),
            code.lines.map { line -> line.text.joinToString("") { it.text } },
        )
        assertEquals("val x = 1\nval y = 2", code.source)
    }

    private fun render(
        sample: String,
        name: String = "markdown-$sample",
        darkTheme: Boolean = true,
        scroll: Int = 0,
    ) {
        val blocks = readMarkdown(Samples.resolve("$sample.html").readText())
        renderScreen(name, darkTheme) {
            MarkdownView(
                blocks,
                onCopy = {},
                Modifier.verticalScroll(rememberScrollState(scroll * 2)).padding(horizontal = 14.dp),
            )
        }
    }

    private fun HtmlNode.visibleTexts(): List<String> =
        when (this) {
            is HtmlNode.Text -> {
                listOf(text).filter { it.isNotBlank() }
            }

            is HtmlNode.Element -> {
                if (isHidden() ||
                    isReplaced()
                ) {
                    emptyList()
                } else {
                    children.flatMap { it.visibleTexts() }
                }
            }
        }

    /** 文の代わりに、アイコンや行番号などで見せる要素 */
    private fun HtmlNode.Element.isReplaced() =
        hasClass("markdown-alert-title") || hasClass("render-needs-enrichment") ||
            hasClass("Box-header") || hasClass("d-flex")

    private fun String.withoutSpaces() = filterNot { it.isWhitespace() }

    private companion object {
        val Samples = File("src/jvmTest/resources/markdown")
    }
}
