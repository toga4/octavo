package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.markdownActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** コードの文字の選択が、コードだけを、書いてあるとおりに選ぶことを確かめる */
@OptIn(ExperimentalTestApi::class)
class CodeSelectionScreenTest : DiffScreenFixture() {
    private val selection = SelectionState()

    private var listState: DiffListState? = null

    private val samples = DiffSamples.state(DiffSamples.files).copy(notes = DiffSamples.notes)

    @Test
    fun copiesOnlyCodeAsWritten() =
        runComposeUiTest {
            showList(LineDisplay.Wrap)

            selectAllAndCopy()

            // 行番号・見出し・省いた行・コメントの吹き出しは含まず、タブと空の行も、元のとおりに戻る
            assertEquals(codeLines().joinToString("\n"), copied.distinct().single())
        }

    @Test
    fun copiesCodeAsWrittenWhenLinesScrollSideways() =
        runComposeUiTest {
            showList(LineDisplay.Scroll)

            selectAllAndCopy()

            assertEquals(codeLines().joinToString("\n"), copied.distinct().single())
        }

    @Test
    fun selectsTextAfterScrollingSideways() =
        runComposeUiTest {
            showList(LineDisplay.Scroll)
            val row = onAllNodes(isSelectable() and hasText("hanging", substring = true)).onFirst()

            row.performTouchInput { swipeLeft(startX = 300f, endX = 240f) }
            waitForIdle()
            val offset =
                checkNotNull(listState)
                    .offsetOf(
                        samples.files
                            .first()
                            .file.path,
                    ).value
            assertTrue(offset > 0f, "横に送れていない")

            // 横に送った行でも、長押しで文字を選べる
            row.performTouchInput { longClick(Offset(150f, centerY)) }
            waitForIdle()
            copySelection()
            assertTrue(copied.isNotEmpty() && copied.all { it in row.sourceLine() }, "$copied")
        }

    private fun SemanticsNodeInteraction.sourceLine() =
        fetchSemanticsNode().config[SemanticsProperties.Text].last().text

    /** 差分の画面と同じ高さだと、見えていない行を作らないため、全部の行が並ぶ高さにする */
    private fun ComposeUiTest.showList(lineDisplay: LineDisplay) =
        setContent {
            OctavoTheme {
                Box(Modifier.requiredSize(412.dp, 3000.dp)) {
                    val list = rememberDiffListState(lineDisplay)
                    listState = list
                    FileList(
                        samples.copy(display = DisplaySettings(lineDisplay)),
                        talks = emptyList(),
                        writingTo = null,
                        list,
                        selection,
                        onPerform = {},
                        onOpenInBrowser = {},
                        onCopy = { copied += it },
                        onFindReferences = {},
                        markdownActions(),
                        talkSlot = { _, _, _ -> },
                    )
                }
            }
        }

    private fun ComposeUiTest.selectAllAndCopy() {
        waitForIdle()
        runOnIdle { selection.selectAll() }
        waitForIdle()
        copySelection()
    }

    private fun codeLines() =
        samples.files
            .filter { it.file.kind == FileKind.Source }
            .flatMap { it.content.rows }
            .filterIsInstance<DiffRow.Line>()
            .map { it.line.text }

    @Test
    fun insertsSelectedTextAtCursor() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            onNodeWithContentDescription("Comment").performTextInput("前後")
            // カーソルを「前」と「後」の間に置く
            onNodeWithContentDescription("Comment").performTextInputSelection(TextRange(1))

            longPress(row(8), WORD_X)
            insertButton("val").performClick()

            waitForIdle()
            onNodeWithContentDescription("Comment").assertTextEquals("前val後", includeEditableText = true)
            // 入れた後は選択を解除し、入力欄に焦点を戻して、カーソルを入れた文字の後ろに置く
            insertButton("val").assertDoesNotExist()
            onNodeWithContentDescription("Comment").assertIsFocused()
            onNodeWithContentDescription("Comment").performTextInput("X")
            onNodeWithContentDescription("Comment").assertTextEquals("前valX後", includeEditableText = true)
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
                onNodeWithContentDescription("Comment")
                    .fetchSemanticsNode()
                    .config[SemanticsProperties.EditableText]
                    .text
                    .lines()
            assertEquals(3, inserted.size)
            assertTrue(inserted[0].startsWith("val item8 = "), inserted[0])
            assertEquals("        val item9 = repository.load(id = 1, name = \"項目 9\") // 9 行目", inserted[1])
            assertTrue(inserted[2].startsWith("        val item10"), inserted[2])
        }

    /** 欄を広げると、文字を選んだ差分が隠れる。選択も解除し、見えない文字を欄に入れるボタンを残さない */
    @Test
    fun clearsTextSelectionWhenEditorIsExpanded() =
        runComposeUiTest {
            showDiff()
            tap(row(8))
            longPress(row(8), WORD_X)
            waitForIdle()
            insertButton("val").assertExists()

            onNodeWithContentDescription("Expand editor").performClick()
            waitForIdle()

            insertButton("val").assertDoesNotExist()
            onNodeWithContentDescription("Collapse editor").performClick()
            waitForIdle()
            insertButton("val").assertDoesNotExist()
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
            onNodeWithContentDescription("Comment").assertDoesNotExist()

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

            onNodeWithContentDescription("Scroll long lines").performClick()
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

    private companion object {
        /** 「val item8 = ...」の行の「val」の中 (px) */
        const val WORD_X = 100f
    }
}
