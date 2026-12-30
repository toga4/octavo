package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.clomie.octavo.awaitDrawing
import dev.clomie.octavo.awaitOnScreen
import dev.clomie.octavo.core.code.LocalTextShare
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.label
import dev.clomie.octavo.press
import dev.clomie.octavo.saveAs
import dev.clomie.octavo.takeScreen
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

/**
 * 押せるものの中の文字を、長押しで選ぶ。
 *
 * JVM では、押したものが焦点を受け取り、選択が解除される。Robolectric では、拡大鏡が落ちる。そのため、エミュレータで確かめる。
 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class BodySelectionOnDeviceTest {
    private val events = mutableListOf<Any>()
    private val shared = mutableListOf<String>()

    private val references =
        ReferenceStore { references ->
            references.associateWith {
                ReferencedItem(TITLE) { colors -> StateLook("Open", Glyph.Issue, colors.added) }
            }
        }

    private val actions =
        MarkdownActions(onCopy = { events += it }, onReload = {}, MarkdownRenderers(references = references))

    /** チェックボックスのある項目の文を選んでも、切り替わらない。選んだときのメニューを、`selection.png` に残す */
    @Test
    fun selectsTextOfTasks() =
        runComposeUiTest {
            show("<h2>Tasks</h2><p>Before the next release</p><ul>${task("alpha")}${task("beta")}</ul>")

            // 長押しした項目から、次の項目の終わりまで引く
            onText("alpha").performTouchInput {
                down(centerLeft + Offset(1f, 0f))
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                moveTo(Offset(width * 2f, height * 1.5f))
                up()
            }
            waitForIdle()
            awaitDrawing()
            takeScreen().saveAs("selection.png")
            assertEquals(emptyList(), events)

            copy()
            assertEquals(listOf<Any>("- [ ] alpha\n- [ ] beta"), events.distinct())

            onText("alpha").performTouchInput { click() }
            waitForIdle()
            assertEquals(1, events.distinct().size, "選択を解除するタップで、チェックボックスが切り替わった")
        }

    /** 選んだときのメニューから、選んだ文字を共有する。開いたメニューを、`selection-menu.png` に残す */
    @Test
    fun sharesSelectedText() =
        runComposeUiTest {
            show("<p>alpha</p>")
            onText("alpha").performTouchInput { longClick() }
            waitForIdle()

            // 幅が足りないと、OS は後ろの項目を ⋮ の中に入れる
            val first = awaitOnScreen(SHARE, MORE)
            if (first.label == MORE) first.press()
            val share = awaitOnScreen(SHARE)
            awaitDrawing()
            takeScreen().saveAs("selection-menu.png")
            share.press()

            waitUntil(timeoutMillis = TIMEOUT_MILLIS) { shared.isNotEmpty() }
            assertEquals(listOf("alpha"), shared)
        }

    @Test
    fun selectsLink() =
        runComposeUiTest {
            show("""<p>before</p><p><a href="https://example.com">alpha beta</a></p>""")

            onText("alpha beta").performTouchInput { longClick() }
            waitForIdle()
            copy()

            assertEquals(listOf<Any>("alpha beta"), events.distinct())
        }

    /** 別のコメントのチェックボックスを押しても、選択の解除だけをする */
    @Test
    fun clearsSelectionByTapOnOtherBody() =
        runComposeUiTest {
            show("<p>alpha</p>", "<ul>${task("beta")}</ul>")
            onText("alpha").performTouchInput { longClick() }
            waitForIdle()

            onText("beta").performTouchInput { click() }
            waitForIdle()
            copy()
            assertEquals(emptyList(), events)

            // 間を空けずに押すと、ダブルタップとして単語を選ぶ
            mainClock.advanceTimeBy(TAP_INTERVAL)
            onText("beta").performTouchInput { click() }
            waitForIdle()
            assertEquals(listOf<Any>(0), events)
        }

    /** 状態のアイコンの後ろでも、押した所の文字を選ぶ */
    @Test
    fun selectsTextAfterIcon() =
        runComposeUiTest {
            val url = "https://github.com/toga4/octavo/issues/12"
            show("""<ul><li><a class="issue-link" data-url="$url" href="$url">#12</a> alpha</li></ul>""")
            waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
                onAllNodes(hasText(TITLE, substring = true)).fetchSemanticsNodes().size == 1
            }

            onNode(hasText(TITLE, substring = true)).performTouchInput { longClick(centerRight - Offset(5f, 0f)) }
            waitForIdle()
            copy()

            assertEquals(listOf<Any>("alpha"), events.distinct())
        }

    private fun ComposeUiTest.onText(text: String) = onNodeWithText(text, useUnmergedTree = true)

    private fun task(text: String) = """<li class="task-list-item"><input type="checkbox"> $text</li>"""

    private fun ComposeUiTest.show(vararg bodies: String) =
        setContent {
            CompositionLocalProvider(LocalTextShare provides { shared += it }) {
                OctavoTheme {
                    ClearsBodySelection {
                        Column(
                            Modifier.fillMaxSize().background(OctavoTheme.colors.background).padding(top = 200.dp),
                            // 選んだ文字のすぐ下には、範囲を変えるつまみが重なる
                            Arrangement.spacedBy(60.dp),
                        ) {
                            for (body in bodies) {
                                MarkdownView(readMarkdown(body), actions, onToggleTask = { events += it })
                            }
                        }
                    }
                }
            }
        }

    /** 選んだ文字をコピーする。キーでのコピーでは、選択を解除しない */
    private fun ComposeUiTest.copy() {
        onAllNodes(isRoot()).onFirst().performKeyInput {
            withKeyDown(Key.CtrlLeft) {
                keyDown(Key.C)
                keyUp(Key.C)
            }
        }
        waitForIdle()
    }

    private companion object {
        const val TITLE = "Fix search"
        const val SHARE = "Share"

        /** ⋮ の、OS が付けた名前 */
        const val MORE = "More options"
        const val TIMEOUT_MILLIS = 10_000L
        const val TAP_INTERVAL = 1_000L
    }
}
