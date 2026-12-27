package dev.clomie.octavo.core.post

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.SourceText
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SourceEditorTest {
    private val pull = EditableBody(EditableBody.Kind.Pull, "pull")
    private val comment = EditableBody(EditableBody.Kind.Comment, "comment")
    private var opened by mutableStateOf<OpenedSource?>(null)
    private var sentTo by mutableStateOf<Recipient?>(null)
    private var canSave by mutableStateOf(true)
    private val performed = mutableListOf<SourceAction>()
    private val back = DirectNavigationEventInput()

    @Test
    fun savesTitleAndBody() =
        runComposeUiTest {
            show()
            open(pull, SourceText("題名", "本文"))
            onSave().assertIsNotEnabled()

            onNodeWithContentDescription("Title").performTextReplacement("改行を\n入れた題名 ")
            onNodeWithContentDescription("Description").performTextInput("の前に足した")
            onSave().performClick()

            // 題名は 1 行にし、本文は先頭から書く
            val text = SourceText("改行を 入れた題名", "の前に足した本文")
            assertEquals(SourceAction.Save(pull, SourceText("題名", "本文"), text), performed.last())
            // 保存し終えるまで、欄と文を残す
            assertEquals("の前に足した本文", textOf("Description"))
            runOnIdle { sentTo = Recipient.Source(pull) }
            waitForIdle()
            onNodeWithContentDescription("Description").assertDoesNotExist()
        }

    /** 空の題名とコメントは、GitHub が受け付けない。本文は空にできる */
    @Test
    fun savesOnlyWhatGitHubAccepts() =
        runComposeUiTest {
            show()
            open(pull, SourceText("題名", "本文"))
            onNodeWithContentDescription("Description").performTextClearance()
            onSave().assertIsEnabled()
            runOnIdle { canSave = false }
            onSave().assertIsNotEnabled()
            runOnIdle { canSave = true }
            onNodeWithContentDescription("Title").performTextReplacement(" ")
            onSave().assertIsNotEnabled()

            open(comment, SourceText(null, "文"))
            onNodeWithContentDescription("Title").assertDoesNotExist()
            onNodeWithContentDescription("Comment").performTextClearance()
            onSave().assertIsNotEnabled()
        }

    /** 書きかけのまま閉じると、書き始めたときの文と一緒に残し、ほかの人の変更に気付けるようにする */
    @Test
    fun keepsDraftWithItsBase() =
        runComposeUiTest {
            show()
            open(comment, SourceText(null, "初めの文"))
            onNodeWithContentDescription("Comment").performTextInput("に足す")
            goBack()
            onNodeWithContentDescription("Comment").assertDoesNotExist()
            assertEquals(SourceAction.Close, performed.last())

            open(comment, SourceText(null, "ほかの人が変えた文"))
            assertEquals("初めの文に足す", textOf("Comment"))
            onSave().performClick()

            assertEquals(
                SourceAction.Save(comment, SourceText(null, "初めの文"), SourceText(null, "初めの文に足す")),
                performed.last(),
            )
        }

    /** 変えずに閉じるか、「やめる」を押したら、次は GitHub の今の文から始める */
    @Test
    fun startsAgainFromCurrentText() =
        runComposeUiTest {
            show()
            open(comment, SourceText(null, "1"))
            goBack()
            open(comment, SourceText(null, "2"))
            assertEquals("2", textOf("Comment"))

            onNodeWithContentDescription("Comment").performTextInput("に足す")
            onNodeWithContentDescription("Cancel").performClick()
            onNodeWithContentDescription("Comment").assertDoesNotExist()
            open(comment, SourceText(null, "3"))
            assertEquals("3", textOf("Comment"))
        }

    private fun ComposeUiTest.show() =
        setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            remember { dispatcher.addInput(back) }
            OctavoTheme {
                val writing = rememberWriting(opened, sentTo, onFinish = { sentTo = null })
                val to = writing.to as? Recipient.Source ?: return@OctavoTheme
                val size = writing.rememberSize() ?: return@OctavoTheme
                Column {
                    writing.Draft(to) {
                        SourceEditor(
                            body = to.body,
                            opened = opened,
                            writing = writing,
                            size = size,
                            canSave = canSave,
                            onPerform = {
                                performed += it
                                if (it == SourceAction.Close) opened = null
                            },
                            people = emptyList(),
                            onFindPeople = {},
                        )
                    }
                }
            }
        }

    private fun ComposeUiTest.open(
        body: EditableBody,
        text: SourceText,
    ) {
        runOnIdle { opened = OpenedSource(body, text) }
        waitForIdle()
    }

    private fun ComposeUiTest.goBack() {
        runOnIdle { back.backStarted(NavigationEvent()) }
        runOnIdle { back.backCompleted() }
        waitForIdle()
    }

    private fun ComposeUiTest.onSave() = onNodeWithContentDescription("Save")

    private fun ComposeUiTest.textOf(label: String) =
        onNode(hasContentDescription(label))
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
}
