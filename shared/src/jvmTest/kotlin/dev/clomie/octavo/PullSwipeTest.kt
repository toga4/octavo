package dev.clomie.octavo

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.feature.diff.DiffAction
import dev.clomie.octavo.feature.diff.DiffSamples
import dev.clomie.octavo.feature.diff.NoteAction
import dev.clomie.octavo.feature.diff.select
import dev.clomie.octavo.feature.pull.PullTab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/** PR の画面のタブを左右のスライドで切り替えたときの、「戻る」・見ていた位置・入力欄 */
@OptIn(ExperimentalTestApi::class)
class PullSwipeTest {
    private var diff by mutableStateOf(
        DiffSamples.state(DiffSamples.files).copy(display = DisplaySettings(LineDisplay.Scroll)),
    )
    private var talks by mutableStateOf(DiffSamples.talks(TalkSamples.inDiff))
    private val back = DirectNavigationEventInput()

    /** 拡大して選んだ文字の大きさ */
    private val sizes = mutableListOf<Int>()

    /** 画面を閉じた回数 */
    private var closedCount = 0

    /** スライドで移ったときは、タブを押したときと同じく、「戻る」で画面を閉じる */
    @Test
    fun closesAfterSwiping() =
        runComposeUiTest {
            show(PullTab.Overview)
            onNodeWithText("Overview").assertIsSelected()

            flickLeft()
            onTab(PullTab.Diff).assertIsSelected()
            flickHeadingLeft()
            onTab(PullTab.Activity).assertIsSelected()

            goBack()
            assertEquals(1, closedCount)
        }

    /** 会話から差分へ移った後にスライドで離れたら、差分に来直しても、「戻る」で会話に戻らない */
    @Test
    fun forgetsMoveAfterSwiping() =
        runComposeUiTest {
            show(PullTab.Activity)
            onAllNodes(hasText("DiffLine.kt:", substring = true)).onFirst().performClick()
            waitForIdle()
            onTab(PullTab.Diff).assertIsSelected()

            flickHeadingLeft()
            onTab(PullTab.Activity).assertIsSelected()
            flickRight()
            onTab(PullTab.Diff).assertIsSelected()

            goBack()
            assertEquals(1, closedCount)
        }

    /** コードを送っている指では、タブを切り替えない。送った量は、タブを替えても、パネルを開いて閉じても残る */
    @Test
    fun keepsSidewaysPosition() =
        runComposeUiTest {
            show()
            val start = codeLeft()
            onCode().performTouchInput { slide(center, -150f) }
            waitForIdle()
            onTab(PullTab.Diff).assertIsSelected()
            val moved = codeLeft()
            assertNotEquals(start, moved)

            onTab(PullTab.Activity).performClick()
            waitForIdle()
            onTab(PullTab.Diff).performClick()
            waitForIdle()
            assertEquals(moved, codeLeft())

            onNodeWithContentDescription("Files", useUnmergedTree = true).performClick()
            waitForIdle()
            onNodeWithContentDescription("Close").performClick()
            waitForIdle()
            assertEquals(moved, codeLeft())
        }

    /** 2 本の指での拡大と、長押しからの文字の選択では、タブを切り替えない */
    @Test
    fun keepsTabWhilePinchingOrSelecting() =
        runComposeUiTest {
            show()
            onRoot().performTouchInput {
                pinch(Offset(190f, 600f), Offset(40f, 600f), Offset(210f, 600f), Offset(390f, 600f))
            }
            waitForIdle()
            onTab(PullTab.Diff).assertIsSelected()
            assertNotEquals(emptyList(), sizes)

            onCode().performTouchInput {
                down(centerLeft + Offset(60f, 0f))
                advanceEventTime(viewConfiguration.longPressTimeoutMillis * 2)
                repeat(STEPS) { moveBy(Offset(40f, 0f)) }
                up()
            }
            waitForIdle()
            onTab(PullTab.Diff).assertIsSelected()
            assertEquals(null, diff.selection)
        }

    /** パネルは、見出しとタブも覆う。「戻る」では、パネルだけを閉じる */
    @Test
    fun coversHeaderWithPanel() =
        runComposeUiTest {
            show()
            onNodeWithContentDescription("Files", useUnmergedTree = true).performClick()
            waitForIdle()
            onNodeWithText("Overview").assertDoesNotExist()

            goBack()

            onTab(PullTab.Diff).assertIsSelected()
            assertEquals(0, closedCount)
        }

