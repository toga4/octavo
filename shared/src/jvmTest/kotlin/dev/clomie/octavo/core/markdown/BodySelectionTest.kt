package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals

/** 描いた本文の文字を、指で選ぶ */
@OptIn(ExperimentalTestApi::class)
class BodySelectionTest {
    /** コピーした文字・切り替えたチェックボックスの番号・開いたリンクを、起きた順に並べたもの */
    private val events = mutableListOf<Any>()

    /** 段落・箇条書き・表・コードをまたいで選んでも、貼った先で区切りが分かる */
    @Test
    fun copiesAcrossBlocks() =
        runComposeUiTest {
            show(DOCUMENT)

            drag("はじめ", "おわり")

            assertEquals(COPIED, copy())
        }

    /** 1 つの項目の中だけを選んだときは、行頭の点を付けない */
    @Test
    fun copiesOnlyTextOfItem() =
        runComposeUiTest {
            show("<ul><li>前の項目</li><li>選ぶ項目</li></ul>")

            drag("選ぶ項目", "選ぶ項目")

            assertEquals("選ぶ項目", copy())
        }

    /** コードの余白と、参照の状態のアイコンは、書いた文に無い */
    @Test
    fun copiesWithoutAddedCharacters() =
        runComposeUiTest {
            show("<ul><li>先頭の<code>width</code>は${reference(12)}だ</li></ul><p>次</p>")
            waitForOne(hasText("検索を速くする", substring = true))

            // JVM では、アイコンの後ろの文字の位置がずれる (countsPlaceholderAsOne)。文の途中で終えず、次の段落まで選ぶ
            drag("先頭", "次")
            assertEquals("- 先頭のwidthは検索を速くする #12だ\n\n次", copy())
            tap("先頭")
            press("width")
            assertEquals("width", copy())
        }

    /** 選択をやめるつもりのタップで、GitHub の本文を変えたり、別の画面を開いたりしない */
    @Test
    fun onlyClearsSelectionOnTap() {
        val results = mapOf("task" to listOf<Any>(0), "link" to listOf<Any>(URL), "summary" to emptyList())
        for ((text, expected) in results) {
            runComposeUiTest {
                show(
                    "<p>alpha</p>$TASK<p>${link("link")}</p><details><summary>summary</summary><p>inside</p></details>",
                )
                press("alpha")
                assertEquals("alpha", copy())

                tap(text)
                assertEquals(null, copy())
                assertEquals(emptyList(), events)
                onNodeWithText("inside").assertDoesNotExist()

                // 解除した後のタップは、いつもどおりに動く
                tap(text)
                assertEquals(expected, events)
                if (text == "summary") onNodeWithText("inside").assertExists()
                events.clear()
            }
        }
    }

    /** 別のコメントを押しても、選択の解除だけをする。長押しなら、そこで選び直す */
    @Test
    fun clearsSelectionByTapOnOtherBody() =
        runComposeUiTest {
            show("<p>alpha</p>", TASK, "<p>gamma</p>")
            press("alpha")

            tap("task")
            assertEquals(null, copy())
            assertEquals(emptyList(), events)
            tap("task")
            assertEquals(listOf<Any>(0), events)

            press("alpha")
            press("gamma")
            assertEquals("gamma", copy())
        }

    /** リンクだけの段落や項目も、長押しで選べる。リンクは開かない */
    @Test
    fun selectsPressedLink() =
        runComposeUiTest {
            show("<p>前の文</p><ul><li>${link("検索を速くする")}</li><li>続きは${link("こちら")}から</li></ul>")

            press("検索を速くする")
            assertEquals("検索を速くする", copy())
            press("こちら")
            assertEquals("こちら", copy())

            assertEquals(emptyList(), events)
        }

    /** 本文に重ねて見せた脚注の中だけを選ぶ */
    @Test
    fun selectsInFootnote() =
        runComposeUiTest {
            val number = """<sup><a href="#user-content-fn-1-0a" data-footnote-ref="">1</a></sup>"""
            val note = """<li id="user-content-fn-1-0a"><p>footnote</p></li>"""
            show("<p>本文$number</p><section data-footnotes=\"\" class=\"footnotes\"><ol>$note</ol></section>")
            onNodeWithText("本文1").performFirstLinkClick()
            waitForIdle()

            onAllNodesWithText("footnote").onLast().performTouchInput { longClick(center) }
            waitForIdle()

            assertEquals("footnote", copy())
        }

    /** 画面より長い本文の途中を選んでも、読んでいる所から動かない */
    @Test
    fun staysAtSelectedText() =
        runComposeUiTest {
            val list = LazyListState()
            setContent {
                OctavoTheme {
                    LazyColumn(Modifier.size(320.dp, 300.dp), list) {
                        item {
                            Column {
                                Spacer(Modifier.height(100.dp))
                                MarkdownView(readMarkdown((1..60).joinToString("") { "<p>row$it</p>" }), actions())
                            }
                        }
                        item { Spacer(Modifier.height(500.dp)) }
                    }
                }
            }
            runOnIdle { list.dispatchRawDelta(900f) }
            waitForIdle()
            val before = list.firstVisibleItemScrollOffset

            press("row35")

            assertEquals("row35", copy())
            assertEquals(before, list.firstVisibleItemScrollOffset)
        }

