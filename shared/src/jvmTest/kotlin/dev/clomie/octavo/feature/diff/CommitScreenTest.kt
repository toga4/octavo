package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.feature.diff.CommitSamples.inPull
import kotlin.test.Test
import kotlin.test.assertEquals

/** 見出しがあっても、差分の決まった場所へ移れることと、見出しから開く先を確かめる */
@OptIn(ExperimentalTestApi::class)
class CommitScreenTest {
    private var state by mutableStateOf(CommitSamples.state(DiffSamples.large))
    private val pages = mutableListOf<CommitPage>()
    private val finds = mutableListOf<FindAction>()
    private val copied = mutableListOf<String>()
    private val opened = mutableListOf<String>()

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
                    CommitPage.Checks(CommitSamples.SHA),
                    CommitPage.Repository,
                ),
                pages,
            )
            assertEquals(listOf(CommitSamples.SHA), copied)
        }

    /** 比べているコミットを開ける。番号のコピーは、1 つのコミットだけに付ける */
    @Test
    fun opensComparedCommits() =
        runComposeUiTest {
            state = CommitSamples.push()
            showCommit()

            onNodeWithText("行の色を切り出す").performClick()

            assertEquals(listOf<CommitPage>(CommitPage.Commit("9ab44e1c93f5a81d0e6b")), pages)
            onNodeWithContentDescription("Copy", substring = true).assertDoesNotExist()
        }

    /** 初めの数件の後ろのコミットは、押すと出る。GitHub が返さなかった残りは、ブラウザで見る */
    @Test
    fun showsRestOfCommits() =
        runComposeUiTest {
            state = CommitSamples.comparison()
            state = state.copy(comparison = state.comparison?.copy(omittedCommits = 3))
            showCommit()
            onNodeWithText("行番号の幅を、桁の数に合わせる").assertDoesNotExist()

            onNodeWithText("Show 5 more").performClick()

            onNodeWithText("行番号の幅を、桁の数に合わせる").assertExists()
            assertEquals(emptyList(), opened)
            onNodeWithText("Show 3 more").performClick()
            assertEquals(listOf("https://github.com/toga4/octavo/compare/v0.1.335...v0.1.337"), opened)
        }

    /** PR の中では、前と後のコミットへ移れる。いちばん新しいコミットの後には移れない */
    @Test
    fun movesBetweenCommits() =
        runComposeUiTest {
            state = CommitSamples.state().inPull()
            val picked = mutableListOf<CommitRange>()
            showCommit(CommitSamples.picker(0, onPick = { picked += it }))

            onNodeWithText("4/4").assertIsDisplayed()
            onNodeWithContentDescription("Next commit").assertIsNotEnabled()
            onNodeWithContentDescription("Previous commit").performClick()

            assertEquals(listOf(CommitRange("c93f5a81d0e6b47be20d")), picked)
        }

    /** まとめて見ているコミットを押すと、その 1 つだけにする */
    @Test
    fun narrowsRange() =
        runComposeUiTest {
            state = CommitSamples.range()
            val picked = mutableListOf<CommitRange>()
            showCommit(CommitSamples.picker(0, 1, onPick = { picked += it }))

            onNodeWithText("2 commits").assertIsDisplayed()
            onNodeWithText("長い行の見せ方を設定で選べるようにする").performClick()

            assertEquals(listOf(CommitRange("c93f5a81d0e6b47be20d")), picked)
        }

    @Test
    fun movesToFileFromTree() =
        runComposeUiTest {
            showCommit()
            onNodeWithContentDescription("Files").performClick()
            waitForIdle()

            onNodeWithText("Feature10.kt", substring = true).performClick()

            waitForIdle()
            onNodeWithText("Feature10.kt", substring = true).assertIsDisplayed()
            onNodeWithText(state.title).assertDoesNotExist()
        }

    /** 探している間は、上のバーを検索欄に、右下の操作を前と次のボタンに替える */
    @Test
    fun replacesBarWhileFinding() =
        runComposeUiTest {
            showCommit()
            onNodeWithContentDescription("Find in diff").performClick()
            assertEquals(listOf<FindAction>(FindAction.Search("")), finds)

            state = state.finding("item")
            waitForIdle()
            onNodeWithContentDescription("Share").assertDoesNotExist()
            onNodeWithContentDescription("Files", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithContentDescription("Next match").performClick()
            onNodeWithContentDescription("Close search").performClick()

            assertEquals(listOf(FindAction.Move(1), FindAction.Close), finds.takeLast(2))
        }

    private fun ComposeUiTest.showCommit(picker: CommitPicker? = null) =
        setContent {
            OctavoTheme {
                val panels = rememberDiffPanelState()
                DiffLayers(panels, panel = { panels.Files(it.range, state, ::perform) }) {
                    CommitScreen(
                        state,
                        ::perform,
                        onOpen = { pages += it },
                        onOpenInBrowser = { opened += it },
                        onCopy = { copied += it },
                        onOpenFiles = { panels.open(DiffPanel.Files) },
                        markdownActions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) },
                        picker = picker,
                        frame = { shape, find, content ->
                            if (picker == null) {
                                CommitFrame(
                                    state,
                                    find,
                                    onBack = {},
                                    onOpen = { pages += it },
                                    onShare = {},
                                    onCopy = { copied += it },
                                    content,
                                )
                            } else {
                                PlainFrame(shape, find, content)
                            }
                        },
                    )
                }
            }
        }

    private fun perform(action: DiffAction) {
        when (action) {
            is DiffAction.Show -> {
                state = state.copy(target = action.target)
            }

            DiffAction.TargetShown -> {
                state = state.copy(target = null)
            }

            is DiffAction.Find -> {
                finds += action.action
            }

            else -> {}
        }
    }
}
