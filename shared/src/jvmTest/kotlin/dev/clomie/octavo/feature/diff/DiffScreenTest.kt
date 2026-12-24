package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.text.TextRange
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 一覧の位置を動かす操作を確かめる */
@OptIn(ExperimentalTestApi::class)
class DiffScreenTest {
    private var state by mutableStateOf(DiffSamples.state(DiffSamples.large))

    /** 画面の下から空ける高さ。キーボードが出て、一覧が短くなる様子を真似る */
    private var bottomInset by mutableStateOf(0.dp)
    private val added = mutableListOf<String>()
    private val moves = mutableListOf<NoteAction.MoveSelection>()
    private val copied = mutableListOf<String>()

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

            is DiffAction.SetCodeSize -> {
                state = state.copy(display = state.display.withCodeSize(action.size))
            }

            is NoteAction.MoveSelection -> {
                moves += action
                state = state.moveSelection(action.edge, action.to)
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
            tap(line)

            waitForIdle()
            val selected = onNode(isSelected() and hasText(text)).fetchSemanticsNode().boundsInRoot
            val editor = onNodeWithContentDescription("コメント").fetchSemanticsNode().boundsInRoot
            assertTrue(selected.bottom < editor.top, "$selected が $editor に隠れている")
        }

    @Test
    fun keepsDraftWhileSelectionChanges() =
        runComposeUiTest {
            showDiff()
            tap(onAllNodes(isSelectable()).onFirst())
            onNodeWithText("追加").assertIsNotEnabled()
            onNodeWithContentDescription("コメント").performTextInput("ここを直して")
            runOnIdle { perform(NoteAction.ClearSelection) }
            onNodeWithContentDescription("コメント").assertDoesNotExist()

            tap(onAllNodes(isSelectable()).onFirst())
            onNodeWithText("追加").performClick()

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

    @Test
    fun widensAndNarrowsRangeWithHandles() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            assertEquals(listOf(8), selectedItems())

            dragHandle("範囲の終わり", toItem = 11)
            assertEquals(listOf(8, 9, 10, 11), selectedItems())
            dragHandle("範囲の始まり", toItem = 6)
            assertEquals((6..11).toList(), selectedItems())
            // 縮めるときは、指の下の行より外の行を外す
            dragHandle("範囲の終わり", toItem = 8)
            assertEquals(listOf(6, 7, 8), selectedItems())
            dragHandle("範囲の始まり", toItem = 7)
            assertEquals(listOf(7, 8), selectedItems())
        }

    @Test
    fun stopsAtOneLineWhenHandleCrossesOtherEdge() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()