    private fun ComposeUiTest.show(vararg bodies: String) =
        setContent {
            val uriHandler =
                object : UriHandler {
                    override fun openUri(uri: String) {
                        events += uri
                    }
                }
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                OctavoTheme {
                    ClearsBodySelection {
                        // 選んだ文字のすぐ下には、範囲を変えるつまみが重なる
                        Column(Modifier.size(320.dp, 700.dp), Arrangement.spacedBy(40.dp)) {
                            for (body in bodies) {
                                MarkdownView(readMarkdown(body), actions(), onToggleTask = { events += it })
                            }
                        }
                    }
                }
            }
        }

    private fun actions() =
        markdownActions(
            references =
                ReferenceStore { references ->
                    references.associateWith {
                        ReferencedItem("検索を速くする") { colors -> StateLook("Open", Glyph.Issue, colors.added) }
                    }
                },
            onCopy = { events += it },
        )

    /** [from] の初めの文字を長押しし、[to] の終わりの文字まで引く */
    private fun ComposeUiTest.drag(
        from: String,
        to: String,
    ) {
        val start = boundsOf(from).centerLeft + Offset(1f, 0f)
        val end = boundsOf(to).centerRight - Offset(1f, 0f)
        root().performTouchInput {
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(end)
            up()
        }
        waitForIdle()
    }

    private fun ComposeUiTest.press(text: String) {
        root().performTouchInput { longClick(boundsOf(text).center) }
        waitForIdle()
    }

    private fun ComposeUiTest.tap(text: String) {
        root().performTouchInput { click(boundsOf(text).center) }
        waitForIdle()
        // 間を空けずに押すと、ダブルタップとして単語を選ぶ
        mainClock.advanceTimeBy(TAP_INTERVAL)
    }

    /** 選んでいる文字をコピーして返す。選んでいなければ null */
    private fun ComposeUiTest.copy(): Any? {
        val before = events.size
        root().performKeyInput {
            // コピーのキーは、OS によって Ctrl + C か Command + C になる
            keyDown(Key.CtrlLeft)
            keyDown(Key.MetaLeft)
            keyDown(Key.C)
            keyUp(Key.C)
            keyUp(Key.MetaLeft)
            keyUp(Key.CtrlLeft)
        }
        waitForIdle()
        val copied = events.drop(before).distinct()
        while (events.size > before) events.removeLast()
        return copied.singleOrNull()
    }

    /** 選ぶと、メニューを別のウィンドウに出すため、根が複数ある。画面の根は、その先頭 */
    private fun ComposeUiTest.root() = onAllNodes(isRoot()).onFirst()

    private fun ComposeUiTest.boundsOf(text: String): Rect {
        val node = onNode(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        val start = layout.layoutInput.text.indexOf(text)
        val first = layout.getBoundingBox(start)
        val last = layout.getBoundingBox(start + text.lastIndex)
        return Rect(first.topLeft, last.bottomRight).translate(node.positionInRoot)
    }

    private companion object {
        const val TAP_INTERVAL = 1_000L
        const val URL = "https://example.com"

        const val TASK = """<ul><li class="task-list-item"><input type="checkbox"> task</li></ul>"""

        fun link(text: String) = """<a href="$URL">$text</a>"""

        fun reference(number: Int): String {
            val url = "https://github.com/toga4/octavo/issues/$number"
            return """<a class="issue-link" data-url="$url" href="$url">#$number</a>"""
        }

        val DOCUMENT =
            """
            <h2>はじめ</h2>
            <p>文の<code>code</code>と続き</p>
            <ul><li>点 1<ol><li>番号 1</li><li>番号 2</li></ol></li><li>点 2</li></ul>
            <ul>
            <li class="task-list-item"><input type="checkbox"> 残り</li>
            <li class="task-list-item"><input type="checkbox" checked> 済み</li>
            </ul>
            <table><tr><th>列 A</th><th>列 B</th><th>列 C</th></tr><tr><td>a</td><td></td><td>c</td></tr></table>
            <pre>fun a() {
                b()
            }</pre>
            <blockquote><p>引用</p></blockquote>
            <p>おわり</p>
            """.trimIndent()

        val COPIED =
            """
            はじめ

            文のcodeと続き

            - 点 1
              1. 番号 1
              2. 番号 2
            - 点 2

            - [ ] 残り
            - [x] 済み

            列 A	列 B	列 C
            a		c

            fun a() {
                b()
            }

            引用

            おわり
            """.trimIndent()
    }
}
