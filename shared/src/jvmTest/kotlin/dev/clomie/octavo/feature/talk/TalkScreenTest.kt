package dev.clomie.octavo.feature.talk

import androidx.compose.foundation.background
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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.saveFrames
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class TalkScreenTest {
    private var state by mutableStateOf(TalkUiState(PullRequestRef("toga4", "octavo", 42), List(20, ::talk)))
    private val performed = mutableListOf<TalkAction>()
    private val back = DirectNavigationEventInput()

    @Test
    fun repliesToThread() =
        runComposeUiTest {
            showTalks()

            onNodeWithText("返信", index = 1).performClick()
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

            onNodeWithText("返信", index = 1).performClick()
            assertEquals("", fieldText())
        }

    /** 送り先ごとに、書きかけの文を分けて残す */
    @Test
    fun keepsDraftForEachRecipient() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("コメント").performClick()
            onField().performTextInput("全体へ")
            goBack()
            onField().assertDoesNotExist()

            onNodeWithText("返信", index = 0).performClick()
            assertEquals("", fieldText())
            onField().performTextInput("返信")
            goBack()

            onNodeWithText("コメント").performClick()
            assertEquals("全体へ", fieldText())
            // 「やめる」は、文も捨てる
            onNodeWithContentDescription("やめる").performClick()
            onNodeWithText("コメント").performClick()
            assertEquals("", fieldText())
        }

    @Test
    fun showsRepliedPostWhileExpanded() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("返信", index = 1).performClick()
            onNodeWithContentDescription("広げる").performClick()

            onNodeWithText("返信", index = 1).assertDoesNotExist()
            onNodeWithText("質問 1").assertIsDisplayed()
            onSend().assertIsDisplayed()

            goBack()
            onNodeWithContentDescription("広げる").assertIsDisplayed()
            // 返信する会話が、入力欄に隠れない
            onNodeWithText("質問 1").assertIsDisplayed()
        }

    @Test
    fun waitsForPreviousChangeBeforeSending() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("コメント").performClick()
            onField().performTextInput("全体へ")
            onSend().assertIsEnabled()

            runOnIdle { state = state.copy(progress = Progress(isChanging = true)) }

            onSend().assertIsNotEnabled()
        }

    @Test
    fun resolvesThread() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("解決", index = 0).performClick()

            assertEquals(listOf<TalkAction>(TalkAction.SetResolved("0", isResolved = true)), performed)
        }

    /** 並んでいるものを押すと外し、ボタンからは、まだ付けていないものも付けられる */
    @Test
    fun setsReactions() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("❤️", index = 0).performClick()
            onAllNodes(hasContentDescription("リアクションを付ける"))[0].performClick()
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
            onNodeWithText("コメント").performClick()
            onField().performTextInput("重要")
            onField().performTextInputSelection(TextRange(0, 2))

            onNodeWithContentDescription("太字").performClick()

            assertEquals("**重要**", fieldText())
            onField().assertIsFocused()
        }

    /** 候補は入力欄の外へはみ出して重なる。はみ出した所も押せる */
    @Test
    fun mentionsPerson() =
        runComposeUiTest {
            showTalks()
            onNodeWithText("コメント").performClick()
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
            onNodeWithText("コメント").performClick()
            onNodeWithContentDescription("広げる").performClick()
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
            onNodeWithText("返信", index = 1).performClick()
            onField().performTextInput("開いているグループが変わったときだけ計算します。")
            waitForIdle()
            saveFrames("transition-talk-reply", 50)
            onNodeWithContentDescription("広げる").performClick()
            waitForIdle()
            saveFrames("transition-talk-reply-expanded", 50)
            runOnIdle { state = state.copy(people = people) }
            goBack()
            onField().performTextInput(" @")
            waitForIdle()
            saveFrames("transition-talk-mention", 50)
        }

    private fun ComposeUiTest.showTalks() =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            OctavoTheme {
                TalkScreen(
                    state,
                    onRefresh = {},
                    onBack = {},
                    onOpenDiff = {},
                    onPerform = {
                        performed += it
                        if (it == TalkAction.DraftCleared) state = state.copy(sentTo = null)
                    },
                    actions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) },
                    modifier = Modifier.background(OctavoTheme.colors.background),
                    now = Now,
                )
            }
        }

    private fun ComposeUiTest.goBack() {
        runOnIdle { back.backStarted(NavigationEvent()) }
        runOnIdle { back.backCompleted() }
        waitForIdle()
    }

    private fun ComposeUiTest.onNodeWithText(
        text: String,
        index: Int,
    ) = onAllNodes(hasText(text))[index]

    private fun ComposeUiTest.onField() = onNode(hasContentDescription("コメント"))

    private fun ComposeUiTest.fieldText() =
        onField()
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text

    private fun ComposeUiTest.onSend() = onNodeWithContentDescription("送信")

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
