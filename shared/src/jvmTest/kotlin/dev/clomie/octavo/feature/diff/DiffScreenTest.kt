package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.saveFrames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 一覧の位置を動かす操作を確かめる */
@OptIn(ExperimentalTestApi::class)
class DiffScreenTest {
    private var state by mutableStateOf(DiffSamples.state(DiffSamples.large))

    /** 画面の下から空ける高さ。キーボードが出て、一覧が短くなる様子を真似る */
    private var bottomInset by mutableStateOf(0.dp)
    private val added = mutableListOf<String>()

    /** 「戻る」の操作を送る入力 */
    private val back = DirectNavigationEventInput()

    /** コメントの保存に失敗する */
    private var failsToSave = false

    private fun perform(action: DiffAction) {
        when (action) {
            is DiffAction.ToggleFile -> {
                update(action.path, DiffFileState::toggleOpen)
            }

            is DiffAction.ToggleViewed -> {
                update(action.path, DiffFileState::toggleView)
            }

            is DiffAction.Show -> {
                state = state.copy(target = action.target)
            }

            is DiffAction.TargetShown -> {
                state = state.copy(target = null)
            }

            is NoteAction.SelectLine -> {
                state = state.select(action.path, action.row)
            }

            is NoteAction.ClearSelection -> {
                state = state.copy(selection = null)
            }

            is NoteAction.Add -> {
                added += action.text
                if (!failsToSave) state = state.noteSaved()
            }

            is NoteAction.DraftCleared -> {
                state = state.copy(isNoteSaved = false)
            }

            else -> {}
        }
    }

    private fun update(
        path: String,
        transform: (DiffFileState) -> DiffFileState,
    ) {
        state = state.update(path, transform)
    }

    @Test
    fun movesToSelectedFile() =
        runComposeUiTest {
            showDiff()
            openTree()
            list().performScrollToNode(hasText("Feature200.kt", substring = true))

            onNodeWithText("Feature200.kt", substring = true).performClick()

            waitForIdle()
            assertEquals(HEADER_TOP, top("Feature200.kt"))
        }

    /** ツリーと差分を行き来しながら読めるように、見ていた位置と閉じたディレクトリを保つ */
    @Test
    fun keepsTreeWhileReadingDiff() =
        runComposeUiTest {
            showDiff()
            openTree()
            list().performScrollToNode(hasText("module200", substring = true))
            onNodeWithText("module200/src/main").performClick()
            onNodeWithText("Feature200.kt").assertDoesNotExist()
            val position = top("module200/src/main")

            onNodeWithText("Feature201.kt").performClick()
            waitForIdle()
            openTree()

            onNodeWithText("Feature200.kt").assertDoesNotExist()
            assertEquals(position, top("module200/src/main"))
        }

