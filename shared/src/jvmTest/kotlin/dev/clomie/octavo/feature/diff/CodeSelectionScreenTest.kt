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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** コードの文字の選択が、コードだけを、書いてあるとおりに選ぶことを確かめる */
@OptIn(ExperimentalTestApi::class)
class CodeSelectionScreenTest {
    private val selection = SelectionState()
    private val copied = mutableListOf<String>()

    private var listState: DiffListState? = null

    private val state = DiffSamples.state(DiffSamples.files).copy(notes = DiffSamples.notes)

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
                        state.files
                            .first()
                            .file.path,
                    ).value
            assertTrue(offset > 0f, "横に送れていない")

            // 横に送った行でも、長押しで文字を選べる
            row.performTouchInput { longClick(Offset(150f, centerY)) }
            waitForIdle()
            onAllNodes(isRoot()).onFirst().performKeyInput {
                keyDown(Key.CtrlLeft)
                keyDown(Key.MetaLeft)
                keyDown(Key.C)
                keyUp(Key.C)
                keyUp(Key.MetaLeft)
                keyUp(Key.CtrlLeft)
            }
            waitForIdle()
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
                        state.copy(display = DisplaySettings(lineDisplay)),
                        list,
                        selection,
                        onPerform = {},
                        onOpenInBrowser = {},
                        onCopy = { copied += it },
                    )
                }
            }
        }

    private fun ComposeUiTest.selectAllAndCopy() {
        waitForIdle()
        runOnIdle { selection.selectAll() }
        waitForIdle()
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

    private fun codeLines() =
        state.files
            .filter { it.file.kind == FileKind.Source }
            .flatMap { it.content.rows }
            .filterIsInstance<DiffRow.Line>()
            .map { it.line.text }
}
