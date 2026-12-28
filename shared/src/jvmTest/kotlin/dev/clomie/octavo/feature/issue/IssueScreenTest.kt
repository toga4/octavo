package dev.clomie.octavo.feature.issue

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.Activity
import dev.clomie.octavo.core.timeline.ActivityKind
import dev.clomie.octavo.core.timeline.Change
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineEntry
import dev.clomie.octavo.isVerticalList
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class IssueScreenTest {
    private val at = Instant.parse("2026-01-01T00:00:00Z")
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
            attributes = Attributes(canSetAssignees = true),
            parent = null,
            pulls = emptyList(),
            subIssues =
                listOf(
                    RelatedIssue("13", IssueRef("toga4", "octavo", 13), "1 件を開く", done),
                    RelatedIssue("5", IssueRef("hana-k", "sample-app", 5), "API を足す", todo),
                ),
        )
    private val comments = List(20) { post(it + 1) }
    private var state by mutableStateOf(
        IssueUiState(issue.ref, issue, timelineOf(comments.map { TimelineEntry.Said(it) })),
    )
    private val performed = mutableListOf<IssueAction>()
    private val opened = mutableListOf<ItemRef>()
    private val arranged = mutableListOf<ActivityOrder>()
    private lateinit var linked: AnchorState

    /** 開いた後に、リンクから頼まれたもの */
    private var requested by mutableStateOf<ItemAnchor?>(null)

    /** 出来事とコメントを、渡した順に並べる */
    @Test
    fun showsTimeline() =
        runComposeUiTest {
            val (locked, unlocked) =
                listOf(ActivityKind.Locked, ActivityKind.Unlocked).map {
                    TimelineEntry.Happened(Activity("$it", at, actor = null, listOf(Change(it))))
                }
            val timeline = timelineOf(listOf(unlocked, TimelineEntry.Said(post(1)), locked))
            state = IssueUiState(issue.ref, issue.copy(subIssues = emptyList()), timeline)
            showIssue()

            val tops =
                listOf(ActivityKind.Unlocked.text, "本文 1", ActivityKind.Locked.text).map {
                    onNodeWithText(it).fetchSemanticsNode().positionInRoot.y
                }
            assertEquals(tops.sorted(), tops)

            onNodeWithText("Comments 1").performClick()
            onNodeWithText("本文 1").assertIsDisplayed()
            onNodeWithText(ActivityKind.Locked.text).assertDoesNotExist()
        }

    /** 新しいコメントは上に並ぶ。途中まで送っていても、送った後に先頭を見せる */
    @Test
    fun sendsCommentAndShowsIt() =
        runComposeUiTest {
            showIssue()
            onNode(isVerticalList()).performScrollToIndex(20)

            onNodeWithText("Add a comment").performClick()
            onNodeWithContentDescription("Comment").performTextInput("直しました")
            onNodeWithContentDescription("Send").performClick()
            assertEquals(IssueAction.Send("直しました"), performed.last())
            val sent = timelineOf((listOf(post(21)) + comments).map { TimelineEntry.Said(it) })
            state = state.copy(timeline = sent, sentTo = Recipient.Whole)

            waitForOne(hasText("本文 21"))
            onNodeWithText("本文 21").assertIsDisplayed()
            assertEquals(IssueAction.DraftCleared, performed.last())
        }

    /** 古い順では、続きを読んで件数が増えただけでは動かず、送ったコメントが加わると最後を見せる */
    @Test
    fun sendsCommentAndShowsItAtEnd() =
        runComposeUiTest {
            val oldest = IssueTimeline(ActivityOrder.OldestFirst)
            // 送ると残りをすべて読むため、一覧が 1 度に長くなる
            val said = List(60) { TimelineEntry.Said(post(it + 1)) }
            state = state.copy(timeline = oldest.copy(list = PagedList(said.take(10), nextPage = 2), totalCount = 20))
            showIssue()
            onNode(isVerticalList()).performScrollToIndex(5)

            onNodeWithText("Add a comment").performClick()
            onNodeWithContentDescription("Comment").performTextInput("直しました")
            onNodeWithContentDescription("Send").performClick()
            state = state.copy(timeline = oldest.copy(list = PagedList(said.take(12), nextPage = 3)))
            waitForIdle()
            onNodeWithText("本文 12").assertDoesNotExist()
            val sent = said + TimelineEntry.Said(post(61))
            state = state.copy(timeline = oldest.copy(list = PagedList(sent, nextPage = null)))

            waitForOne(hasText("本文 61"))
            onNodeWithText("本文 61").assertIsDisplayed()
        }

    /** 一覧の最後が画面に入ると、続きを読む。並び順は、押すたびに逆にする */
    @Test
    fun readsMoreAndArranges() =
        runComposeUiTest {
            state = state.copy(timeline = state.timeline.copy(list = state.timeline.list?.copy(nextPage = 2)))
            showIssue()
            assertEquals(emptyList(), performed)

            onNode(isVerticalList()).performScrollToIndex(22)
            waitForIdle()
            assertEquals(listOf<IssueAction>(IssueAction.ReadMore), performed)

            onNodeWithText("Newest").performClick()
            assertEquals(listOf(ActivityOrder.OldestFirst), arranged)
        }

    @Test
    fun changesStatus() =
        runComposeUiTest {
            showIssue()

            onNodeWithText("Todo").performClick()
            waitForOne(hasContentDescription("Selected"))
            onNodeWithText("Done").performClick()

            assertEquals(listOf<IssueAction>(IssueAction.SetStatus(done)), performed)
        }

    /** Duplicate は、元の Issue を選ぶまで送らない */
    @Test
    fun closesAsDuplicateAfterPickingOriginal() =
        runComposeUiTest {
            val original = RelatedIssue("8", IssueRef("toga4", "octavo", 8), "元の Issue", todo)
            val other = RelatedIssue("9", IssueRef("toga4", "octavo", 9), "別の Issue", done)
            state = state.copy(issueChoices = Choices(listOf(other, original), isSearching = false))
            showIssue()

            onNodeWithText("Todo").performClick()
            waitForOne(hasText("Duplicate"))
            onNodeWithText("Duplicate").performClick()
            waitForOne(hasText("元の Issue"))
            assertEquals(listOf<IssueAction>(IssueAction.FindIssues("")), performed)
            onNodeWithContentDescription("Find by title or number").performTextInput("元の")
            onNodeWithText("別の Issue").assertDoesNotExist()
            onNode(hasText("元の Issue")).performClick()

            assertEquals(IssueAction.SetStatus(duplicate, original), performed.last())
            onNodeWithContentDescription("Find by title or number").assertDoesNotExist()
        }

    /** 移す先を選んだだけでは送らず、もう一度押してから送る。閉じて開き直すと、選ぶ所から始める */
    @Test
    fun transfersAfterConfirming() =
        runComposeUiTest {
            val target = TransferTarget("sample-api-id", RepositoryRef("toga4", "sample-api"))
            state =
                state.copy(
                    issue = issue.copy(canTransfer = true),
                    targetChoices = Choices(listOf(target), isSearching = false),
                )
            showIssue()

            repeat(2) {
                onNodeWithContentDescription("More").performClick()
                onNodeWithText("Transfer issue").performClick()
                onNodeWithText("toga4/sample-api").performClick()
                assertEquals(it, performed.count { action -> action is IssueAction.Transfer })
                onNodeWithText("Transfer to toga4/sample-api").performClick()
                assertEquals(IssueAction.Transfer(target), performed.last())
            }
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
                "Collapsed",
                onNodeWithText("1/2").fetchSemanticsNode().config[SemanticsProperties.StateDescription],
            )
        }

    /** リンクが指すコメントを、見つかるまで続きを読んで探す。探している間は、本文も見せない */
    @Test
    fun readsUntilLinkedComment() =
        runComposeUiTest {
            val said = List(40) { TimelineEntry.Said(post(it + 1)) }
            state = state.copy(timeline = IssueTimeline(list = PagedList(said.take(20), nextPage = 2)))
            showIssue(ItemAnchor("issuecomment-30"))
            waitForIdle()
            assertEquals(listOf<IssueAction>(IssueAction.ReadMore), performed)
            assertTrue(onAllNodesWithText("一覧を足す").fetchSemanticsNodes().isNotEmpty())
            onNodeWithText("本文 0").assertDoesNotExist()

            state = state.copy(timeline = timelineOf(said))
            waitForIdle()
            onNodeWithText("本文 30").assertIsDisplayed()
            onNodeWithText("本文 1").assertDoesNotExist()

            // 利用者が送った後で読み直しても、もう一度は送らない
            onNode(isVerticalList()).performScrollToIndex(0)
            state = state.copy(timeline = timelineOf(said + TimelineEntry.Said(post(41))))
            waitForIdle()
            onNodeWithText("本文 0").assertIsDisplayed()
        }

    /** 消えたコメントを指していれば、最後まで読んだ後に、先頭から見せる */
    @Test
    fun showsTopWithoutLinkedComment() =
        runComposeUiTest {
            showIssue(ItemAnchor("issuecomment-99"))
            waitForIdle()

            onNodeWithText("本文 0").assertIsDisplayed()
            assertEquals(emptyList(), performed)
        }

    /** 出来事の番号は、一覧の ID と違うため、引いてから探す。コメントだけに絞り込んでいたら、やめる */
    @Test
    fun showsLinkedEvent() =
        runComposeUiTest {
            val locked =
                TimelineEntry.Happened(Activity("locked", at, actor = null, listOf(Change(ActivityKind.Locked))))
            state = state.copy(timeline = timelineOf(comments.map { TimelineEntry.Said(it) } + locked))
            showIssue()
            onNodeWithText("Comments 20").performClick()
            requested = ItemAnchor("event-9")
            waitForIdle()
            onNodeWithText("本文 0").assertDoesNotExist()

            runOnIdle { linked.resolve("locked") }
            waitForIdle()
            onNodeWithText(ActivityKind.Locked.text).assertIsDisplayed()
        }

    /** 続きを読めなければ、探すのをやめる。やり直して読んでも、見せている本文を隠さない */
    @Test
    fun stopsSeekingWhenReadingMoreFails() =
        runComposeUiTest {
            val list = PagedList<TimelineEntry<Post>>(comments.map { TimelineEntry.Said(it) }, nextPage = 2)
            state = state.copy(timeline = IssueTimeline(list = list.copy(moreError = "読めない")))
            showIssue(ItemAnchor("issuecomment-30"))
            waitForIdle()
            onNodeWithText("本文 0").assertIsDisplayed()

            state = state.copy(timeline = IssueTimeline(list = list))
            waitForIdle()
            onNodeWithText("本文 0").assertIsDisplayed()
            assertEquals(emptyList(), performed)
        }

    /** 読めなかったときは、読めた所を先頭から見せる。やり直して読めたら、指すものを見せる */
    @Test
    fun retriesLinkedComment() =
        runComposeUiTest {
            state = state.copy(timeline = IssueTimeline(), progress = Progress(error = "読めない"))
            showIssue(ItemAnchor("issuecomment-20"))
            waitForIdle()
            onNodeWithText("本文 0").assertIsDisplayed()

            state = state.copy(timeline = timelineOf(comments.map { TimelineEntry.Said(it) }), progress = Progress())
            waitForIdle()
            onNodeWithText("本文 20").assertIsDisplayed()
        }

    private fun ComposeUiTest.showIssue(anchor: ItemAnchor? = null) =
        setContent {
            linked = rememberAnchorState(anchor, requested) { requested = null }
            OctavoTheme {
                IssueScreen(
                    state = state,
                    timelineActions =
                        TimelineActions(
                            onRetry = {},
                            onArrange = { arranged += it },
                            onOpenItem = {},
                            onOpenLabel = {},
                            onOpenCode = {},
                        ),
                    onRefresh = {},
                    onPerform = { performed += it },
                    onBack = {},
                    onOpenRepository = {},
                    onOpen = { opened += it },
                    onOpenArtifact = {},
                    onShare = {},
                    actions =
                        markdownActions(),
                    anchor = linked,
                )
            }
        }

    /** 本文とコメントを、画面に無いものも含めて探す。まだ読んでいないコメントがあれば、数に「+」を付ける */
    @Test
    fun findsInComments() =
        runComposeUiTest {
            val entries = comments.map { TimelineEntry.Said(it) }
            state = IssueUiState(issue.ref, issue, IssueTimeline(list = PagedList(entries, nextPage = 2)))
            showIssue()
            onNodeWithContentDescription("Find in issue").performClick()
            waitForIdle()
            onNode(hasSetTextAction()).performTextInput("本文 1")
            waitForIdle()
            onNodeWithText("1/11+").assertIsDisplayed()
            onNodeWithText("Add a comment").assertDoesNotExist()

            onNodeWithContentDescription("Previous match").performClick()
            waitForIdle()
            onNodeWithText("本文 19").assertIsDisplayed()

            onNodeWithContentDescription("Close search").performClick()
            waitForIdle()
            onNodeWithText("Add a comment").assertIsDisplayed()
        }

    /** コメントを書いている間は検索を隠し、書き終えたら同じ所から探し続ける */
    @Test
    fun hidesFindingWhileWriting() =
        runComposeUiTest {
            showIssue()
            onNodeWithContentDescription("Find in issue").performClick()
            waitForIdle()
            onNode(hasSetTextAction()).performTextInput("本文 3")
            waitForIdle()

            runOnIdle {
                state =
                    state.copy(
                        opened =
                            OpenedSource(
                                EditableBody(EditableBody.Kind.Comment, "post-3"),
                                SourceText(null, "本文 3"),
                            ),
                    )
            }
            waitForIdle()
            onNodeWithContentDescription("Next match").assertDoesNotExist()
            onNodeWithContentDescription("Close search").assertDoesNotExist()
        }

    /** 最後まで読んだ、新しい順の一覧 */
    private fun timelineOf(entries: List<TimelineEntry<Post>>) =
        IssueTimeline(list = PagedList(entries, nextPage = null))

    private fun post(index: Int) =
        Post(
            author = Actor("hana-k", avatarUrl = null, isPerson = true),
            createdAt = at,
            body = readMarkdown("本文 $index"),
            reactions = Reactions("post-$index", emptyList(), canReact = false),
            anchor = "issuecomment-$index",
        )
}
