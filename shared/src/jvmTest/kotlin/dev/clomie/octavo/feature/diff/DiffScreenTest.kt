package dev.clomie.octavo.feature.diff

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEvent
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.saveFrames
import dev.clomie.octavo.waitForCondition
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** 一覧の位置を動かす操作・パネルの開閉・書きかけの文を確かめる */
@OptIn(ExperimentalTestApi::class)
class DiffScreenTest : DiffScreenFixture() {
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

    /** 遠くのファイルで見つけた言葉も、閉じているファイルを開いて見せる。画面の一番上の場所を、探している間だけ伝える */
    @Test
    fun showsFoundRow() =
        runComposeUiTest {
            state = state.copy(files = state.files.map { it.copy(isOpen = false) })
            showDiff()
            waitForIdle()
            assertEquals(null, topPlace)

            state = state.finding("id = 200,")

            waitForOne(hasText("id = 200, name = \"項目 1\"", substring = true))
            onNodeWithText("id = 200, name = \"項目 1\"", substring = true).assertIsDisplayed()
            waitForIdle()
            assertNotEquals("module1/src/main/kotlin/Feature1.kt", checkNotNull(topPlace).path)
            onNodeWithContentDescription("Files", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithContentDescription("Next match").assertIsDisplayed()
        }

    @Test
    fun switchesKindsInTree() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tree)
            showDiff()
            openTree()
            onNodeWithText("verification.lock").assertDoesNotExist()
            onNodeWithText("libs.versions.toml").assertExists()

