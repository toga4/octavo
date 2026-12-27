package dev.clomie.octavo.feature.issues

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 新しい Issue の入力欄を、状態を持つ偽の ViewModel とつないで動かす */
@OptIn(ExperimentalTestApi::class)
class NewIssueTest {
    private var newIssue by mutableStateOf(NewIssueUiState(IssueDraft(OCTAVO)))
    private var isWriting by mutableStateOf(false)
    private val performed = mutableListOf<NewIssueAction>()
    private val opened = mutableListOf<IssueRef>()

    /** 雛形を読む前に題名を書き始めても、焦点と書いた題名が残る */
    @Test
    fun fillsTemplateWhileWritingTitle() =
        runComposeUiTest {
            showIssues()
            open()
            onTitle().assertIsFocused()
            onTitle().performTextInput("色が")

            newIssue = newIssue.show(listOf(BUG, WISH, IssueTemplate.Blank))
            waitForIdle()
            assertEquals("色が" to BUG.body, texts())
            onTitle().assertIsFocused()
            onTitle().performTextInput("遅れる")
            onNodeWithText(WISH.name).performClick()

            waitForIdle()
            assertEquals("色が遅れる" to WISH.body, texts())
        }

    @Test
    fun createsOnlyWithTitle() =
        runComposeUiTest {
            newIssue = newIssue.show(listOf(IssueTemplate.Blank))
            showIssues()
            open()
            // 選べる雛形が無ければ、「白紙」だけを並べない
            onNodeWithText("Blank issue").assertDoesNotExist()
            onCreate().assertIsNotEnabled()

            onTitle().performTextInput("色が遅れる")
            onCreate().assertIsEnabled()
            onCreate().performClick()
            assertEquals(NewIssueAction.Create("色が遅れる", ""), performed.last())
            newIssue = newIssue.finish(IssueRef("toga4", "octavo", 12))
            waitForIdle()

            assertEquals(listOf(IssueRef("toga4", "octavo", 12)), opened)
            assertContains(performed, NewIssueAction.Opened)
            onTitle().assertDoesNotExist()
        }

    /** 送っている間に閉じても、作り終えたら開く。次に書き始めたときに、前の Issue を開かない */
    @Test
    fun opensCreatedIssueAfterClosing() =
        runComposeUiTest {
            newIssue = newIssue.show(listOf(IssueTemplate.Blank))
            showIssues()
            open()
            onTitle().performTextInput("色が遅れる")
            onCreate().performClick()
            onNodeWithContentDescription("Close").performClick()

            newIssue = newIssue.finish(IssueRef("toga4", "octavo", 12))
            waitForIdle()
            assertEquals(listOf(IssueRef("toga4", "octavo", 12)), opened)
            open()

            onTitle().assertIsDisplayed()
            assertEquals(1, opened.size)
        }

    @Test
    fun picksRepository() =
        runComposeUiTest {
            newIssue =
                NewIssueUiState(
                    repositoryChoices = Choices(listOf(OCTAVO, WEB).map(::RepositoryChoice), isSearching = false),
                )
            showIssues()
            open()

            onNodeWithText("Find a repository").performClick()
            waitForOne(hasText("nagi/web"))
            onNodeWithText("nagi/web").performClick()
            waitForIdle()

            assertEquals(
                listOf(NewIssueAction.PickRepository(WEB)),
                performed.filterIsInstance<NewIssueAction.PickRepository>(),
            )
            onNodeWithText("toga4/octavo").assertDoesNotExist()
            onNodeWithText("nagi/web").assertIsDisplayed()
        }

    /** 欄を元の大きさに戻すと、一覧が見える。閉じても書いた文は残る */
    @Test
    fun keepsTextAfterClosing() =
        runComposeUiTest {
            showIssues()
            open()
            onTitle().performTextInput("色が遅れる")
            onNodeWithText("Assigned", substring = true).assertDoesNotExist()
            onNodeWithContentDescription("Collapse editor").performClick()
            waitForOne(hasText("Assigned", substring = true))
            onNodeWithContentDescription("Close").performClick()
            onTitle().assertDoesNotExist()

            open()

            assertEquals("色が遅れる" to "", texts())
        }

    private fun ComposeUiTest.open() {
        onNodeWithContentDescription("New issue").performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.onTitle() = onNodeWithContentDescription("Title")

    private fun ComposeUiTest.onCreate() = onNodeWithContentDescription("Create issue")

    /** 題名と本文の欄にある文 */
    private fun ComposeUiTest.texts(): Pair<String, String> {
        fun text(label: String) =
            onNodeWithContentDescription(label)
                .fetchSemanticsNode()
                .config[SemanticsProperties.EditableText]
                .text
        return text("Title") to text("Description")
    }

    private fun perform(action: NewIssueAction) {
        performed += action
        when (action) {
            is NewIssueAction.Write -> {
                newIssue = newIssue.write(action.title, action.body)
            }

            is NewIssueAction.PickTemplate -> {
                newIssue = newIssue.pick(action.template)
            }

            is NewIssueAction.PickRepository -> {
                newIssue = newIssue.pick(action.repository)
            }

            NewIssueAction.Opened -> {
                newIssue = newIssue.copy(created = null)
            }

            else -> {}
        }
    }

    private fun ComposeUiTest.showIssues() =
        setContent {
            OctavoTheme {
                IssuesScreen(
                    state = IssuesUiState(IssueLists(emptyList(), emptyList())),
                    newIssue = newIssue,
                    isWriting = isWriting,
                    onRefresh = {},
                    onChangeFilter = {},
                    onPerformNewIssue = ::perform,
                    onWrite = { isWriting = it },
                    onOpenIssue = { opened += it },
                    home = HomeActions(onSearch = {}, onOpenSettings = {}),
                )
            }
        }
}
