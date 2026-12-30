package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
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
import dev.clomie.octavo.core.code.LocalTextShare
import dev.clomie.octavo.core.design.OctavoTheme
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

    @Test
    fun selectsLink() =
        runComposeUiTest {
            show("""<p>before</p><p><a href="https://example.com">alpha beta</a></p>""")

            onText("alpha beta").performTouchInput { longClick() }
            waitForIdle()
            copy()

            assertEquals(listOf<Any>("alpha beta"), events.distinct())
        }

    private fun ComposeUiTest.onText(text: String) = onNodeWithText(text, useUnmergedTree = true)

    private fun task(text: String) = """<li class="task-list-item"><input type="checkbox"> $text</li>"""

    private fun ComposeUiTest.show(html: String) =
        setContent {
            // 共有する項目は、送る操作を渡したときだけ並ぶ
            CompositionLocalProvider(LocalTextShare provides {}) {
                OctavoTheme {
                    Box(Modifier.fillMaxSize().background(OctavoTheme.colors.background).padding(top = 200.dp)) {
                        MarkdownView(
                            readMarkdown(html),
                            MarkdownActions(onCopy = { events += it }, onReload = {}, MarkdownRenderers()),
                            onToggleTask = { events += it },
                        )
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
}
