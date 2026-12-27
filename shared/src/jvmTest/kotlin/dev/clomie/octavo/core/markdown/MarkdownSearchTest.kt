package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.installImages
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.waitForOne
import kotlinx.coroutines.CompletableDeferred
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 本文の中の検索 */
@OptIn(ExperimentalTestApi::class)
class MarkdownSearchTest {
    private var answer = CompletableDeferred(Unit)
    private val store =
        ReferenceStore { references ->
            answer.await()
            references.associateWith {
                ReferencedItem("検索を速くする") { colors -> StateLook("Open", Glyph.Issue, colors.added) }
            }
        }
    private val actions =
        markdownActions(references = store)
    private var bodies by mutableStateOf(emptyList<List<MarkdownBlock>>())
    private val list = LazyListState()
    private lateinit var search: MarkdownSearch

    private val finding get() = search.control.finding

    /** 数えた所と、色を付けた所が食い違わない。どちらかだけが文の種類を見落とすと、ここで失敗する */
    @Test
    fun marksEveryFoundPlace() {
        installImages { false }
        for (file in Samples.listFiles().orEmpty().filter { it.extension == "html" }) {
            runComposeUiTest {
                val html = file.readText().replace("<details>", "<details open>")
                bodies = listOf(readMarkdown(html))
                setContent { OctavoTheme(darkTheme = true) { Whole() } }
                for (word in listOf("e", "の", "1")) {
                    find(word)
                    assertEquals(finding.hits.size, marks().size, "${file.name} の $word")
                }
            }
        }
    }

    /** 同じ文が 2 つあっても、今見せている方だけを濃く塗る */
    @Test
    fun tellsSameTextsApart() =
        runComposeUiTest {
            bodies = List(3) { readMarkdown("<p>LGTM</p>") }
            showList()
            find("lgtm")

            val tops =
                List(3) {
                    val top = shownMark().top
                    move(1)
                    top
                }

            assertEquals(3, marks().size)
            assertEquals(tops.sorted().distinct(), tops)
            assertEquals(tops.first(), shownMark().top)
        }

    /** 文の中のコードの前後に足した余白と、題名に替えた参照を、見えているとおりの文字で探せる */
    @Test
    fun findsVisibleCharacters() =
        runComposeUiTest {
            bodies = listOf(readMarkdown("<ul><li>先に run <code>verify</code> を動かす</li><li>${link(1)}</li></ul>"))
            showList()

            for (word in listOf("run verify を", "速くする #1")) {
                find(word)
                assertEquals(1, finding.hits.size, word)
                assertEquals(1, marks().size, word)
            }
            // 状態のアイコンの説明は、文字としては見えない
            find("open")
            assertEquals(0, finding.hits.size)
        }

    /** 題名が届いて文が変わったら、探し直す */
    @Test
    fun findsAgainWhenTitleArrives() =
        runComposeUiTest {
            answer = CompletableDeferred()
            bodies = listOf(readMarkdown("<ul><li>${link(1)}</li><li>検索</li></ul>"))
            showList()
            find("検索")
            assertEquals(1, finding.hits.size)

            val _ = answer.complete(Unit)
            waitForOne(hasText("検索を速くする", substring = true))
            waitForIdle()

            assertEquals(2, finding.hits.size)
            assertEquals(2, marks().size)
            assertEquals("検索", shownText())
        }

    /** 同じ中身の本文を読み直しても、変わった本文を読んでも、見せている所を保つ */
    @Test
    fun keepsShownPlaceAfterReload() =
        runComposeUiTest {
            bodies = listOf(readMarkdown("<p>検索 1</p><p>検索 2</p>"))
            showList()
            find("検索")
            move(1)

            for (html in listOf("<p>検索 1</p><p>検索 2</p>", "<p>前の文</p><p>後の検索 2</p>")) {
                bodies = listOf(readMarkdown(html))
                waitForIdle()
                assertTrue("検索 2" in shownText(), html)
            }
            assertEquals(2, finding.serial)
        }

    /** 閉じた折りたたみの中へ移るときに開く。利用者が閉じたら、閉じたままにする */
    @Test
    fun opensFoldedText() =
        runComposeUiTest {
            val inner = "<details><summary>内側</summary><p>奥の言葉</p></details>"
            bodies = listOf(readMarkdown("<p>前</p><details><summary>外側</summary>$inner</details>"))
            showList()
            find("奥の言葉")
            onNodeWithText("奥の言葉").assertIsDisplayed()

            onNodeWithText("外側").performClick()
            waitForIdle()

            onNodeWithText("奥の言葉").assertDoesNotExist()
        }

    /** 横に送るコードと表の中でも、見つけた言葉が見える所まで送る */
    @Test
    fun revealsWordInWideBlocks() =
        runComposeUiTest {
            val filler = "<p>間</p>".repeat(30)
            val code = "<pre><code>${"a".repeat(200)} goal\n${"b".repeat(200)}</code></pre>"
            val cells = "<td>${"長い文を書いたセル".repeat(4)}</td>".repeat(4)
            bodies = listOf(readMarkdown("$filler$code$filler<table><tr>$cells<td>goal</td></tr></table>$filler"))
            showList()
            find("goal")

            repeat(2) {
                val mark = shownMark()
                assertTrue(mark.left >= 0 && mark.right <= WIDTH && mark.top >= 0 && mark.bottom <= HEIGHT, "$mark")
                move(1)
            }
        }