    @Test
    fun switchesKindsInTree() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tree)
            showDiff()
            openTree()
            onNodeWithText("verification.lock").assertDoesNotExist()
            onNodeWithText("libs.versions.toml").assertExists()

            onNodeWithText("生成ファイル 1").performClick()
            onNodeWithText("通常 13").performClick()

            onNodeWithText("verification.lock").assertExists()
            onNodeWithText("libs.versions.toml").assertDoesNotExist()
        }

    /** 種類が 1 つだけなら切り替えるボタンが無いため、生成ファイルでも隠さない */
    @Test
    fun showsGeneratedFilesWhenThereAreNoOthers() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tree.filter { it.kind == FileKind.Generated })
            showDiff()

            openTree()

            onNodeWithText("verification.lock").assertExists()
        }

    @Test
    fun movesToLine() =
        runComposeUiTest {
            showDiff()
            val file = state.files[99]
            val line = file.content.rows[5] as DiffRow.Line

            runOnIdle { state = state.copy(target = DiffPosition(file.file.path, DiffSide.After, line.line.newNumber)) }

            waitForIdle()
            assertTrue(top(line.text.trim()) > HEADER_TOP * 2, "行がファイルの見出しに隠れている")
            onNodeWithText("Feature100.kt", substring = true).assertExists()
        }

    @Test
    fun keepsPositionWhenFileIsFolded() =
        runComposeUiTest {
            showDiff()
            val path = state.files[29].file.path
            // ファイルの途中まで進む
            val sections = state.sections()
            list().performScrollToIndex(sections.indexOfHeader(checkNotNull(sections.findFile(path))) + 5)
            assertEquals(HEADER_TOP, top("Feature30.kt"))

            onNode(hasContentDescription("確認済み") and isToggleable() and isInHeaderOf("Feature30.kt")).performClick()

            waitForIdle()
            assertEquals(HEADER_TOP, top("Feature30.kt"))
            onNodeWithText("Feature31.kt", substring = true).assertExists()
        }

    @Test
    fun keepsSelectedLineAboveEditor() =
        runComposeUiTest {
            showDiff()
            val line = onAllNodes(isSelectable() and hasText("val item", substring = true)).onLast()
            val text =
                line
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.Text]
                    .last()
                    .text
            line.performClick()

            waitForIdle()
            val selected = onNode(isSelected() and hasText(text)).fetchSemanticsNode().boundsInRoot
            val editor = onNodeWithContentDescription("コメント").fetchSemanticsNode().boundsInRoot
            assertTrue(selected.bottom < editor.top, "$selected が $editor に隠れている")
        }

    @Test
    fun keepsDraftWhileSelectionChanges() =
        runComposeUiTest {
            showDiff()
            onAllNodes(isSelectable()).onFirst().performClick()
            onNodeWithText("追加").assertIsNotEnabled()
            onNodeWithContentDescription("コメント").performTextInput("ここを直して")
            runOnIdle { perform(NoteAction.ClearSelection) }
            onNodeWithContentDescription("コメント").assertDoesNotExist()

            onAllNodes(isSelectable()).onFirst().performClick()
            onNodeWithText("追加").performClick()

            assertEquals(listOf("ここを直して"), added)
            // 追加した文は、次のコメントに残さない
            onAllNodes(isSelectable()).onFirst().performClick()
            onNodeWithText("ここを直して").assertDoesNotExist()
        }

    @Test
    fun keepsDraftWhenSavingFails() =
        runComposeUiTest {
            showDiff()
            failsToSave = true
            onAllNodes(isSelectable()).onFirst().performClick()
            onNodeWithContentDescription("コメント").performTextInput("ここを直して")

            onNodeWithText("追加").performClick()

            waitForIdle()
            onNodeWithText("ここを直して").assertExists()
            failsToSave = false
            onNodeWithText("追加").performClick()
            waitForIdle()
            onNodeWithContentDescription("コメント").assertDoesNotExist()
            assertEquals(listOf("ここを直して", "ここを直して"), added)
        }

    @Test
    fun keepsSelectedLineVisibleAfterOpeningLinesAbove() =
        runComposeUiTest {
            showDiff()
            val file = state.files.first()
            val last = file.content.rows.last() as DiffRow.Line
            runOnIdle { perform(NoteAction.SelectLine(file.file.path, last)) }
            waitForIdle()

            // 選んだ行の上にある省いた行を開くと、選んだ行の位置が一覧の後ろへずれる
            runOnIdle {
                val content = DiffContent(file.file.path, (1..30).map { "line $it" })
                update(file.file.path) {
                    it.copy(content = DiffRows(it.file).build(content, mapOf(0 to Revealed(0, 9))))
                }
            }
            waitForIdle()
            runOnIdle { bottomInset = 400.dp }

            waitForIdle()
            val selected = onNode(isSelected()).fetchSemanticsNode().boundsInRoot
            val editor = onNodeWithContentDescription("コメント").fetchSemanticsNode().boundsInRoot
            assertTrue(selected.bottom < editor.top, "$selected が $editor に隠れている")
        }

    @Test
    fun closesPanelWithBackAndKeepsPosition() =
        runComposeUiTest {
            showDiff()
            val path = state.files[29].file.path
            val sections = state.sections()
            list().performScrollToIndex(sections.indexOfHeader(checkNotNull(sections.findFile(path))) + 5)
            val before = top("Feature30.kt")

            openTree()
            waitUntilExactlyOneExists(hasContentDescription("閉じて差分に戻る"))
            runOnIdle { back.backStarted(NavigationEvent()) }
            runOnIdle { back.backCompleted() }

            waitUntil { onAllNodesWithContentDescription("閉じて差分に戻る").fetchSemanticsNodes().isEmpty() }
            assertEquals(before, top("Feature30.kt"))
        }

    @Test
    fun slidesPanelInFromRight() =
        runComposeUiTest {
            showDiff()
            val close = hasContentDescription("閉じて差分に戻る")
            mainClock.autoAdvance = false

            openTree()
            mainClock.advanceTimeBy(100)
            val sliding = onNode(close).fetchSemanticsNode().boundsInRoot.left
            mainClock.advanceTimeBy(1000)
            val settled = onNode(close).fetchSemanticsNode().boundsInRoot.left

            assertTrue(sliding > settled, "パネルが右から滑って入っていない ($sliding, $settled)")
        }

    /** 開閉の途中を `build/screens/transition-diff-*.png` に描く。合否は判定しない */
    @Test
    fun rendersPanelFrames() =
        runComposeUiTest {
            showDiff()
            mainClock.autoAdvance = false

            openTree()
            saveFrames("transition-diff-open", 50, 100, 200)
            mainClock.advanceTimeBy(1000)
            runOnIdle { back.backStarted(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT)) }
            runOnIdle { back.backProgressed(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT, progress = 0.4f)) }
            saveFrames("transition-diff-predictive", 50)
            runOnIdle { back.backCompleted() }
            saveFrames("transition-diff-release", 50, 150)
        }

    @Test
    fun closesPanelWhenFileIsSelected() =
        runComposeUiTest {
            showDiff()
            openTree()
            waitUntilExactlyOneExists(hasContentDescription("閉じて差分に戻る"))
            list().performScrollToNode(hasText("Feature200.kt", substring = true))

            onNodeWithText("Feature200.kt", substring = true).performClick()

            waitUntil { onAllNodesWithContentDescription("閉じて差分に戻る").fetchSemanticsNodes().isEmpty() }
            assertEquals(HEADER_TOP, top("Feature200.kt"))
        }

    private fun ComposeUiTest.showDiff() =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            OctavoTheme {
                DiffScreen(
                    state,
                    ::perform,
                    onBack = {},
                    onOpenInBrowser = {},
                    onCopy = {},
                    modifier = Modifier.padding(bottom = bottomInset),
                )
            }
        }

    @IgnorableReturnValue
    private fun ComposeUiTest.openTree() = onNodeWithContentDescription("ファイル", useUnmergedTree = true).performClick()

    private fun ComposeUiTest.list() = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))

    private fun ComposeUiTest.top(text: String) =
        onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot.top

    private fun ComposeUiTest.isInHeaderOf(text: String): SemanticsMatcher {
        val bounds = onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot
        return SemanticsMatcher("$text と同じ行") { it.boundsInRoot.center.y in bounds.top..bounds.bottom }
    }

    private companion object {
        /** 題名の行と区切り線の下 */
        const val HEADER_TOP = 42f
    }
}