            dragHandle("範囲の始まり", toItem = 10)
            assertEquals(listOf(8), selectedItems())
            dragHandle("範囲の終わり", toItem = 6)
            assertEquals(listOf(8), selectedItems())
        }

    @Test
    fun stopsAtGapAndOtherFile() =
        runComposeUiTest {
            showDiff()
            tap(row(1))
            waitForIdle()

            // 差分の先頭の行の上には、省いた行がある。それを越えて、見出しの方へ引く
            val handle = onNodeWithContentDescription("範囲の始まり").fetchSemanticsNode().boundsInRoot.center
            onRoot().performTouchInput {
                down(handle)
                moveTo(Offset(handle.x, HEADER_TOP))
                up()
            }

            waitForIdle()
            assertEquals(listOf(1), selectedItems())
            assertEquals(listOf("gap-0"), moves.map { it.to })

            // 次のファイルの見出しまで引くと、このファイルの最後の行まで広がる
            moves.clear()
            val last = row(16).fetchSemanticsNode().boundsInRoot
            dragHandle("範囲の終わり", toY = last.bottom + last.height)
            assertEquals((1..16).toList(), selectedItems())
            assertEquals(
                state.files[0]
                    .content.rows
                    .last()
                    .key,
                moves.last().to,
            )
        }

    @Test
    fun grabsBothHandlesOfOneLine() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            val first = onNodeWithContentDescription("範囲の始まり").fetchSemanticsNode().boundsInRoot
            val last = onNodeWithContentDescription("範囲の終わり").fetchSemanticsNode().boundsInRoot

            assertTrue(!first.overlaps(last), "$first と $last が重なっている")
            dragHandle("範囲の終わり", toItem = 9)
            assertEquals(listOf(8, 9), selectedItems())
            runOnIdle { perform(NoteAction.ClearSelection) }
            tap(row(8))
            waitForIdle()
            dragHandle("範囲の始まり", toItem = 6)
            assertEquals(listOf(6, 7, 8), selectedItems())
        }

    @Test
    fun movesHandleByAccessibilityAction() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()

            assertTrue(performAction("範囲の終わり", "1 行下へ"))
            assertTrue(performAction("範囲の始まり", "1 行上へ"))

            waitForIdle()
            assertEquals(listOf(7, 8, 9), selectedItems())
            // 1 行になったあとは、さらに縮められない
            assertTrue(performAction("範囲の始まり", "1 行下へ"))
            assertTrue(performAction("範囲の始まり", "1 行下へ"))
            assertTrue(!performAction("範囲の始まり", "1 行下へ"))
        }

    @Test
    fun scrollsWhileHandleIsHeldAtEdge() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            tap(tallRow(3))
            waitForIdle()
            val list = list().fetchSemanticsNode().boundsInRoot
            val before = scrollOffset()

            mainClock.autoAdvance = false
            val from = onNodeWithContentDescription("範囲の終わり").fetchSemanticsNode().boundsInRoot.center
            onRoot().performTouchInput {
                down(from)
                moveTo(from + Offset(0f, SLOP))
                moveTo(Offset(from.x, list.bottom - 10f))
            }
            // 指を動かさずに 1 秒待つ
            mainClock.advanceTimeBy(1000)

            val lastItem = tallItems().last()
            assertTrue(scrollOffset() > before + 300, "一覧が送られていない: $before から ${scrollOffset()}")
            assertTrue(lastItem in 20..149, "範囲が指の下の行まで広がっていない: $lastItem")
            onRoot().performTouchInput { up() }
            mainClock.autoAdvance = true
            waitForIdle()
            // 引き終えた後は、送り続けない
            val stopped = scrollOffset()
            mainClock.advanceTimeBy(500)
            assertEquals(stopped, scrollOffset())
        }

    @Test
    fun keepsListWhileHandleMovesFirstEdge() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            // 範囲の終わりは画面の外にあり、始まりだけが見えている
            runOnIdle {
                val file = state.files.single()
                val rows = file.content.rows.filterIsInstance<DiffRow.Line>()
                perform(NoteAction.SelectLine(file.file.path, rows[59]))
                perform(NoteAction.SelectLine(file.file.path, rows[99]))
            }
            waitForIdle()
            list().performScrollToNode(hasText("val row55 = 55", substring = true))
            waitForIdle()
            val before = scrollOffset()
            val from = onNodeWithContentDescription("範囲の始まり").fetchSemanticsNode().boundsInRoot.center

            mainClock.autoAdvance = false
            onRoot().performTouchInput {
                down(from)
                moveTo(from + Offset(0f, -SLOP))
                moveTo(from + Offset(0f, -2 * SLOP))
            }
            mainClock.advanceTimeBy(300)

            assertTrue(tallItems().first() < 60, "範囲の始まりが動いていない")
            assertEquals(100, tallItems().last())
            onRoot().performTouchInput { up() }
            mainClock.autoAdvance = true
            waitForIdle()
            assertTrue(scrollOffset() in before - 200..before + 200, "一覧が動いた: $before から ${scrollOffset()}")
        }

    @Test
    fun hidesHandleUnderStickyHeader() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            tap(tallRow(3))
            waitForIdle()
            val header = HEADER_TOP + 40f
            val top = tallRow(3).fetchSemanticsNode().boundsInRoot.top
            onNodeWithContentDescription("範囲の始まり").assertExists()

            // 選んだ行の上の端が、ファイルの見出しの下に隠れるまで送る
            scrollBy(top - header + 8f)
            onNodeWithContentDescription("範囲の始まり").assertDoesNotExist()

            scrollBy(-16f)
            onNodeWithContentDescription("範囲の始まり").assertExists()
        }

    @Test
    fun passesTapOnHandleZoneToRow() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            val zone = onNodeWithContentDescription("範囲の始まり").fetchSemanticsNode().boundsInRoot.center

            // 動かさずに離すと、つまみの下の行へのタップになる
            onRoot().performTouchInput { click(zone) }

            waitForIdle()
            assertEquals(listOf(7, 8), selectedItems())
        }

    @Test
    fun ignoresPinchWhileHandleIsDragged() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            waitForIdle()
            val size = state.display.codeSize
            val handle = onNodeWithContentDescription("範囲の終わり").fetchSemanticsNode().boundsInRoot.center

            // つまみを引いているときは、2 本目の指を広げても、文字の大きさを変えない
            onRoot().performTouchInput {
                down(0, handle)
                moveTo(0, handle + Offset(0f, SLOP))
                down(1, Offset(300f, 300f))
                moveTo(1, Offset(300f, 500f))
                up(1)
                up(0)
            }
            assertEquals(size, state.display.codeSize)

            // つまみに触れていなければ、2 本指の拡大で文字の大きさが変わる
            onRoot().performTouchInput {
                down(0, Offset(300f, 300f))
                down(1, Offset(400f, 300f))
                moveTo(0, Offset(200f, 300f))
                moveTo(1, Offset(500f, 300f))
                up(1)
                up(0)
            }
            assertTrue(state.display.codeSize > size, "文字の大きさが ${state.display.codeSize}")
        }

    @Test
    fun insertsSelectedTextAtCursor() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            onNodeWithContentDescription("コメント").performTextInput("前後")
            // カーソルを「前」と「後」の間に置く
            onNodeWithContentDescription("コメント").performTextInputSelection(TextRange(1))

            longPress(row(8), WORD_X)
            insertButton("val").performClick()

            waitForIdle()
            onNodeWithContentDescription("コメント").assertTextEquals("前val後", includeEditableText = true)
            // 入れた後は選択を解除し、入力欄に焦点を戻して、カーソルを入れた文字の後ろに置く
            insertButton("val").assertDoesNotExist()
            onNodeWithContentDescription("コメント").assertIsFocused()
            onNodeWithContentDescription("コメント").performTextInput("X")
            onNodeWithContentDescription("コメント").assertTextEquals("前valX後", includeEditableText = true)
        }

    @Test
    fun insertsSeveralSelectedLines() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            val start = row(8).fetchSemanticsNode().boundsInRoot
            val end = row(10).fetchSemanticsNode().boundsInRoot

            // 長押しで始めた選択を、そのまま 2 行下まで引く
            onRoot().performTouchInput {
                down(Offset(WORD_X, start.center.y))
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                moveTo(Offset(WORD_X + 40f, end.center.y))
                up()
            }
            waitForIdle()
            onNode(hasClickAction() and hasText("val item8", substring = true) and hasText("…", substring = true))
                .performClick()

            waitForIdle()
            val inserted =
                onNodeWithContentDescription("コメント")
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.EditableText]
                    .text
                    .lines()
            assertEquals(3, inserted.size)
            assertTrue(inserted[0].startsWith("val item8 = "), inserted[0])
            assertEquals("        val item9 = repository.load(id = 1, name = \"項目 9\") // 9 行目", inserted[1])
            assertTrue(inserted[2].startsWith("        val item10"), inserted[2])
        }

    @Test
    fun onlyClearsTextSelectionOnTap() =
        runComposeUiTest {
            showDiff()
            longPress(row(8), WORD_X)
            waitForIdle()
            assertNull(state.selection)

            // 文字を選んでいる間のタップは、選択の解除だけをする
            tap(row(12))
            assertNull(state.selection)
            onNodeWithContentDescription("コメント").assertDoesNotExist()

            // 解除したあとのタップは、行を選ぶ
            tap(row(12))
            assertEquals(listOf(12), selectedItems())
        }

    @Test
    fun copiesSelectedTextAsWritten() =
        runComposeUiTest {
            showDiff()
            longPress(row(8), WORD_X)
            waitForIdle()

            copySelection()

            assertEquals(listOf("val"), copied.distinct())
        }

    @Test
    fun keepsTextSelectionWhenScrolledAway() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            longPress(tallRow(3), WORD_X)
            waitForIdle()

            // 選んだ行が画面から出ても、選択を残してコピーできる
            list().performScrollToIndex(120)
            waitForIdle()
            copySelection()

            assertEquals(listOf("val"), copied.distinct())
        }

    @Test
    fun survivesRebuildingRowsWhileSelectingText() =
        runComposeUiTest {
            state = DiffSamples.state(DiffSamples.tall)
            showDiff()
            longPress(tallRow(3), WORD_X)
            waitForIdle()

            onNodeWithContentDescription("折り返して表示中").performClick()
            waitForIdle()
            runOnIdle { state = state.copy(display = state.display.withCodeSize(14)) }
            waitForIdle()
            // 差分を読み直して、行を作り直す
            runOnIdle { state = DiffSamples.state(DiffSamples.tall) }
            waitForIdle()

            // 作り直したあとも、選び直して、コピーできる
            copied.clear()
            longPress(tallRow(5), WORD_X)
            waitForIdle()
            copySelection()
            assertEquals(listOf("val"), copied.distinct())
        }

    private fun ComposeUiTest.copySelection() {
        // 選ぶと、メニューを別のウィンドウに出すため、根が複数ある。画面の根は、その先頭
        onAllNodes(isRoot()).onFirst().performKeyInput {
            // コピーのキーは、OS によって Ctrl + C か Command + C になる
            keyDown(Key.CtrlLeft)
            keyDown(Key.MetaLeft)
            keyDown(Key.C)
            keyUp(Key.C)
            keyUp(Key.MetaLeft)
            keyUp(Key.CtrlLeft)
        }
        waitForIdle()
    }

    private fun ComposeUiTest.insertButton(preview: String) = onNode(hasClickAction() and hasText(preview))

    /** 長押しで、行の [x] の位置の単語を選ぶ */
    private fun longPress(
        node: SemanticsNodeInteraction,
        x: Float,
    ) {
        val _ = node.performTouchInput { longClick(Offset(x, center.y)) }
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

    /**
     * スマートフォンの操作に合わせて、タッチで押す。
     *
     * 前のタップから間を空ける。同じ所を素早く 2 回押すと、ダブルタップとして単語を選ぶ。
     */
    private fun ComposeUiTest.tap(node: SemanticsNodeInteraction) {
        val _ = node.performTouchInput { click() }
        mainClock.advanceTimeBy(TAP_INTERVAL)
    }

    private fun ComposeUiTest.performAction(
        description: String,
        label: String,
    ): Boolean {
        val node = onNodeWithContentDescription(description).fetchSemanticsNode()
        val actions = node.config[SemanticsActions.CustomActions]
        return runOnIdle { actions.first { it.label == label }.action() }
    }

    /** 最初のファイルの、[item] 番目の項目の行。その文字は「val item<番号> = ...」で、ほかのファイルと見分けるために id を含む */
    private fun ComposeUiTest.row(item: Int) =
        onAllNodes(isSelectable() and hasText("val item$item = repository.load(id = 1,", substring = true)).onFirst()

    private fun ComposeUiTest.tallRow(number: Int) =
        onNode(isSelectable() and hasText("val row$number = $number", substring = true))

    private fun tallItems(): List<Int> {
        val selection = checkNotNull(state.selection)
        val file = checkNotNull(state.find(selection.path))
        return checkNotNull(file.content.indicesOf(selection)).map {
            (file.content.rows[it] as DiffRow.Line).line.newNumber!!
        }
    }

    private fun ComposeUiTest.scrollOffset() =
        list().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun ComposeUiTest.scrollBy(dy: Float) {
        val action = list().fetchSemanticsNode().config[SemanticsActions.ScrollBy].action
        runOnIdle { action?.invoke(0f, dy) }
        waitForIdle()
    }

    /** 選んだ行の項目の番号 */
    private fun selectedItems(): List<Int> {
        val selection = checkNotNull(state.selection)
        val file = checkNotNull(state.find(selection.path))
        return checkNotNull(file.content.indicesOf(selection)).map {
            Regex("""val item(\d+) """).find((file.content.rows[it] as DiffRow.Line).text)!!.groupValues[1].toInt()
        }
    }

    /** つまみ [description] を、[toItem] 番目の項目の行の真ん中まで引く */
    private fun ComposeUiTest.dragHandle(
        description: String,
        toItem: Int,
    ) = dragHandle(
        description,
        row(toItem)
            .fetchSemanticsNode()
            .boundsInRoot.center.y,
    )

    private fun ComposeUiTest.dragHandle(
        description: String,
        toY: Float,
    ) {
        val from = onNodeWithContentDescription(description).fetchSemanticsNode().boundsInRoot.center
        onRoot().performTouchInput {
            down(from)
            // タップではなく引く操作になるように、いったん指の動きが touch slop を超える所まで動かす
            moveTo(from + Offset(0f, if (toY > from.y) SLOP else -SLOP))
            moveTo(Offset(from.x, toY))
            up()
        }
        waitForIdle()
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
                    onCopy = { copied += it },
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

        /** 「val item8 = ...」の行の「val」の中 (px) */
        const val WORD_X = 100f

        /** ダブルタップの間隔 (ms) より長い */
        const val TAP_INTERVAL = 1000L

        /** touch slop より長い距離 */
        const val SLOP = 40f
    }
}