    /** 横に送るコードの中へ移っても、外側のタブは動かない */
    @Test
    fun keepsTabWhileRevealing() =
        runComposeUiTest {
            val code = "<pre><code>${"a".repeat(200)} goal</code></pre>"
            bodies = listOf(readMarkdown("<p>間</p>".repeat(30) + code))
            lateinit var tabs: TabPagerState<Int>
            setContent {
                OctavoTheme(darkTheme = true) {
                    tabs = rememberTabPagerState(listOf(0, 1, 2), 1)
                    Box(Modifier.size(WIDTH.dp, HEIGHT.dp)) { TabPager(tabs) { if (it == 1) Listed() } }
                }
            }
            find("goal")

            assertEquals(1, tabs.target)
            assertEquals(0f, tabs.position - 1)
            assertTrue(shownMark().right <= WIDTH)
        }

    /** 見えている所か、その後ろにある、最初の 1 つから見せる */
    @Test
    fun startsFromVisibleText() =
        runComposeUiTest {
            bodies = List(4) { item -> readMarkdown((0..<40).joinToString("") { "<p>検索 $item-$it</p>" }) }
            showList()
            runOnIdle { list.requestScrollToItem(2, scrollOffset = 200) }
            waitForIdle()
            find("検索")

            val (item, index) = shownText().removePrefix("検索 ").split("-").map { it.toInt() }
            assertEquals(2, item)
            assertTrue(index in 1..15, "$index")
        }

    /** 別の画面から戻っても、同じ言葉の同じ所を見せる */
    @Test
    fun keepsFindingAfterReturning() =
        runComposeUiTest {
            var isAway by mutableStateOf(false)
            bodies = List(3) { readMarkdown("<p>検索 $it</p>") }
            setContent {
                OctavoTheme(darkTheme = true) {
                    val holder = rememberSaveableStateHolder()
                    if (!isAway) holder.SaveableStateProvider("screen") { Listed() }
                }
            }
            find("検索")
            move(1)

            isAway = true
            waitForIdle()
            isAway = false
            waitForIdle()

            assertEquals("検索 1", shownText())
            assertEquals(3, finding.hits.size)
        }

    private fun ComposeUiTest.showList() = setContent { OctavoTheme(darkTheme = true) { Listed() } }

    @Composable
    private fun Listed() {
        search =
            rememberMarkdownSearch(
                bodies.mapIndexed { index, body -> FindableItem(index, listOf(body)) },
                "Find",
                actions,
                SearchedList(list) { it as Int },
            )
        Box(Modifier.size(WIDTH.dp, HEIGHT.dp)) {
            LazyColumn(Modifier.fillMaxSize(), list) {
                items(bodies.size, key = { it }) { MarkdownView(bodies[it], search.actions) }
            }
        }
    }

    /** すべての文を、一度に描く */
    @Composable
    private fun Whole() {
        search =
            rememberMarkdownSearch(
                bodies.mapIndexed { index, body -> FindableItem(index, listOf(body)) },
                "Find",
                actions,
            )
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (body in bodies) MarkdownView(body, search.actions)
        }
    }

    private fun ComposeUiTest.find(word: String) = perform(FindAction.Search(word))

    private fun ComposeUiTest.move(distance: Int) = perform(FindAction.Move(distance))

    private fun ComposeUiTest.perform(action: FindAction) {
        runOnIdle { search.control.onFind(action) }
        waitForIdle()
    }

    /** 画面にある、色を付けた所 */
    private fun ComposeUiTest.marks(): List<Mark> =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { node ->
                node.config[SemanticsProperties.Text].flatMap { text ->
                    text.spanStyles.mapNotNull { span ->
                        val isShown = span.item.background == DarkOctavoColors.accent
                        if (!isShown && span.item.background != DarkOctavoColors.nameBackground) return@mapNotNull null
                        Mark(node, span.start, text.text, isShown)
                    }
                }
            }

    /** 今見せている所の、画面の中での場所 */
    private fun ComposeUiTest.shownMark(): Rect {
        val mark = marks().single { it.isShown }
        val layouts = mutableListOf<TextLayoutResult>()
        val _ =
            mark.node.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?.invoke(layouts)
        // 横に送るコードの位置は、送る前の左の端で返る
        val offset =
            mark.node.config
                .getOrNull(SemanticsProperties.HorizontalScrollAxisRange)
                ?.value
                ?.invoke() ?: 0f
        val rect = layouts.single().getBoundingBox(mark.start).translate(mark.node.positionInRoot)
        return rect.translate(-offset, 0f)
    }

    private fun ComposeUiTest.shownText(): String = marks().single { it.isShown }.text

    private class Mark(
        val node: SemanticsNode,
        val start: Int,
        val text: String,
        val isShown: Boolean,
    )

    private companion object {
        val Samples = File("src/jvmTest/resources/markdown")
        const val WIDTH = 360
        const val HEIGHT = 500

        fun link(number: Int): String {
            val url = "https://github.com/toga4/octavo/issues/$number"
            return """<a class="issue-link" data-url="$url" href="$url">#$number</a>"""
        }
    }
}
