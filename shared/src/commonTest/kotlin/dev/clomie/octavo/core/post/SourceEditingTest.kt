package dev.clomie.octavo.core.post

import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SourceEditingTest {
    private val body = EditableBody(EditableBody.Kind.Pull, "pull")
    private val progress = MutableStateFlow(Progress())
    private val opened = MutableStateFlow<OpenedSource?>(null)
    private val saved = mutableListOf<Recipient>()
    private val sent = mutableListOf<String>()
    private var reloads = 0
    private var title = "Title"
    private var isOffline = false

    private val base = SourceText("Title", "Description")
    private val edit = SourceAction.Save(body, base, SourceText("新しい題名", "新しい本文"))

    @Test
    fun opensAndSaves() =
        runTest {
            val editing = editing()

            editing.perform(SourceAction.Open(body))
            assertEquals(base, opened.first { it != null }?.text)
            editing.perform(edit)
            settle()

            assertContains(
                sent.single(),
                """"input":{"pullRequestId":"pull","title":"新しい題名","body":"新しい本文"}""",
            )
            assertEquals(listOf<Recipient>(Recipient.Source(body)), saved)
            assertNull(opened.value)
            assertEquals(1, reloads)
        }

    /** ほかの人の変更を、知らせずに消さない。知らせた後にもう一度保存すると、上書きする */
    @Test
    fun warnsBeforeOverwriting() =
        runTest {
            val editing = editing()
            title = "ほかの人が付けた題名"

            editing.perform(edit)
            settle()
            assertNotNull(progress.value.error)
            assertEquals(emptyList(), sent)
            assertEquals(emptyList(), saved)

            // 知らせた後にも書き換えられていれば、もう一度知らせる
            title = "もう一度付け直した題名"
            editing.perform(edit)
            settle()
            assertEquals(emptyList(), sent)

            editing.perform(edit)
            settle()
            assertNull(progress.value.error)
            assertEquals(1, sent.size)
        }

    /** 保存できなければ、書いた文を残せるように、保存し終えたことにしない */
    @Test
    fun keepsDraftWhenOffline() =
        runTest {
            val editing = editing()
            isOffline = true

            editing.perform(edit)
            settle()

            assertNotNull(progress.value.error)
            assertEquals(emptyList(), saved)
        }

    private suspend fun settle() {
        val _ = progress.first { !it.isChanging }
    }

    private suspend fun TestScope.editing(): SourceEditing {
        val gitHub =
            fakeGitHub { request ->
                if (isOffline) throw IOException("接続できない")
                if ("mutation" in request) {
                    sent += request
                    """{"data": {}}"""
                } else {
                    """{"data": {"node": {"title": "$title", "body": "Description"}}}"""
                }
            }
        return SourceEditing(
            SourceApi(gitHub),
            TaskRunner(this) { progress.value = it },
            reload = { reloads++ },
            onOpen = { opened.value = it },
            onSave = { saved += it },
        )
    }
}
