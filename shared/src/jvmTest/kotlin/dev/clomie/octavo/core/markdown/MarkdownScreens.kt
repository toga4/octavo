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
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.formula.MathJaxTest
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.installEmbeddedImages
import dev.clomie.octavo.installImages
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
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

    /** 一覧の項目の中の参照。状態の印・折り返す題名・読めない参照・文の途中の参照・入れ子の項目 */
    @Test
    fun references() = renderReferences("markdown-references", darkTheme = true)

    @Test
    fun referencesLight() = renderReferences("markdown-references-light", darkTheme = false)

    /** 縦に長い画面の画像・大きさを指定した画像・表の中の画像・文と並ぶ絵文字・読めない画像 */
    @Test
    fun images() {
        installImages { "missing" !in it }
        renderScreen("markdown-images", content = { View(readMarkdown(IMAGES)) })
    }

    /** 文の中の数式・文から分けた数式・画面に収まらない数式・表と引用の中の数式・書き方を誤った数式 */
    @Test
    fun formulas() = renderFormulas("markdown-formulas", darkTheme = true)

    @Test
    fun formulasLight() = renderFormulas("markdown-formulas-light", darkTheme = false)

    /** 続く行のコードの背景は、くっつかない。折り返したコードも、背景の端に文字が付かない */
    @Test
    fun inlineCode() = renderScreen("markdown-inline-code") { View(readMarkdown(INLINE_CODE)) }

    @Test
    fun inlineCodeLight() =
        renderScreen("markdown-inline-code-light", darkTheme = false) { View(readMarkdown(INLINE_CODE)) }

    /** 画面に収まらない表とコード。初めは横に送り、収まるものには切り替えのボタンを出さない */
    @Test
    fun wide() = renderScreen("markdown-wide") { View(readMarkdown(WIDE)) }

    @Test
    fun wideFolded() =
        renderScreen(
            "markdown-wide-folded",
            interact = {
                // 表を折り返すと下のコードが動くため、下から順に押す
                for (y in listOf(CODE_TOGGLE_Y, TABLE_TOGGLE_Y)) {
                    down(if (y == TABLE_TOGGLE_Y) TABLE_TOGGLE_X else CODE_TOGGLE_X, y)
                    advance(32)
                    up(if (y == TABLE_TOGGLE_Y) TABLE_TOGGLE_X else CODE_TOGGLE_X, y)
                    advance(480)
                }
            },
        ) { View(readMarkdown(WIDE)) }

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

    /** 点・チェックボックス・番号の、文の始まりがそろう。桁の多い番号があれば、その一覧だけを広げる */
    @Test
    fun lists() =
        renderScreen("markdown-lists") {
            val task = """<li class="task-list-item"><input type="checkbox"> 項目</li>"""
            val inner = "<ul><li>入れ子の項目</li></ul>"
            val html =
                "<p>順序なし</p><ul><li>項目$inner</li><li>項目</li></ul>" +
                    "<p>チェックボックス</p><ul>$task$task</ul>" +
                    "<p>1 桁の番号</p><ol><li>項目$inner</li><li>項目</li></ol>" +
                    "<p>2 桁の番号</p><ol start=\"8\">${"<li>項目</li>".repeat(4)}</ol>" +
                    "<p>3 桁の番号</p><ol start=\"98\">${"<li>項目</li>".repeat(4)}</ol>"
            View(readMarkdown(html))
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
                        markdownActions(),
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

    /** 自分へのメンションは、文の途中・コードの隣・折り返した行・一覧の項目・表のどこでも目立つ */
    @Test
    fun mentions() = renderMentions("markdown-mentions", darkTheme = true)

    @Test
    fun mentionsLight() = renderMentions("markdown-mentions-light", darkTheme = false)

    private fun renderMentions(
        name: String,
        darkTheme: Boolean,
    ) {
        val viewer =
            object : ViewerName {
                override val login = MutableStateFlow<String?>("toga4")

                override suspend fun load() = Unit
            }
        val blocks = readMarkdown(Samples.resolve("mentions.html").readText())
        renderScreen(name, darkTheme) { View(blocks, actions = markdownActions(viewer = viewer)) }
    }

    private fun renderReferences(
        name: String,
        darkTheme: Boolean,
    ) {
        val blocks = readMarkdown(Samples.resolve("references.html").readText())
        val store =
            ReferenceStore { it.associateWith { at -> sampleItem(at.number) }.filterKeys { at -> at.number != 114 } }
        runBlocking { store.load(blocks.references()) }
        val actions = markdownActions(references = store)
        renderScreen(name, darkTheme) { View(blocks, actions = actions) }
    }

    /** 番号ごとに、違う状態と長さの題名を返す */
    private fun sampleItem(number: Int): ReferencedItem {
        val title = listOf("検索を速くする", "検索の結果を、開いたファイルごとにまとめて、見出しで区切る", "索引を作る")[number % 3]
        val states = PullState.entries
        val statuses = IssueStatus.Stage.entries
        return ReferencedItem(title) { colors ->
            if (number % 2 == 0) {
                val state = states[number / 2 % states.size]
                StateLook(state.name, state.glyph, state.color(colors))
            } else {
                IssueStatus(id = null, "状態", statuses[number / 2 % statuses.size]).look(colors)
            }
        }
    }

    private fun renderFormulas(
        name: String,
        darkTheme: Boolean,
    ) {
        val html = Samples.resolve("formulas.html").readText()
        val actions = markdownActions(formula = MathJaxTest.MathJax)
        // 描画の時刻は自分で進めるため、別のスレッドで描く数式を、先に描いておく
        runBlocking {
            parseHtml(html).flatMap { it.formulas() }.forEach { actions.formulas.draw(it) }
        }
        installEmbeddedImages()
        renderScreen(name, darkTheme) { View(readMarkdown(html), actions = actions) }
    }

    private fun HtmlNode.formulas(): List<Formula> =
        when {
            this !is HtmlNode.Element -> emptyList()
            isFormula() -> listOf(readFormula(this))
            else -> children.flatMap { it.formulas() }
        }

    @Composable
    private fun View(
        blocks: List<MarkdownBlock>,
        scroll: Int = 0,
        actions: MarkdownActions = markdownActions(),
    ) = MarkdownView(
        blocks,
        actions,
        Modifier.verticalScroll(rememberScrollState(scroll * 2)).padding(horizontal = ScreenEdge),
    )

    private fun HtmlNode.visibleTexts(): List<String> =
        when (this) {
            is HtmlNode.Text -> {
                listOf(text).filter { it.isNotBlank() }
            }

            is HtmlNode.Element -> {
                when {
                    isHidden() || isReplaced() -> emptyList()

                    // `$` は、数式の印なので見せない
                    isFormula() -> listOf(text.trim().trim('$'))

                    else -> children.flatMap { it.visibleTexts() }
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

        /** 切り替えのボタンの位置 (dp) */
        const val TABLE_TOGGLE_X = 383f
        const val TABLE_TOGGLE_Y = 42f
        const val CODE_TOGGLE_X = 349f
        const val CODE_TOGGLE_Y = 194f

        const val INLINE_CODE =
            "<h3>見出しの <code>LineDisplay</code></h3>" +
                "<p>一覧の <code>PullsScreen.kt</code> と <code>FilterMenu.kt</code> を、<code>PullFilter</code> の値で絞る。" +
                "続く行の <code>DiffScreen.kt</code> と <code>DiffToolbar.kt</code> も、" +
                "同じ <code>PullFilter</code> を読む。</p>" +
                "<p>空白なしで続く<code>Wrap</code>、<code>Scroll</code>、「<code>Fold</code>」と、" +
                "<code>Expand</code>・<code>Collapse</code>・<code>Toggle</code>も、文字と重ならない。</p>" +
                "<p><code>shared/src/commonMain/kotlin/dev/clomie/octavo/core/markdown/InlineCode.kt</code>" +
                " は、折り返す。</p>" +
                "<ul><li><code>jpg</code> と <code>国</code> と <a href=\"https://example.com\"><code>リンク</code></a> と " +
                "<code>a <b>b</b> c</code></li></ul>" +
                "<table><tr><th>名前</th><th>意味</th></tr><tr><td><code>Wrap</code></td><td>折り返す</td></tr></table>"

        const val WIDE = """
            <p>一覧と本文の見せ方を、次のように変える。</p>
            <table><thead><tr><th>項目</th><th>今の動き</th><th>変えた後の動き</th><th>関係するファイル</th><th>備考</th></tr></thead><tbody>
            <tr><td>一覧の絞り込み</td><td>すべてのリポジトリの PR を、更新の新しい順に並べる</td><td>選んだリポジトリの PR だけを並べる</td><td><code>PullsScreen.kt</code></td><td>選んだ条件は、アプリを閉じても残す</td></tr>
            <tr><td>コードの折り返し</td><td>折り返さず、横に送る</td><td>ボタンで、折り返しと横の送りを切り替える</td><td><code>CodeBlock.kt</code></td><td>差分の画面と同じ印を使う</td></tr>
            </tbody></table>
            <pre>fun List&lt;Pull&gt;.inRepositories(selected: Set&lt;String&gt;): List&lt;Pull&gt; =
    if (selected.isEmpty()) this else filter { pull -&gt; pull.repository.nameWithOwner in selected }</pre>
            <p>画面に収まる表とコードには、切り替えのボタンを出さない。</p>
            <table><tr><th>表示</th><th>既定</th></tr><tr><td>折り返し</td><td>いいえ</td></tr></table>
            <pre>val hanging = line.indent + 2</pre>
        """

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
