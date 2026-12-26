package dev.clomie.octavo.feature.issue

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.timeline.Activity
import dev.clomie.octavo.core.timeline.ActivityKind
import dev.clomie.octavo.core.timeline.Change
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class IssueScreenTest {
    private val todo = IssueStatus("1", "Todo", IssueStatus.Stage.Planned)
    private val done = IssueStatus("2", "Done", IssueStatus.Stage.Completed)
    private val duplicate = IssueStatus("3", "Duplicate", IssueStatus.Stage.Duplicate)
    private val issue =
        Issue(
            id = "issue",
            ref = IssueRef("toga4", "octavo", 12),
            title = "一覧を足す",
            body = post(0),
            status = todo,
            statusChoices = listOf(todo, done, duplicate),
            duplicateOf = null,
            assignees = emptyList(),
            canSetAssignees = true,
            labels = emptyList(),
            canSetLabels = false,
            parent = null,
            pulls = emptyList(),
            subIssues =
                listOf(
                    RelatedIssue("13", IssueRef("toga4", "octavo", 13), "1 件を開く", done),
                    RelatedIssue("5", IssueRef("hana-k", "sample-app", 5), "API を足す", todo),
                ),
            comments = List(20) { post(it + 1) },
        )
    private var state by mutableStateOf(IssueUiState(issue.ref, issue))
    private val performed = mutableListOf<IssueAction>()
    private val opened = mutableListOf<ItemRef>()
    private var timeline by mutableStateOf(TimelineUiState(emptyList()))

    /** 出来事の間に、コメントを日時の順に挟む */
    @Test
    fun showsTimeline() =
        runComposeUiTest {
            state = IssueUiState(issue.ref, issue.copy(subIssues = emptyList(), comments = listOf(post(1))))
            showIssue()
            timeline =
                TimelineUiState(
                    listOf(ActivityKind.Locked to -1, ActivityKind.Unlocked to 1).map { (kind, hours) ->
                        val at = Instant.parse("2026-01-01T00:00:00Z") + hours.hours
                        Activity("$kind", at, actor = null, listOf(Change(kind)))
                    },
                )

            val tops =
                listOf(ActivityKind.Unlocked.text, "本文 1", ActivityKind.Locked.text).map {
                    onNodeWithText(it).fetchSemanticsNode().positionInRoot.y
                }
            assertEquals(tops.sorted(), tops)

            onNodeWithText("コメント 1").performClick()
            onNodeWithText("本文 1").assertIsDisplayed()
            onNodeWithText(ActivityKind.Locked.text).assertDoesNotExist()
        }

    /** 新しいコメントは上に並ぶ。途中まで送っていても、送った後に先頭を見せる */
    @Test
    fun sendsCommentAndShowsIt() =
        runComposeUiTest {
            showIssue()
            onNode(hasScrollToIndexAction()).performScrollToIndex(20)

            onNodeWithText("コメント").performClick()
            onNodeWithContentDescription("コメント").performTextInput("直しました")
            onNodeWithContentDescription("送信").performClick()
            assertEquals(IssueAction.Send("直しました"), performed.last())
            state =
                state.copy(issue = issue.copy(comments = listOf(post(21)) + issue.comments), sentTo = Recipient.Whole)

            waitForOne(hasText("本文 21"))
            onNodeWithText("本文 21").assertIsDisplayed()
            assertEquals(IssueAction.DraftCleared, performed.last())
        }

    @Test
    fun changesStatus() =
        runComposeUiTest {
            showIssue()

            onNodeWithText("Todo").performClick()
            waitForOne(hasContentDescription("今の値"))
            onNodeWithText("Done").performClick()

            assertEquals(listOf<IssueAction>(IssueAction.SetStatus(done)), performed)
        }

    /** Duplicate は、元の Issue を選ぶまで送らない */
    @Test
    fun closesAsDuplicateAfterPickingOriginal() =
        runComposeUiTest {
            val original = RelatedIssue("8", IssueRef("toga4", "octavo", 8), "元の Issue", todo)
            val other = RelatedIssue("9", IssueRef("toga4", "octavo", 9), "別の Issue", done)
            state = state.copy(originalChoices = Choices(listOf(other, original), isSearching = false))
            showIssue()

            onNodeWithText("Todo").performClick()
            waitForOne(hasText("Duplicate"))
            onNodeWithText("Duplicate").performClick()
            waitForOne(hasText("元の Issue"))
            assertEquals(listOf<IssueAction>(IssueAction.FindOriginals("")), performed)
            onNodeWithContentDescription("元の Issue の題名か番号").performTextInput("元の")
            onNodeWithText("別の Issue").assertDoesNotExist()
            onNode(hasText("元の Issue")).performClick()

            assertEquals(IssueAction.SetStatus(duplicate, original), performed.last())
            onNodeWithContentDescription("元の Issue の題名か番号").assertDoesNotExist()
        }

    @Test
    fun opensOriginalOfDuplicate() =
        runComposeUiTest {
            val original = RelatedIssue("8", IssueRef("toga4", "octavo", 8), "前からある Issue", todo)
            state = state.copy(issue = issue.copy(status = duplicate, duplicateOf = original))
            showIssue()

            onNodeWithText("前からある Issue").performClick()

            assertEquals(listOf<ItemRef>(original.ref), opened)
        }

    /** 別のリポジトリの sub-issue には、リポジトリの名前を付ける */
    @Test
    fun foldsAndOpensSubIssues() =
        runComposeUiTest {
            showIssue()
            onNodeWithText("1/2").assertIsDisplayed()

            onNodeWithText("hana-k/sample-app#5").performClick()
            assertEquals(listOf<ItemRef>(IssueRef("hana-k", "sample-app", 5)), opened)

            onNodeWithText("1/2").performClick()
            onNodeWithText("1 件を開く").assertDoesNotExist()
            assertEquals(
                "閉じている",
                onNodeWithText("1/2").fetchSemanticsNode().config[SemanticsProperties.StateDescription],
            )
        }

    private fun ComposeUiTest.showIssue() =
        setContent {
            OctavoTheme {
                IssueScreen(
                    state = state,
                    timeline = timeline,
                    timelineActions =
                        TimelineActions(onRetry = {}, onOpenItem = {}, onOpenCommit = {}),
                    onRefresh = {},
                    onPerform = { performed += it },
                    onBack = {},
                    onOpenRepository = {},
                    onOpen = { opened += it },
                    onOpenInBrowser = {},
                    actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
                )
            }
        }

    private fun post(index: Int) =
        Post(
            author = Actor("hana-k", avatarUrl = null, isPerson = true),
            createdAt = Instant.parse("2026-01-01T00:00:00Z"),
            body = readMarkdown("本文 $index"),
            reactions = Reactions("post-$index", emptyList(), canReact = false),
        )
}
