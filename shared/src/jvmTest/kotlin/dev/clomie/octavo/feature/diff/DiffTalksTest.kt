package dev.clomie.octavo.feature.diff

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.waitForOne
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** 差分の中の会話の操作と、自分のコメントの入力欄との切り替えを確かめる */
@OptIn(ExperimentalTestApi::class)
class DiffTalksTest : DiffScreenFixture() {
    @BeforeTest
    fun putTalks() {
        state = DiffSamples.state(DiffSamples.files)
        talks = talks.copy(talks = TalkSamples.inDiff)
    }

    @Test
    fun hidesAndShowsTalks() =
        runComposeUiTest {
            showDiff()
            onNodeWithText(OUTDATED).assertIsDisplayed()

            onNodeWithContentDescription("Conversations in the diff").performClick()
            onNodeWithText(OUTDATED).assertDoesNotExist()
            // 隠していても、残っている数は見せる
            onNodeWithContentDescription("Unresolved conversations: 3").assertIsDisplayed()

            onNodeWithContentDescription("Conversations in the diff").performClick()
            onNodeWithText(OUTDATED).assertIsDisplayed()
        }

    /** 入力欄は 1 つだけ開く。返信を書いている間は、行を押しても選ばない */
    @Test
    fun repliesInsteadOfWritingNote() =
        runComposeUiTest {
            showDiff()
            tap(onNodeWithText("internal fun DiffLine(", substring = true))
            onField().performTextInput("書きかけ")

            onAllNodesWithText("Reply").onFirst().performClick()
            waitForIdle()
            assertEquals(null, state.selection)
            onField().performTextInput("消しました")
            tap(onNodeWithText("internal fun DiffLine(", substring = true))
            assertEquals(null, state.selection)
            onNodeWithContentDescription("Send").performClick()

            assertEquals(TalkAction.Send(Recipient.Thread("outdated"), "消しました"), talkActions.last())
            talks = talks.copy(sentTo = Recipient.Thread("outdated"))
            waitForIdle()
            // 書きかけの自分のコメントは、残っている
            tap(onNodeWithText("internal fun DiffLine(", substring = true))
            waitForOne(hasSetTextAction() and hasText("書きかけ"))
        }

    /** 自分のコメントの入力欄が開いても、直している文が入力欄の下に隠れない */
    @Test
    fun editsPostInPlace() =
        runComposeUiTest {
            showDiff()
            list().performScrollToNode(hasText(MINE))
            onNodeWithContentDescription("Edit").performClick()
            val mine =
                TalkSamples.inDiff
                    .first { it.id == "line" }
                    .posts
                    .last { it.isMine }
            val body = checkNotNull(mine.editableBody)
            assertEquals(TalkAction.Edit(SourceAction.Open(body)), talkActions.last())

            talks = talks.copy(opened = OpenedSource(body, SourceText(title = null, "元の文")))
            waitForOne(hasSetTextAction() and hasText("元の文"))
            onNodeWithText(MINE).assertIsDisplayed()
            onNodeWithContentDescription("Files").assertDoesNotExist()
        }

    /** 文を読んでいる間に別の画面へ移っても、戻ったときに入力欄を開く */
    @Test
    fun opensEditorReadWhileAway() =
        runComposeUiTest {
            val mine =
                TalkSamples.inDiff
                    .first { it.id == "line" }
                    .posts
                    .last { it.isMine }
            talks = talks.copy(opened = OpenedSource(checkNotNull(mine.editableBody), SourceText(null, "元の文")))
            showDiff()

            waitForOne(hasSetTextAction() and hasText("元の文"))
        }

    /** 1 行に畳んだ会話を開き、また畳む */
    @Test
    fun foldsResolvedTalk() =
        runComposeUiTest {
            showDiff()
            onNodeWithText(ANSWER).assertDoesNotExist()

            onNodeWithText("省略できる引数にしませんか?").performClick()
            onNodeWithText(ANSWER).assertIsDisplayed()
            onNodeWithContentDescription("Hide conversation").performClick()

            onNodeWithText(ANSWER).assertDoesNotExist()
        }

    /** 行の下に長い会話があっても、入力欄が開いた後に、選んだ行が画面に残る */
    @Test
    fun keepsSelectedLineAboveLongTalk() =
        runComposeUiTest {
            val talk = TalkSamples.inDiff.first { it.id == "line" }
            talks = talks.copy(talks = listOf(talk.copy(posts = List(12) { talk.posts.first() })))
            showDiff()
            list().performScrollToNode(hasText(LINE, substring = true))

            tap(onNodeWithText(LINE, substring = true))
            waitForOne(hasContentDescription("Comment"))

            onNodeWithText(LINE, substring = true).assertIsDisplayed()
        }

    /** 差分を読んだ後に push があれば知らせ、押すまでは読み直さない。書いている間は、選んだ行が外れないように隠す */
    @Test
    fun reloadsOnlyWhenNewCommitIsTapped() =
        runComposeUiTest {
            state = state.copy(headCommit = "head-1")
            talks = talks.copy(headCommit = "head-1")
            showDiff()
            onNodeWithText(NEW_COMMIT).assertDoesNotExist()

            talks = talks.copy(headCommit = "head-2")
            waitForOne(hasText(NEW_COMMIT))
            assertEquals(0, loadCount)
            tap(onNodeWithText("internal fun DiffLine(", substring = true))
            onNodeWithText(NEW_COMMIT).assertDoesNotExist()
            state = state.copy(selection = null)
            waitForOne(hasText(NEW_COMMIT))

            onNodeWithText(NEW_COMMIT).performClick()
            assertEquals(listOf(1, 1), listOf(loadCount, talkLoadCount))
            state = state.copy(progress = Progress(isLoading = true))
            onNodeWithText(NEW_COMMIT).assertDoesNotExist()
        }

    private fun ComposeUiTest.onField() = onNode(hasSetTextAction())

    private companion object {
        const val OUTDATED = "この行は、もう要らないのでは?"
        const val MINE = "行番号の列の色で分かるようにします。"
        const val ANSWER = "呼び出し側で必ず選ばせます。"
        const val NEW_COMMIT = "New commits"
        const val LINE = "selected -> Palette.mark"
    }
}
