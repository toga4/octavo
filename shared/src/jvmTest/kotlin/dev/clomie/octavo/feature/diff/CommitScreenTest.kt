package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import kotlin.test.Test
import kotlin.test.assertEquals

/** 見出しがあっても、差分の決まった場所へ移れることと、見出しから開く先を確かめる */
@OptIn(ExperimentalTestApi::class)
class CommitScreenTest {
    private var state by mutableStateOf(CommitSamples.state(DiffSamples.large))
    private val pages = mutableListOf<CommitPage>()
    private val copied = mutableListOf<String>()

    /** 再確認の画面から、行を指して開く */
    @Test
    fun movesToLine() =
        runComposeUiTest {
            showCommit()
            val file = state.files[99]
            val line = file.content.rows[5] as DiffRow.Line

            runOnIdle { state = state.copy(target = DiffPosition(file.file.path, DiffSide.After, line.line.newNumber)) }

            waitForIdle()
            onNodeWithText(line.code.text.trim(), substring = true).assertIsDisplayed()
            onNodeWithText("Feature100.kt", substring = true).assertIsDisplayed()
        }

    @Test
    fun opensPagesFromHeading() =
        runComposeUiTest {
            showCommit()

            onNodeWithText("長い行の見せ方を選べるようにする").performClick()
            onNodeWithText("差分の行の高さをそろえる").performClick()
            onNodeWithText("lint").performClick()
            onNodeWithText("/octavo").performClick()
            onNodeWithText("7be20d1").performClick()

            assertEquals(
                listOf(
                    CommitPage.Pull(DiffSamples.ref),
                    CommitPage.Commit("93f5a81d0e6b47be20d1"),
                    CommitPage.Checks,
                    CommitPage.Repository,
                ),
                pages,
            )
            assertEquals(listOf(CommitSamples.SHA), copied)
        }

    @Test
    fun movesToFileFromTree() =
        runComposeUiTest {
            showCommit()
            onNodeWithContentDescription("ファイル").performClick()
            waitForIdle()

            onNodeWithText("Feature10.kt", substring = true).performClick()

            waitForIdle()
            onNodeWithText("Feature10.kt", substring = true).assertIsDisplayed()
            onNodeWithText(state.title).assertDoesNotExist()
        }

    private fun ComposeUiTest.showCommit() =
        setContent {
            OctavoTheme {
                CommitScreen(
                    state,
                    onPerform = { action ->
                        when (action) {
                            is DiffAction.Show -> {
                                state = state.copy(target = action.target)
                            }

                            DiffAction.TargetShown -> {
                                state = state.copy(target = null)
                            }

                            else -> {}
                        }
                    },
                    onBack = {},
                    onOpen = { pages += it },
                    onOpenInBrowser = {},
                    onCopy = { copied += it },
                    markdownActions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) },
                )
            }
        }
}
