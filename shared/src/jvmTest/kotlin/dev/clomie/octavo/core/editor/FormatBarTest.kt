package dev.clomie.octavo.core.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.core.design.OctavoTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalFoundationApi::class)
class FormatBarTest {
    private val draft = TextFieldState()
    private val back = DirectNavigationEventInput()

    /** 改行を入力すると続きの印が付き、1 回の「元に戻す」で、印だけを取り消せる */
    @Test
    fun continuesListByTyping() =
        runComposeUiTest {
            show()
            field().performTextInput("- a")
            enter()
            assertEquals("- a\n- |", draft.content.show())

            runOnIdle { draft.undoState.undo() }
            waitForIdle()
            assertEquals("- a\n", draft.text.toString())

            runOnIdle { draft.undoState.undo() }
            enter()
            enter()
            assertEquals("- a\n|", draft.content.show())
        }

    /** 貼り付けた文の改行には、印を付けない */
    @Test
    fun leavesPastedText() =
        runComposeUiTest {
            show()
            field().performTextInput("- a")
            field().performTextInput("b\nc\n")

            waitForIdle()

            assertEquals("- ab\nc\n", draft.text.toString())
        }

    /** 選んだ文字を改行に置き換えたときも、続きの印を付ける */
    @Test
    fun continuesListOverSelection() =
        runComposeUiTest {
            show()
            runOnIdle { draft.change { editorText("- a<b>c") } }
            enter()

            assertEquals("- a\n- |c", draft.content.show())
        }

    /** 種類を選んでいる間も、書いている欄から焦点を移さない */
    @Test
    fun choosesKindOfAlert() =
        runComposeUiTest {
            show()
            field().performClick()
            button("囲み").performScrollTo().performClick()
            field().assertIsFocused()
            onNodeWithText("Warning").performClick()

            assertEquals("> [!WARNING]\n> |", draft.content.show())
            field().assertIsFocused()
        }

    /** 「戻る」では一覧だけを閉じ、入力欄は残す */
    @Test
    fun closesChoicesWithBack() =
        runComposeUiTest {
            var isClosed = false
            show(onBack = { isClosed = true })
            button("囲み").performScrollTo().performClick()

            goBack()
            onNodeWithText("Warning").assertDoesNotExist()
            assertFalse(isClosed)

            goBack()
            assertTrue(isClosed)
        }

    /** 入れ子にできるときだけ、字下げを押せる */
    @Test
    fun enablesIndentOnlyWhenItNests() =
        runComposeUiTest {
            show()
            field().performTextInput("- a")
            button("字下げを深くする").assertIsNotEnabled()
            enter()
            button("字下げを深くする").assertIsEnabled()
            button("字下げを浅くする").assertIsNotEnabled()

            button("字下げを深くする").performScrollTo().performClick()

            assertEquals("- a\n  - |", draft.content.show())
            button("字下げを深くする").assertIsNotEnabled()
            button("字下げを浅くする").assertIsEnabled()
        }

    private fun ComposeUiTest.enter() {
        field().performTextInput("\n")
        waitForIdle()
    }

    private fun ComposeUiTest.field() = onNodeWithContentDescription("コメント")

    private fun ComposeUiTest.button(label: String) = onNodeWithContentDescription(label)

    private fun ComposeUiTest.goBack() {
        runOnIdle { back.backStarted(NavigationEvent()) }
        runOnIdle { back.backCompleted() }
        waitForIdle()
    }

    private fun ComposeUiTest.show(onBack: () -> Unit = {}) =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            OctavoTheme(darkTheme = true) {
                val size = rememberEditorSize()
                EditorPanel(
                    size,
                    onBack,
                    top = {},
                    field = { EditorField(draft, remember { FocusRequester() }, size) },
                    bar = { FormatBar(draft) {} },
                )
            }
        }
}
