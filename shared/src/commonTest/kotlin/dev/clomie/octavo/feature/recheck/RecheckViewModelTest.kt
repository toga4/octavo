package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class RecheckViewModelTest : ViewModelTest() {
    private val ref = PullRequestRef("toga4", "octavo", 42)
    private val notes = JsonFile(FakeFileSystem(), "/data".toPath(), "notes.json", serializer<Notes>(), Notes())
    private val requests = mutableListOf<String>()
    private var isOffline = false
    private var isMine = true
    private var head = "head"
    private var commits = listOf("old", "middle", "head")
    private var blame = blameResponse(1..9 to "old", 2..2 to "middle")
    private val files =
        mutableMapOf(
            "old:a.kt" to "a\nb\nc",
            "head:a.kt" to "a\nB\nc",
            "old:gone.kt" to "x\ny\nz",
            "head:gone.kt" to "x\nz",
        )

    /** 読み直しに失敗しても、前に読んだコミットを残す */
    @Test
    fun keepsCommitsWhenOffline() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val _ = viewModel.settled()

            isOffline = true
            viewModel.refresh(byUser = true)
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isLoading }

            assertEquals(listOf("head", "middle", "old"), failed.commits?.map { it.sha })
        }

    @Test
    fun findsCommitThatChangedLine() =
        runTest {
            val changed = hand("a.kt", 2, "b")
            val kept = hand("a.kt", 3, "c")
            val lost = hand("missing.kt", 1, "?")

            val state = refreshed()

            val now = NoteAnchor(DiffSide.After, 2, 2, listOf("B"))
            assertEquals(Trace.Changed(now, added = listOf(2), commit = "middle"), state.traces[changed])
            assertEquals(Trace.Kept(kept.anchor), state.traces[kept])
            assertEquals(Trace.Lost, state.traces[lost])
            // 同じファイルは 1 度だけ読む
            assertEquals(1, requests.count { it == "old:a.kt" })
            // 後のコミットで行がずれるため、先端でないコミットでは、行を決めずに見出しを見せる
            assertEquals("middle", state.destinationOf(changed).commit)
            assertEquals(DiffPosition("a.kt"), state.destinationOf(changed).position)
            assertNull(state.destinationOf(kept).commit)
            assertEquals(DiffPosition("a.kt", line = 3), state.destinationOf(kept).position)
            assertEquals(DiffPosition("missing.kt"), state.destinationOf(lost).position)
        }

    /** 消した行は blame に出ないため、書いた後のコミットが 1 つだけのときに、そのコミットを見せる */
    @Test
    fun findsCommitThatRemovedLine() =
        runTest {
            val note = hand("gone.kt", 2, "y")
            assertEquals(Trace.Changed(place = null, added = emptyList()), refreshed().traces[note])

            commits = listOf("old", "head")
            assertEquals("head", refreshed().destinationOf(note).commit)
        }

    /** 変えたコミットを読めなくても、行の変化は見せる */
    @Test
    fun showsChangeWithoutBlame() =
        runTest {
            val note = hand("a.kt", 2, "b")
            blame = """{"data": null, "errors": [{"message": "時間切れ"}]}"""

            val state = refreshed()

            assertNull(state.progress.error)
            assertNull(state.destinationOf(note).commit)
            assertEquals(DiffPosition("a.kt", line = 2), state.destinationOf(note).position)
        }

    /** まだ渡していないコメントと、ほかの PR のコメントは並べない */
    @Test
    fun showsHandedNotes() =
        runTest {
            val handed = hand("a.kt", 2, "b")
            notes.update { it.add(ref, "old", "a.kt", NoteAnchor(DiffSide.After, 1, 1, listOf("a")), "渡していない") }
            notes.update { it.add(ref.copy(number = 43), "old", "a.kt", handed.anchor, "ほかの PR") }

            assertEquals(listOf(handed), refreshed().notes)
        }

    /** ほかの人の PR へのコメントは、レビューとして送ったものなので、調べない */
    @Test
    fun ignoresNotesOnOthersPull() =
        runTest {
            val _ = hand("a.kt", 2, "b")
            isMine = false

            val state = refreshed()

            assertEquals(false, state.isMine)
            assertEquals(emptyMap(), state.traces)
            assertEquals(emptyList(), requests)
        }

    /** 画面に戻っただけなら、先端のコミットが変わるまで調べ直さない */
    @Test
    fun tracesAgainAfterPush() =
        runTest {
            val note = hand("a.kt", 2, "b")
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val _ = viewModel.settled()
            requests.clear()

            viewModel.refresh(byUser = false)
            val _ = viewModel.settled()
            assertEquals(emptyList(), requests)

            head = "new"
            commits = commits + "new"
            files["new:a.kt"] = "a\nb\nc"
            viewModel.refresh(byUser = false)
            val state = viewModel.state.first { it.headCommit == "new" && it.traces[note] is Trace.Kept }
            assertEquals(note.anchor, state.traces[note]?.place)
        }

    /** もう一度渡すと、今の行に付け直し、次はそこから変わったかを見る */
    @Test
    fun handsAgainFromCurrentLine() =
        runTest {
            val note = hand("a.kt", 2, "b")
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val before = viewModel.settled()

            viewModel.perform(RecheckAction.HandAgain(note))
            val after = viewModel.state.first { it.notes != before.notes }

            val renewed = note.copy(code = listOf("B"), commit = "head")
            assertEquals(renewed, before.renewed(note))
            assertEquals(listOf(renewed), after.notes)
            assertEquals(Trace.Kept(renewed.anchor), after.traces[renewed])
        }

    /** 追えないコメントは、書いた時点の行のまま渡す */
    @Test
    fun handsLostNoteAsWritten() =
        runTest {
            val note = hand("missing.kt", 1, "?")

            assertEquals(note, refreshed().renewed(note))
        }

    @Test
    fun finishesNote() =
        runTest {
            val note = hand("a.kt", 2, "b")
            val viewModel = viewModel()

            viewModel.perform(RecheckAction.Finish(note))
            val _ = viewModel.state.first { it.notes.isEmpty() }

            assertEquals(emptyList(), notes.state.value.items)
        }

    private suspend fun hand(
        path: String,
        line: Int,
        code: String,
    ): Note {
        val anchor = NoteAnchor(DiffSide.After, line, line, listOf(code))
        notes.update { saved ->
            val added = saved.add(ref, "old", path, anchor, "直して")
            added.hand(setOf(added.items.last().id))
        }
        return notes.state.value.items
            .last()
    }

    private suspend fun TestScope.refreshed(): RecheckUiState {
        val viewModel = viewModel()
        viewModel.refresh(byUser = false)
        return viewModel.settled()
    }

    private suspend fun RecheckViewModel.settled() = state.first { it.commits != null && it.progress == Progress() }

    private suspend fun TestScope.viewModel(): RecheckViewModel {
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                if (isOffline) throw IOException("接続できない")
                val path = request.url.encodedPath.substringAfter("/contents/", "")
                when {
                    "blame" in body -> {
                        respond(blame)
                    }

                    path.isEmpty() -> {
                        respond(
                            commitsResponse(
                                *commits.map { commitNode(it) }.toTypedArray(),
                                head = head,
                                isMine = isMine,
                            ),
                        )
                    }

                    else -> {
                        val key = "${request.url.parameters["ref"]}:$path"
                        requests += key
                        files[key]?.let { respond(it) } ?: status(HttpStatusCode.NotFound, "Not Found")
                    }
                }
            }
        return RecheckViewModel(ref, RecheckApi(gitHub), notes, UnconfinedTestDispatcher(testScheduler))
    }
}