            onNodeWithText("Generated 1").performClick()
            onNodeWithText("Source 13").performClick()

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
            assertTrue(top(line.code.text.trim()) > HEADER_TOP * 2, "行がファイルの見出しに隠れている")
            onNodeWithText("Feature100.kt", substring = true).assertExists()
        }

    /** 読み終えた差分を作り直した画面では、一覧の高さがまだ決まっていない */
    @Test
    fun opensAtLine() =
        runComposeUiTest {
            val file = state.files[99]
            val line = file.content.rows[5] as DiffRow.Line
            state = state.copy(target = DiffPosition(file.file.path, DiffSide.After, line.line.newNumber))

            showDiff()

            waitForIdle()
            assertTrue(top(line.code.text.trim()) > HEADER_TOP * 2, "行がファイルの見出しに隠れている")
        }

    @Test
    fun keepsPositionWhenFileIsFolded() =
        runComposeUiTest {
            showDiff()
            val path = state.files[29].file.path
            // ファイルの途中まで進む
            val sections = state.sections(emptyList())
            list().performScrollToIndex(sections.indexOfHeader(checkNotNull(sections.findFile(path))) + 5)
            assertEquals(HEADER_TOP, top("Feature30.kt"))

            onNode(hasContentDescription("Viewed") and isToggleable() and isInHeaderOf("Feature30.kt")).performClick()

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
            tap(line)

            waitForIdle()
            val selected = onNode(isSelected() and hasText(text)).fetchSemanticsNode().boundsInRoot
            val editor = onNodeWithContentDescription("Comment").fetchSemanticsNode().boundsInRoot
            assertTrue(selected.bottom < editor.top, "$selected が $editor に隠れている")
        }

    @Test
    fun keepsDraftWhileSelectionChanges() =
        runComposeUiTest {
            showDiff()
            tap(onAllNodes(isSelectable()).onFirst())
            onNodeWithText("Add").assertIsNotEnabled()
            onNodeWithContentDescription("Comment").performTextInput("ここを直して")
            runOnIdle { perform(NoteAction.ClearSelection) }
            onNodeWithContentDescription("Comment").assertDoesNotExist()

            tap(onAllNodes(isSelectable()).onFirst())
            onNodeWithText("Add").performClick()

            assertEquals(listOf("ここを直して"), added)
            // 追加した文は、次のコメントに残さない
            tap(onAllNodes(isSelectable()).onFirst())
            onNodeWithText("ここを直して").assertDoesNotExist()
        }

    @Test
    fun keepsDraftWhenSavingFails() =
        runComposeUiTest {
            showDiff()
            failsToSave = true
            tap(onAllNodes(isSelectable()).onFirst())
            onNodeWithContentDescription("Comment").performTextInput("ここを直して")

            onNodeWithText("Add").performClick()

            waitForIdle()
            onNodeWithText("ここを直して").assertExists()
            failsToSave = false
            onNodeWithText("Add").performClick()
            waitForIdle()
            onNodeWithContentDescription("Comment").assertDoesNotExist()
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
            val editor = onNodeWithContentDescription("Comment").fetchSemanticsNode().boundsInRoot
            assertTrue(selected.bottom < editor.top, "$selected が $editor に隠れている")
        }

    @Test
    fun closesPanelWithBackAndKeepsPosition() =
        runComposeUiTest {
            showDiff()
            val path = state.files[29].file.path
            val sections = state.sections(emptyList())
            list().performScrollToIndex(sections.indexOfHeader(checkNotNull(sections.findFile(path))) + 5)
            val before = top("Feature30.kt")

            openTree()
            waitForOne(hasContentDescription("Close"))
            runOnIdle { back.backStarted(NavigationEvent()) }
            runOnIdle { back.backCompleted() }

            waitForCondition { onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isEmpty() }
            assertEquals(before, top("Feature30.kt"))
        }

    @Test
    fun slidesPanelInFromRight() =
        runComposeUiTest {
            showDiff()
            val close = hasContentDescription("Close")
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
            waitForOne(hasContentDescription("Close"))
            list().performScrollToNode(hasText("Feature200.kt", substring = true))

            onNodeWithText("Feature200.kt", substring = true).performClick()

            waitForCondition { onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isEmpty() }
            assertEquals(HEADER_TOP, top("Feature200.kt"))
        }

    @Test
    fun keepsEditorLow() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()

            // 範囲を調整するボタンをつまみに移す前は 160 dp あり、キーボードを出したときに差分が狭くなっていた
            val editor =
                onRoot().fetchSemanticsNode().boundsInRoot.height - list().fetchSemanticsNode().boundsInRoot.bottom
            assertTrue(editor <= 140f, "入力欄の高さが $editor dp ある")
        }

    @Test
    fun growsEditorWithTextAndKeepsSelectedLineVisible() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            val low = editorHeight()

            onNodeWithContentDescription("Comment").performTextInput(LONG_NOTE)
            waitForIdle()

            assertTrue(editorHeight() > low + 100f, "文に合わせて高くならない")
            onNode(isSelected()).assertIsDisplayed()
            onNodeWithText("Add").assertIsDisplayed()
        }

    @Test
    fun expandsEditorAndKeepsDraftAndPosition() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            onNodeWithContentDescription("Comment").performTextInput("ここを直して")
            waitForIdle()
            val before = onNode(isSelected()).fetchSemanticsNode().boundsInRoot

            onNodeWithContentDescription("Expand editor").performClick()
            list().assertDoesNotExist()
            onNodeWithContentDescription("Comment").assertIsFocused()
            onNodeWithContentDescription("Comment").performTextInput("。")
            // 差分が見えない間も、何について書いているかが分かる
            onNodeWithText("Feature1.kt", substring = true).assertIsDisplayed()
            onNodeWithText("val item8 = ", substring = true).assertIsDisplayed()

            // 「戻る」では、選んだ行を解除せずに、元の大きさに戻す
            runOnIdle { back.backStarted(NavigationEvent()) }
            runOnIdle { back.backCompleted() }
            waitForIdle()
            onNodeWithContentDescription("Comment").assertTextEquals("ここを直して。", includeEditableText = true)
            assertEquals(before, onNode(isSelected()).fetchSemanticsNode().boundsInRoot)
        }

    @Test
    fun dragsEditorEdge() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            val low = editorHeight()

            // 引いている途中で一覧が消えても、同じ指の動きに付いてくる
            val header = onNodeWithContentDescription("Expand editor").fetchSemanticsNode().boundsInRoot
            onRoot().performTouchInput {
                down(Offset(200f, header.center.y))
                repeat(10) { moveBy(Offset(0f, -20f)) }
                up()
            }
            waitForIdle()
            assertTrue(editorHeight() in low + 150f..low + 200f, "$low から ${editorHeight()} になった")
            onNode(isSelected()).assertIsDisplayed()

            onRoot().performTouchInput {
                down(Offset(200f, onEditorEdge()))
                repeat(20) { moveBy(Offset(0f, -40f)) }
                up()
            }
            waitForIdle()
            onNodeWithContentDescription("Collapse editor").assertIsDisplayed()

            onRoot().performTouchInput {
                down(Offset(200f, 20f))
                repeat(10) { moveBy(Offset(0f, 30f)) }
                up()
            }
            waitForIdle()
            onNodeWithContentDescription("Expand editor").assertIsDisplayed()
            onNode(isSelected()).assertIsDisplayed()
        }

    /** 長いコメントを書いている画面を `build/screens/transition-diff-note-*.png` に描く。合否は判定しない */
    @Test
    fun rendersLongNote() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            onNodeWithContentDescription("Comment").performTextInput(LONG_NOTE)
            waitForIdle()
            saveFrames("transition-diff-note", 50)
            onNodeWithContentDescription("Expand editor").performClick()
            waitForIdle()
            saveFrames("transition-diff-note-expanded", 50)
        }

    private fun ComposeUiTest.editorHeight() = onRoot().fetchSemanticsNode().boundsInRoot.height - onEditorEdge()

    /** 入力欄の上の端の、見出しの高さの中央 */
    private fun ComposeUiTest.onEditorEdge() =
        onNodeWithContentDescription("Expand editor")
            .fetchSemanticsNode()
            .boundsInRoot.center.y

    @IgnorableReturnValue
    private fun ComposeUiTest.openTree() = onNodeWithContentDescription("Files", useUnmergedTree = true).performClick()

    private fun ComposeUiTest.top(text: String) =
        onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot.top

    private fun ComposeUiTest.isInHeaderOf(text: String): SemanticsMatcher {
        val bounds = onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot
        return SemanticsMatcher("$text と同じ行") { it.boundsInRoot.center.y in bounds.top..bounds.bottom }
    }
}
