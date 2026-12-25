package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.installImages
import dev.clomie.octavo.renderScreen
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** GitHub の `bodyHTML` をそのまま取った見本 (`resources/markdown`) を描く */
@OptIn(ExperimentalTestApi::class)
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

    /** 縦に長い画面の画像・大きさを指定した画像・表の中の画像・文と並ぶ絵文字・読めない画像 */
    @Test
    fun images() {
        installImages { "missing" !in it }
        renderScreen("markdown-images", content = { View(readMarkdown(IMAGES)) })
    }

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

    /** GitHub の HTML から数えたチェックボックスを、元の Markdown の同じ項目に対応させる */
    @Test
    fun findsTasksInSource() {
        for (sample in listOf("comment", "links")) {
            val tasks = readMarkdown(Samples.resolve("$sample.html").readText()).tasks()
            val source = Samples.resolve("$sample.md").readText()

            assertTrue(tasks.isNotEmpty())
            tasks.forEachIndexed { index, task ->
                val toggled = assertNotNull(toggleTaskIn(source, tasks, index), "$sample $task")
                val (before, after) = source.lines().zip(toggled.lines()).single { (before, after) -> before != after }
                assertTrue(task.text.substringBefore(' ') in after, "$task: $after")
                assertEquals(task.isDone, "[ ]" !in before)
                assertEquals(!task.isDone, "[ ]" !in after)
            }
        }
    }

    @Test
    fun togglesByTouch() =
        runComposeUiTest {
            val toggled = mutableListOf<Int>()
            var canUpdate by mutableStateOf(true)
            val blocks = readMarkdown(Samples.resolve("comment.html").readText())
            setContent {
                OctavoTheme {
                    MarkdownView(
                        blocks,
                        MarkdownActions(onCopy = {}, onReload = {}, diagramRenderer = null),
                        onToggleTask = if (canUpdate) ({ toggled += it }) else null,
                    )
                }
            }

            onAllNodes(isToggleable())[1].performClick()
            assertEquals(listOf(1), toggled)

            canUpdate = false
            onAllNodes(isToggleable()).assertCountEquals(0)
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
        // 見本の画像は、通信をしないので読めない
        installImages { false }
        renderScreen(name, darkTheme) { View(blocks, scroll) }
    }

    @Composable
    private fun View(
        blocks: List<MarkdownBlock>,
        scroll: Int = 0,
    ) = MarkdownView(
        blocks,
        MarkdownActions(onCopy = {}, onReload = {}, diagramRenderer = null),
        Modifier.verticalScroll(rememberScrollState(scroll * 2)).padding(horizontal = 14.dp),
    )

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

        const val IMAGES = """
            <p>縦に長い画面の画像。</p>
            <p><img src="https://example.com/a.png" alt="画面"></p>
            <p><img src="https://example.com/a.png" width="90" alt="左"> <img src="https://example.com/a.png" width="90" alt="右"></p>
            <table><tr><th>前</th><th>後</th></tr><tr>
            <td><img src="https://example.com/a.png" width="120" height="60"></td><td><img src="https://example.com/a.png" width="60"></td>
            </tr></table>
            <p>文と並ぶ <img class="emoji" alt=":octocat:" src="https://example.com/e.png" height="20" width="20"> 絵文字</p>
            <p><img src="https://example.com/missing.png" alt="読めない画面"></p>
        """
    }
}
