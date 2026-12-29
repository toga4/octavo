package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkPlace
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.Activity
import dev.clomie.octavo.core.timeline.ActivityKind
import dev.clomie.octavo.core.timeline.Change
import dev.clomie.octavo.core.timeline.RelatedCode
import dev.clomie.octavo.core.timeline.RelatedCommit
import dev.clomie.octavo.core.timeline.RelatedItem
import dev.clomie.octavo.core.timeline.RelatedPush
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.isVerticalList
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.saveFrames
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class PullTalksTest {
    private val ref = PullRequestRef("toga4", "octavo", 42)
    private var state by mutableStateOf(TalkUiState(ref, List(20, ::talk)))
    private val performed = mutableListOf<TalkAction>()
    private val opened = mutableListOf<DiffPlace?>()
    private var timeline by mutableStateOf(TimelineUiState(emptyList()))
    private val openedItems = mutableListOf<ItemRef>()
    private val openedCodes = mutableListOf<RelatedCode>()
    private lateinit var linked: AnchorState
    private val back = DirectNavigationEventInput()

    /** リンクから頼まれた、見せるタブ */
    private var requested by mutableStateOf<PullView?>(null)

    /** 画面を閉じた回数 */
    private var closedCount = 0

    @Test
    fun repliesToThread() =
        runComposeUiTest {
            showTalks()

            onNodeWithText("Reply", index = 1).performClick()
            waitForIdle()
            onField().assertIsFocused()
            onSend().assertIsNotEnabled()
            onField().performTextInput("直しました")
            onSend().performClick()

            assertEquals(listOf<TalkAction>(TalkAction.Send(Recipient.Thread("1"), "直しました")), performed)
            // 送り終えるまで、欄と文を残す
            assertEquals("直しました", fieldText())
            runOnIdle { state = state.copy(sentTo = Recipient.Thread("1")) }
            waitForIdle()
            onField().assertDoesNotExist()
            assertEquals(TalkAction.DraftCleared, performed.last())

            onNodeWithText("Reply", index = 1).performClick()
            assertEquals("", fieldText())
        }

    /** 提案された変更は、確かめてから取り込む。取り込めない会話では、変更だけを見せる */
    @Test
    fun appliesSuggestion() =
        runComposeUiTest {
            val talk = TalkSamples.suggestion
            state = state.copy(talks = listOf(talk.copy(canApply = false)))
            showTalks()
            onNodeWithText("Commit suggestion").assertDoesNotExist()

            state = state.copy(talks = listOf(talk))
            onNodeWithText("Commit suggestion").performClick()
            assertEquals(emptyList(), performed)
            onNodeWithText("Commit changes").performClick()

            val post = talk.posts.single()
            val suggestion =
                MarkdownBlock.Suggestion(
                    before = "    var columns = 0\n    for (char in this) columns += char.width",
                    after = "    val columns = sumOf { it.width }",
                )
            assertEquals(listOf<TalkAction>(TalkAction.ApplySuggestion(talk, post, suggestion)), performed)
        }

    /** 出来事を読み終えるまでは、会話も見せない。読めなくても、会話は見せる */
    @Test
    fun showsTalksEvenWithoutActivities() =
        runComposeUiTest {
            timeline = TimelineUiState()
            showTalks()
            onAllNodes(hasText("質問", substring = true))[0].assertDoesNotExist()

            timeline = TimelineUiState(progress = Progress(error = "読めない"))
            onNodeWithText("読めない").assertIsDisplayed()
            onAllNodes(hasText("質問", substring = true))[0].assertIsDisplayed()
        }

    /** 「すべて」でも「コメント」でも、押すと逆の順に並べる */
    @Test
    fun arrangesTalks() =
        runComposeUiTest {
            state = state.copy(talks = listOf(talk(1), talk(0)))
            timeline =
                TimelineUiState(
                    listOf(
                        happened("a", Change(ActivityKind.Locked)),
                        happened("b", Change(ActivityKind.Unlocked)),
                    ),
                )
            showTalks()
            val (locked, unlocked) = ActivityKind.Locked.text to ActivityKind.Unlocked.text
            assertInOrder(unlocked, locked)

            onNodeWithText("Newest").performClick()
            assertInOrder(locked, unlocked)

            onNodeWithText("Comments 2").performClick()
            assertInOrder("質問 0", "質問 1")
            onNodeWithText("Oldest").performClick()
            assertInOrder("質問 1", "質問 0")
        }

    private fun ComposeUiTest.assertInOrder(
        above: String,
        below: String,
    ) {
        val (top, bottom) = listOf(above, below).map { onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(true, top < bottom, "$above は $below より上に並ぶ")
    }

    @Test
    fun opensWhatHappened() =
        runComposeUiTest {
            val commit = RelatedCommit("7be20d1", repository = null)
            val item = RelatedItem.Issue(IssueRef("toga4", "octavo", 7), "Original issue", IssueStatus.of("OPEN", null))
            val push = RelatedPush("old1", "new1", isBase = false)
            state = state.copy(talks = emptyList())
            timeline =
                TimelineUiState(
                    listOf(
                        happened("a", Change(ActivityKind.Commit, value = "行を直す", commit = commit)),
                        happened("b", Change(ActivityKind.Referenced, items = listOf(item))),
                        happened("c", Change(ActivityKind.ForcePushed, before = "old", value = "new", push = push)),
                    ),
                )
            showTalks()

            onNodeWithText("Original issue").performClick()
            onNodeWithText("Compare").performClick()
            // この PR に入っているコミットは、同じ画面の差分のタブで開く
            onNodeWithText("行を直す").performClick()
            waitForIdle()

            assertEquals(listOf<RelatedCode>(push), openedCodes)
            assertEquals(listOf<ItemRef>(item.ref), openedItems)
            assertEquals(listOf<DiffPlace?>(DiffPlace(commit = "7be20d1")), opened)
        }

    /** 「すべて」の会話は、返信しても元の所に残るため、先頭へ送らない */
    @Test
    fun staysAtTalkAfterReplying() =
        runComposeUiTest {
            showTalks()
            onNode(isVerticalList()).performScrollToNode(hasText("質問 9"))
            onNodeWithText("Reply", index = 1).performClick()
            waitForIdle()
            onField().performTextInput("直しました")
            onSend().performClick()
            val to = (performed.last() as TalkAction.Send).to as Recipient.Thread
            runOnIdle {
                val talks =
                    state.talks.orEmpty().map {
                        if (it.id == to.id) it.copy(posts = it.posts + it.posts.last()) else it
                    }
                state = state.copy(talks = talks, sentTo = to)
            }
            waitForIdle()

            onNodeWithText("質問 ${to.id}", index = 0).assertIsDisplayed()
        }

    private fun happened(
        id: String,
        change: Change,
    ) = Activity(id, Now, Actor("hana-k", avatarUrl = null, isPerson = true), listOf(change))

    /** 送り先ごとに、書きかけの文を分けて残す */
    @Test
    fun keepsDraftForEachRecipient() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("Add a comment").performClick()
            onField().performTextInput("全体へ")
            goBack()
            onField().assertDoesNotExist()

            onNodeWithText("Reply", index = 0).performClick()
            assertEquals("", fieldText())
            onField().performTextInput("Reply")
            goBack()

            onNodeWithText("Add a comment").performClick()
            assertEquals("全体へ", fieldText())
            // 「やめる」は、文も捨てる
            onNodeWithContentDescription("Cancel").performClick()
            onNodeWithText("Add a comment").performClick()
            assertEquals("", fieldText())
        }

    @Test
    fun showsRepliedPostWhileExpanded() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("Reply", index = 1).performClick()
            onNodeWithContentDescription("Expand editor").performClick()

            onNodeWithText("Reply", index = 1).assertDoesNotExist()
            onNodeWithText("質問 1").assertIsDisplayed()
            onSend().assertIsDisplayed()

            goBack()
            onNodeWithContentDescription("Expand editor").assertIsDisplayed()
            // 返信する会話が、入力欄に隠れない
            onNodeWithText("質問 1").assertIsDisplayed()
        }

    @Test
    fun waitsForPreviousChangeBeforeSending() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("Add a comment").performClick()
            onField().performTextInput("全体へ")
            onSend().assertIsEnabled()

            runOnIdle { state = state.copy(progress = Progress(isChanging = true)) }

            onSend().assertIsNotEnabled()
        }

    /** 会話のコードの場所から差分のタブへ移り、「戻る」で、見ていた会話に戻る。続けて別の場所へも移れる */
    @Test
    fun opensDiffAndReturns() =
        runComposeUiTest {
            showTalks()
            for (id in listOf(9, 12)) {
                // 前後の会話まで送り、画面の端に置かない。戻ったときに、戻るボタンの行の分だけ一覧が短くなる
                listOf(id, id - 1, id + 1).forEach { near ->
                    onNode(isVerticalList()).performScrollToNode(hasText("質問 $near"))
                }
                onNodeWithText("a.kt:$id").performClick()
                waitForIdle()
                assertEquals(DiffPlace(DiffPosition("a.kt", DiffSide.After, id)), opened.last())
                onNodeWithText("質問 $id").assertDoesNotExist()
                // 途中の行を見せるため、題名は戻るボタンの行に移る
                onNodeWithText("#42 差分を読みやすくする").assertIsDisplayed()

                goBack()
                onNodeWithText("質問 $id").assertIsDisplayed()
            }
            assertEquals(0, closedCount)
        }

    /** タブを押して移ったときは、「戻る」で画面を閉じる。上の戻るボタンも、同じ所へ戻る */
    @Test
    fun closesAfterSelectingTab() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("a.kt:0").performClick()
            onNodeWithContentDescription("Back").performClick()
            onNodeWithText("質問 0").assertIsDisplayed()
            assertEquals(0, closedCount)

            onNodeWithText("Files changed 1").performClick()
            onNodeWithContentDescription("Back").performClick()
            assertEquals(1, closedCount)
        }

    /** 見ている PR へのリンクは、画面を重ねずに、タブを替えて見せる */
    @Test
    fun showsRequestedView() =
        runComposeUiTest {
            showTalks()

            requested = PullView(PullTab.Diff, DiffPlace(commit = "7be20d1"))
            waitForIdle()

            assertEquals(null, requested)
            assertEquals(listOf<DiffPlace?>(DiffPlace(commit = "7be20d1")), opened)
            goBack()
            onNodeWithText("質問 0").assertIsDisplayed()
        }

    /** 送った文がある会話は、いちばん上に来る */
    @Test
    fun showsSentPost() =
        runComposeUiTest {
            showTalks()
            onNode(isVerticalList()).performScrollToIndex(15)
            onNodeWithText("Add a comment").performClick()
            onField().performTextInput("直しました")
            onSend().performClick()

            val sent = talk(20).copy(place = null)
            runOnIdle { state = state.copy(talks = listOf(sent) + state.talks.orEmpty(), sentTo = Recipient.Whole) }
            waitForIdle()

            onNodeWithText("質問 20").assertIsDisplayed()
        }

    /** 古い順では、送った文がある会話は、いちばん下に来る */
    @Test
    fun showsSentPostAtEnd() =
        runComposeUiTest {
            timeline = timeline.copy(order = ActivityOrder.OldestFirst)
            showTalks()
            onNodeWithText("Comments 20").performClick()
            onNodeWithText("Add a comment").performClick()
            onField().performTextInput("直しました")
            onSend().performClick()

            val sent = talk(20).copy(place = null)
            runOnIdle { state = state.copy(talks = listOf(sent) + state.talks.orEmpty(), sentTo = Recipient.Whole) }
            waitForIdle()

            onNodeWithText("質問 20").assertIsDisplayed()
        }

    @Test
    fun showsOnlyUnresolvedThreads() =
        runComposeUiTest {
            state =
                state.copy(talks = listOf(talk(0).copy(isResolved = true), talk(1), talk(2).copy(place = null)))
            showTalks()
            onNodeWithText("質問 2").assertIsDisplayed()

            onNode(hasText("Unresolved 1")).performClick()

            onNodeWithText("質問 1").assertIsDisplayed()
            onNodeWithText("質問 0").assertDoesNotExist()
            onNodeWithText("質問 2").assertDoesNotExist()
        }

    /** 解決した会話は畳み、押すと開く */
    @Test
    fun foldsResolvedThread() =
        runComposeUiTest {
            state = state.copy(talks = listOf(talk(0)))
            showTalks()
            onNodeWithText("Reply").assertIsDisplayed()

            state = state.copy(talks = listOf(talk(0).copy(isResolved = true)))
            onNodeWithText("Reply").assertDoesNotExist()
            onNodeWithText("質問 0", substring = true).performClick()
            onNodeWithText("Unresolve").assertIsDisplayed()

            onNodeWithContentDescription("Hide conversation").performClick()
            onNodeWithText("Unresolve").assertDoesNotExist()
        }

    @Test
    fun resolvesThread() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("Resolve", index = 0).performClick()

            assertEquals(listOf<TalkAction>(TalkAction.SetResolved("0", isResolved = true)), performed)
        }

    /** 並んでいるものを押すと外し、ボタンからは、まだ付けていないものも付けられる */
    @Test
    fun setsReactions() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("❤️", index = 0).performClick()
            onAllNodes(hasContentDescription("Add reaction"))[0].performClick()
            waitForOne(hasText("🚀"))
            onNode(hasText("🚀")).performClick()

            assertEquals(
                listOf<TalkAction>(
                    TalkAction.SetReaction("post-0", ReactionKind.Heart, isOn = false),
                    TalkAction.SetReaction("post-0", ReactionKind.Rocket, isOn = true),
                ),
                performed,
            )
            onNode(hasText("🚀")).assertDoesNotExist()
        }

    @Test
    fun formatsAndKeepsFocus() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("Add a comment").performClick()
            onField().performTextInput("重要")
            onField().performTextInputSelection(TextRange(0, 2))

            onNodeWithContentDescription("Bold").performClick()

            assertEquals("**重要**", fieldText())
            onField().assertIsFocused()
        }

    /** 解決して畳んだ会話の、下のほうにある返信まで見せる。後から畳んだら、畳んだままにする */
    @Test
    fun opensLinkedReply() =
        runComposeUiTest {
            val long = talk(15).posts.first().copy(body = readMarkdown("<p>長い文</p>".repeat(40)))
            val reply = talk(99).posts.first().copy(anchor = "discussion_r99", review = "pullrequestreview-9")
            state =
                state.copy(
                    talks =
                        List(20, ::talk).map {
                            if (it.id == "15") it.copy(posts = listOf(long, reply), isResolved = true) else it
                        },
                )
            showTalks(anchor = ItemAnchor("discussion_r99"))

            onNodeWithText("質問 99").assertIsDisplayed()

            requested = PullView(PullTab.Activity, anchor = ItemAnchor("pullrequestreview-9"))
            waitForIdle()
            onNodeWithText("質問 99").assertIsDisplayed()
        }

    /** 絞り込みで隠れている出来事を指していたら、絞り込みをやめて見せる */
    @Test
    fun clearsFilterForLinkedEvent() =
        runComposeUiTest {
            timeline =
                TimelineUiState(listOf(Activity("locked", Now, actor = null, listOf(Change(ActivityKind.Locked)))))
            showTalks()
            onNodeWithText("Comments 20").performClick()
            onNodeWithText(ActivityKind.Locked.text).assertDoesNotExist()

            requested = PullView(PullTab.Activity, anchor = ItemAnchor("event-9"))
            waitForIdle()
            runOnIdle { linked.resolve("locked") }
            waitForIdle()

            onNodeWithText(ActivityKind.Locked.text).assertIsDisplayed()
        }

    /** リンクが指すものを読めなくても、読めた会話を絞り込める */
    @Test
    fun filtersTalksWithoutLinked() =
        runComposeUiTest {
            state = state.copy(talks = state.talks?.map { it.copy(isResolved = it.id == "0") })
            timeline = TimelineUiState(progress = Progress(error = "読めない"))
            showTalks(anchor = ItemAnchor("event-9"))
            onNodeWithText("a.kt:0").assertIsDisplayed()

            onNodeWithText("Unresolved 19").performClick()
            onNodeWithText("a.kt:0").assertDoesNotExist()
        }

    /** 会話と出来事の片方だけを読んだ間は、何も並べない。後から項目が挟まって、位置がずれないようにする */
    @Test
    fun waitsForBothBeforeShowingLinked() =
        runComposeUiTest {
            val talks =
                List(20, ::talk).map {
                    it.copy(posts = it.posts.map { post -> post.copy(anchor = "issuecomment-${it.id}") })
                }
            state = state.copy(talks = null)
            showTalks(anchor = ItemAnchor("issuecomment-12"))
            timeline =
                TimelineUiState(listOf(Activity("locked", Now, actor = null, listOf(Change(ActivityKind.Locked)))))
            waitForIdle()
            onNodeWithText(ActivityKind.Locked.text).assertDoesNotExist()

            state = state.copy(talks = talks)
            waitForIdle()
            onNodeWithText("質問 12").assertIsDisplayed()
            onNodeWithText("質問 0").assertDoesNotExist()
        }

    /** 候補は入力欄の外へはみ出して重なる。はみ出した所も押せる */
    @Test
    fun mentionsPerson() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("Add a comment").performClick()
            onField().performTextInput("cc @")
            waitForIdle()
            assertEquals(TalkAction.FindPeople(""), performed.last())
            onNodeWithText("ritsu").assertDoesNotExist()

            runOnIdle { state = state.copy(people = people) }
            onNodeWithText("hana-k", index = 0).assertExists()
            onField().performTextInput("r")
            waitForIdle()
            assertEquals(TalkAction.FindPeople("r"), performed.last())
            onNodeWithText("ritsu").assertIsDisplayed()
            onNodeWithText("ritsu").performClick()

            assertEquals("cc @ritsu ", fieldText())
            onNodeWithText("ritsu").assertDoesNotExist()
            onField().assertIsFocused()
        }

    @Test
    fun mentionsPersonWhileExpanded() =
        runComposeUiTest {
            showTalks()
            state = state.copy(people = people)
            onNodeWithText("Add a comment").performClick()
            onNodeWithContentDescription("Expand editor").performClick()
            onField().performTextInput("@")

            onNodeWithText("ren-m").assertIsDisplayed()
            onNodeWithText("ren-m").performClick()

            assertEquals("@ren-m ", fieldText())
        }

    /** 返信を書いている画面を `build/screens/transition-talk-*.png` に描く。合否は判定しない */
    @Test
    fun rendersReply() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("Reply", index = 1).performClick()
            onField().performTextInput("開いているグループが変わったときだけ計算します。")
            waitForIdle()
            saveFrames("transition-talk-reply", 50)
            onNodeWithContentDescription("Expand editor").performClick()
            waitForIdle()
            saveFrames("transition-talk-reply-expanded", 50)
            runOnIdle { state = state.copy(people = people) }
            goBack()
            onField().performTextInput(" @")
            waitForIdle()
            saveFrames("transition-talk-mention", 50)
        }

    private fun ComposeUiTest.showTalks(anchor: ItemAnchor? = null) =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            linked = rememberAnchorState(anchor)
            OctavoTheme {
                PullScreen(
                    state = PullUiState(ref, pull()),
                    talks = state,
                    timeline = timeline,
                    timelineActions =
                        TimelineActions(
                            onRetry = {},
                            onArrange = { timeline = timeline.copy(order = it) },
                            onOpenItem = { openedItems += it },
                            onOpenLabel = {},
                            onOpenCode = { openedCodes += it },
                        ),
                    onRefresh = {},
                    onPerform = {},
                    onPerformTalk = {
                        performed += it
                        if (it == TalkAction.DraftCleared) state = state.copy(sentTo = null)
                    },
                    onBack = { closedCount++ },
                    onOpenRepository = {},
                    onOpenChecks = {},
                    onOpenRecheck = {},
                    onOpenReview = {},
                    onOpenArtifact = {},
                    onOpenInBrowser = {},
                    onShare = {},
                    onCopy = {},
                    actions = remember { markdownActions() },
                    modifier = Modifier.background(OctavoTheme.colors.background),
                    initialView = PullView(PullTab.Activity),
                    anchor = linked,
                    requestedView = requested,
                    onShowView = { requested = null },
                    now = Now,
                ) { tab ->
                    tab.frame(HeaderShape.Whole, null) {
                        LaunchedEffect(tab.place) {
                            if (tab.place == null) return@LaunchedEffect
                            opened += tab.place
                            tab.onShowPlace()
                        }
                    }
                }
            }
        }

    private fun pull() =
        Pull(
            id = "pull",
            ref = ref,
            title = "差分を読みやすくする",
            body = readMarkdown("Description"),
            reactions = Reactions("pull", emptyList(), canReact = false),
            state = PullState.Open,
            author = Actor("toga4", avatarUrl = null, isPerson = true),
            createdAt = Now,
            head = "line-display",
            base = "main",
            headBranch = HeadBranch(id = "head-ref"),
            additions = 1,
            deletions = 1,
            changedFiles = 1,
            checks = CheckSummary(emptyList(), running = 0, passed = 1),
            reviewers = emptyList(),
            isReviewSatisfied = null,
            unresolvedThreads = PartialCount(20),
            commits = 1,
            attributes = Attributes(),
            canUpdate = true,
            isMine = true,
            headCommit = "head",
        )

    private fun ComposeUiTest.goBack() {
        runOnIdle { back.backStarted(NavigationEvent()) }
        runOnIdle { back.backCompleted() }
        waitForIdle()
    }

    private fun ComposeUiTest.onNodeWithText(
        text: String,
        index: Int,
    ) = onAllNodes(hasText(text))[index]

    private fun ComposeUiTest.onField() = onNode(hasContentDescription("Comment"))

    private fun ComposeUiTest.fieldText() =
        onField()
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text

    private fun ComposeUiTest.onSend() = onNodeWithContentDescription("Send")

    private fun talk(index: Int) =
        Talk(
            id = "$index",
            posts =
                listOf(
                    Post(
                        Actor("hana-k", avatarUrl = null, isPerson = true),
                        Now,
                        readMarkdown("質問 $index"),
                        Reactions(
                            "post-$index",
                            listOf(Reaction(ReactionKind.Heart, index + 1, isMine = true)),
                            canReact = true,
                        ),
                    ),
                ),
            place = TalkPlace(DiffPosition("a.kt", DiffSide.After, index), index..index, listOf("val a = $index")),
            canReply = true,
            canResolve = true,
        )

    private val people =
        listOf(
            Person("hana-k", "花", null, Person.Role.PullAuthor),
            Person("ren-m", "蓮", null, Person.Role.Reviewer),
            Person("aoi-s", "葵", null, Person.Role.Participant),
            Person("ritsu", null, null),
        )

    private companion object {
        val Now = Instant.parse("2026-01-10T00:00:00Z")
    }
}
