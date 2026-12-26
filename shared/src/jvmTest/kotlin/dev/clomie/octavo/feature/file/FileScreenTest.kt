package dev.clomie.octavo.feature.file

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FileScreenTest {
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), "main", "a.txt")
    private val code = SourceCode(SourceLine.readAll("a.txt", List(400) { "line ${it + 1}" }))
    private var state by mutableStateOf(FileUiState(place).show(OpenedFile(place, "c0ffee", isTag = false, 9, code)))
    private val performed = mutableListOf<FileAction>()
    private val copied = mutableListOf<String>()
    private val opened = mutableListOf<String>()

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
            onNodeWithText("line 3").performClick()
            assertEquals(listOf<FileAction>(FileAction.SelectLine(3)), performed)

            state = state.copy(selection = LineRange(3, 4))
            onNodeWithContentDescription("この行の URL をコピーする").performClick()
            onNodeWithContentDescription("この行のコードをコピーする").performClick()
            onNodeWithContentDescription("ブラウザで開く").performClick()

            assertEquals(
                listOf("https://github.com/toga4/octavo/blob/c0ffee/a.txt#L3-L4", "line 3\nline 4"),
                copied,
            )
            // ブラウザでは、見ているブランチのまま開く
            assertEquals(listOf("https://github.com/toga4/octavo/blob/main/a.txt#L3-L4"), opened)
        }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme(darkTheme = true) {
                FileScreen(
                    state,
                    onPerform = { performed += it },
                    onReload = {},
                    onBack = {},
                    onOpenRepository = {},
                    onOpenHistory = {},
                    onOpenInBrowser = { opened += it },
                    onCopy = { copied += it },
                    MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                )
            }
        }
}
