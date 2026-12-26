package dev.clomie.octavo.feature.code

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CodeScreenTest {
    private var state by mutableStateOf(stateOf(List(200) { "file ${it + 1}" }))
    private val opened = mutableListOf<String>()
    private val performed = mutableListOf<CodeAction>()

    /** フォルダーの URL から開いたら、その行が見えるまで送る */
    @Test
    fun showsTarget() =
        runComposeUiTest {
            state = state.copy(target = "file 150")
            show()

            waitForOne(hasText("file 150"))
            onNodeWithText("file 150").assertIsDisplayed()
            assertEquals(listOf<CodeAction>(CodeAction.TargetShown), performed)
        }

    /** 一覧の中の別の部品と同じ名前のファイルがあっても落ちない */
    @Test
    fun allowsAnyFileName() =
        runComposeUiTest {
            state = stateOf(listOf("readme", "empty")).copy(readme = Document("docs/README", emptyList()))
            show()
            onNodeWithText("readme").performClick()

            val names = listOf("cut", "none", "reading", "error")
            state = state.copy(search = FileSearch("e", names, isCut = true, error = "GitHub に接続できない"))
            waitForIdle()
            names.forEach { onNodeWithText(it).performClick() }

            assertEquals(listOf("readme") + names, opened)
        }

    private fun stateOf(names: List<String>) =
        CodeUiState("main", commit = "c0ffee", folders = mapOf("" to names.map { CodeEntry(it, CodeEntry.Kind.File) }))

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme(darkTheme = true) {
                CodeScreen(
                    state,
                    onPerform = { performed += it },
                    onRefresh = {},
                    onOpenFile = { opened += it },
                    onOpenSubmodule = {},
                    onOpenHistory = {},
                    MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                )
            }
        }
}