    /** 行へのコメントを書いている間は、スライドでは切り替えない。タブを押して離れても、書きかけは残り、「戻る」を横取りしない */
    @Test
    fun keepsNoteOnDiff() =
        runComposeUiTest {
            show()
            onCode().performTouchInput { click() }
            waitForIdle()
            onField().performTextInput("書きかけ")

            flickRight()
            onTab(PullTab.Diff).assertIsSelected()

            onTab(PullTab.Activity).performClick()
            waitForIdle()
            onField().assertDoesNotExist()
            goBack()
            assertEquals(1, closedCount)
            assertNotNull(diff.selection)

            onTab(PullTab.Diff).performClick()
            waitForIdle()
            onNode(hasSetTextAction() and hasText("書きかけ")).assertIsDisplayed()
        }

    /** 会話への入力欄は、開いたままほかのタブを見られる。ほかのタブから送っても、戻ると送った文が見える */
    @Test
    fun sendsFromOtherTab() =
        runComposeUiTest {
            show(PullTab.Activity)
            onNode(isVerticalList()).performScrollToIndex(TalkSamples.inDiff.size)
            onNodeWithText("Add a comment").performClick()
            onField().performTextInput("直しました")
            onAllNodes(hasText("Reply")).onFirst().performTouchInput { slide(center, 100f) }
            waitForIdle()
            onTab(PullTab.Diff).assertIsSelected()
            onField().assertIsDisplayed()

            onNodeWithContentDescription("Send").performClick()
            val old = TalkSamples.inDiff.first()
            val post =
                old.posts.first().copy(
                    createdAt = TalkSamples.now,
                    body = readMarkdown("送った文"),
                    reactions = Reactions("sent", emptyList(), canReact = true),
                )
            val sent = old.copy(id = "sent", posts = listOf(post), place = null)
            runOnIdle { talks = talks.copy(talks = listOf(sent) + talks.talks.orEmpty(), sentTo = Recipient.Whole) }
            waitForIdle()
            onField().assertDoesNotExist()

            onTab(PullTab.Activity).performClick()
            waitForIdle()
            onNodeWithText("送った文").assertIsDisplayed()
        }

    private fun ComposeUiTest.show(initialTab: PullTab = PullTab.Diff) =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            // PR の画面が受け取らなかった「戻る」は、アプリの画面の並びが受け取り、画面を閉じる
            NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) { closedCount++ }
            OctavoTheme {
                PullDiffStage(
                    diff,
                    talks,
                    ::perform,
                    Modifier.size(412.dp, 915.dp),
                    initialTab,
                    onBack = { closedCount++ },
                )
            }
        }

    private fun perform(action: DiffAction) {
        when (action) {
            is NoteAction.SelectLine -> {
                diff = diff.select(action.path, action.row)
            }

            is NoteAction.ClearSelection -> {
                diff = diff.copy(selection = null)
            }

            is DiffAction.SetCodeSize -> {
                sizes += action.size
            }

            else -> {}
        }
    }

    private fun ComposeUiTest.onTab(tab: PullTab) = onNode(isSelectable() and hasText(tab.label, substring = true))

    private fun ComposeUiTest.onCode() = onNode(hasText(CODE, substring = true) and isSelectable())

    private fun ComposeUiTest.codeLeft() =
        onNode(hasText(CODE, substring = true) and !isSelectable(), useUnmergedTree = true)
            .fetchSemanticsNode()
            .positionInRoot.x

    /** 行番号の列から、右へ払う。コードを送った量によらず、タブが動く */
    private fun ComposeUiTest.flickRight() = flick(Offset(10f, BODY_Y), 100f)

    /** ファイルの見出しから、左へ払う。コードの上からでは、コードを送る */
    private fun ComposeUiTest.flickHeadingLeft() {
        onAllNodes(hasText("DiffLine.kt", substring = true)).onFirst().performTouchInput { slide(center, -100f) }
        waitForIdle()
    }

    private fun ComposeUiTest.flickLeft() = flick(Offset(400f, BODY_Y), -100f)

    private fun ComposeUiTest.flick(
        from: Offset,
        distance: Float,
    ) {
        onRoot().performTouchInput { slide(from, distance) }
        waitForIdle()
    }

    private fun TouchInjectionScope.slide(
        from: Offset,
        distance: Float,
    ) {
        down(from)
        repeat(STEPS) { moveBy(Offset(distance / STEPS, 0f)) }
        up()
    }

    private fun ComposeUiTest.onField() = onNode(hasSetTextAction())

    private fun ComposeUiTest.goBack() {
        runOnIdle { back.backStarted(NavigationEvent()) }
        runOnIdle { back.backCompleted() }
        waitForIdle()
    }

    private companion object {
        const val CODE = "Row(Modifier.background(rowColor"
        const val BODY_Y = 700f
        const val STEPS = 5
    }
}
