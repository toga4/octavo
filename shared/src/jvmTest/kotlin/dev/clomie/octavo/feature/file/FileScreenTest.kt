package dev.clomie.octavo.feature.file

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FileScreenTest {
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), "main", "a.kt")
    private val code = SourceCode(SourceLine.readAll("a.kt", List(400) { "line ${it + 1}" }), hasDefinitions = true)
    private var state by mutableStateOf(FileUiState(place).show(OpenedFile(place, "c0ffee", isTag = false, 9, code)))
    private val performed = mutableListOf<FileAction>()
    private val copied = mutableListOf<String>()
    private val shared = mutableListOf<SharedLink>()
    private val commits = mutableListOf<String>()

    /** 行を指す URL から開いたら、その行を選んで見せる */
    @Test
    fun showsTargetLine() =
        runComposeUiTest {
            state = state.copy(selection = LineRange(300, 302), target = 300)
            show()

            waitForOne(hasText("line 300"))
            onNodeWithText("line 300").assertIsDisplayed().assertIsSelected()
            onNodeWithText("line 303").assertIsNotSelected()
            // 前の行も見える
            onNodeWithText("line 295").assertIsDisplayed()
            assertEquals(listOf<FileAction>(FileAction.TargetShown), performed)
        }

    @Test
    fun copiesSelectedLines() =
        runComposeUiTest {
            show()
            onNodeWithText("3 ").performClick()
            assertEquals(listOf<FileAction>(FileAction.SelectLine(3)), performed)

            state = state.copy(selection = LineRange(3, 4))
            onNodeWithContentDescription("Copy permalink").performClick()
            onNodeWithContentDescription("Copy lines").performClick()
            onNodeWithContentDescription("Share").performClick()

            assertEquals(
                listOf("https://github.com/toga4/octavo/blob/c0ffee/a.kt#L3-L4", "line 3\nline 4"),
                copied,
            )
            // ブラウザでは、見ているブランチのまま開く
            assertEquals(listOf("https://github.com/toga4/octavo/blob/main/a.kt#L3-L4"), shared.map { it.url })
        }

    /** 名前を押すと、定義と参照元を探す。名前でない所と、行を選んでいる間は、行を選ぶ */
    @Test
    fun findsNameUnderFinger() =
        runComposeUiTest {
            show()
            // 行の全体ではなく、コードの文字の中の位置を押す
            onNodeWithText("line 3", useUnmergedTree = true).performTouchInput { click(Offset(2f, center.y)) }
            onNodeWithText("line 3", useUnmergedTree = true).performTouchInput { click(Offset(right - 1f, center.y)) }
            state = state.copy(selection = LineRange(3))
            onNodeWithText("line 5", useUnmergedTree = true).performTouchInput { click(Offset(2f, center.y)) }

            assertEquals(
                listOf(FileAction.FindUsages("line", 3), FileAction.SelectLine(3), FileAction.SelectLine(5)),
                performed,
            )
        }

    /** 下から一覧が開いても、押した行が隠れない */
    @Test
    fun keepsTappedLineInView() =
        runComposeUiTest {
            show()
            val last = (1..400).last { onAllNodesWithText("line $it").fetchSemanticsNodes().isNotEmpty() }

            state = state.copy(name = "line", usages = Usages("line", last))

            waitForOne(hasText("Definitions"))
            onNodeWithText("line $last").assertIsDisplayed()
        }

    /** 続いた行の途中まで送っても、その行を変えたコミットが分かり、押すと差分を開ける */
    @Test
    fun keepsBlameHeadingOnTop() =
        runComposeUiTest {
            val ranges =
                listOf(
                    BlameRange(LineRange(1, 200), "C_1", "1111111aaa", age = 10),
                    BlameRange(LineRange(201, 400), "C_2", "2222222bbb", age = 1),
                )
            state = state.copy(view = FileView.Blame, blame = Blame(ranges), target = 100)
            show()

            waitForOne(hasText("line 100"))
            onNodeWithText("1111111").assertIsDisplayed().performClick()
            assertEquals(listOf("1111111aaa"), commits)

            state = state.copy(target = 300)
            waitForOne(hasText("line 300"))
            onNodeWithText("2222222").assertIsDisplayed()
            onNodeWithText("1111111").assertDoesNotExist()
        }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme(darkTheme = true) {
                FileScreen(
                    state,
                    // 見えている行は、送るのが止まってから少し後に届く。ここでは確かめない
                    onPerform = { if (it !is FileAction.ShowLines) performed += it },
                    onReload = {},
                    onBack = {},
                    onOpenRepository = {},
                    onOpenHistory = {},
                    onOpenCommit = { commits += it },
                    onOpenInBrowser = {},
                    onShare = { shared += it },
                    onCopy = { copied += it },
                    MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                )
            }
        }
}
