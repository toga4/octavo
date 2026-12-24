package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DiffViewModelTest {
    private val requests = mutableListOf<String>()
    private var contentStatus = HttpStatusCode.OK
    private var viewStatus = HttpStatusCode.OK
    private var viewedPaths = emptySet<String>()
    private lateinit var notes: JsonFile<Notes>
    private val viewRequests = mutableListOf<String>()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun opensOnlySourceFilesAtFirst() =
        runTest {
            val state = viewModel(listOf("src/LineTest.kt", "src/Line.kt")).loaded()

            assertEquals(setOf(FileKind.Source), state.openKinds)
        }

    @Test
    fun opensFirstKindWhenThereIsNoSourceFile() =
        runTest {
            val state = viewModel(listOf("yarn.lock", "src/LineTest.kt")).loaded()

            assertEquals(setOf(FileKind.Test), state.openKinds)
        }

    @Test
    fun revealsLinesStepByStep() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()
            assertEquals(listOf<Int?>(49, null), viewModel.gaps())

            viewModel.reveal("src/Line.kt", DiffRow.Gap(0, hidden = 49))
            viewModel.state.first { it.files.single().loadingGap == null }
            // 終わりの行数も分かる
            assertEquals(listOf<Int?>(29, 46), viewModel.gaps())

            viewModel.reveal("src/Line.kt", DiffRow.Gap(0, hidden = 29))
            viewModel.state.first { it.files.single().loadingGap == null }
            assertEquals(listOf<Int?>(9, 46), viewModel.gaps())
            assertEquals(1, requests.count { "/contents/" in it })
        }

    @Test
    fun keepsLinesWhenRevealingFails() =
        runTest {
            contentStatus = HttpStatusCode.InternalServerError
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()

            viewModel.reveal("src/Line.kt", DiffRow.Gap(0, hidden = 49))

            assertNotNull(viewModel.state.first { it.error != null }.error)
            viewModel.state.first { it.files.single().loadingGap == null }
            assertEquals(listOf<Int?>(49, null), viewModel.gaps())
        }

    @Test
    fun foldsViewedFiles() =
        runTest {
            viewedPaths = setOf("src/Line.kt")

            val state = viewModel(listOf("src/Line.kt", "src/Row.kt")).loaded()

            assertEquals(listOf(false, true), state.files.map { it.isOpen })
            assertEquals("1/2", state.progress)
        }

    @Test
    fun sendsViewedMark() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()

            viewModel.toggleViewed("src/Line.kt")
            // 応答を待たずに見た目を変える
            assertEquals(
                true to false,
                viewModel.state.value.files
                    .single()
                    .let { it.isViewed to it.isOpen },
            )
            viewModel.toggleViewed("src/Line.kt")

            assertEquals(
                false to true,
                viewModel.state.value.files
                    .single()
                    .let { it.isViewed to it.isOpen },
            )
        }

    @Test
    fun restoresViewedMarkWhenSendingFails() =
        runTest {
            viewStatus = HttpStatusCode.InternalServerError
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()

            viewModel.toggleViewed("src/Line.kt")

            val file =
                viewModel.state
                    .first { it.error != null }
                    .files
                    .single()
            assertEquals(false to true, file.isViewed to file.isOpen)
            assertTrue(viewRequests.single().let { "pull-1" in it && "src/Line.kt" in it })
        }

    @Test
    fun opensFoldsOfTarget() =
        runTest {
            viewedPaths = setOf("src/LineTest.kt")
            val viewModel = viewModel(listOf("src/Line.kt", "src/LineTest.kt"))
            viewModel.loaded()

            viewModel.show("src/LineTest.kt")

            val state = viewModel.state.value
            assertEquals("src/LineTest.kt", state.target)
            assertEquals(setOf(FileKind.Source, FileKind.Test), state.openKinds)
            assertEquals(listOf(true, true), state.files.map { it.isOpen })
        }

    @Test
    fun savesNoteOnSelectedLines() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()
            val lines =
                viewModel.state.value.files
                    .single()
                    .content.rows
                    .filterIsInstance<DiffRow.Line>()

            viewModel.selectLine("src/Line.kt", lines.first { it.text == "line 51" })
            viewModel.moveSelection(SelectionEdge.Last, 1)
            assertEquals(
                listOf("line 51", "line 52"),
                viewModel.state.value.selectionAnchor
                    ?.code,
            )
            viewModel.addNote(" ここを直して\n")

            val note =
                viewModel.state
                    .first { it.notes.isNotEmpty() }
                    .notes
                    .single()
            assertEquals("ここを直して", note.text)
            assertEquals("51–52", note.range)
            assertNull(viewModel.state.value.selection)
            // ほかの PR のコメントは見せない
            notes.update { it.add(PullRequestRef("toga4", "octavo", 43), "a.kt", noteAnchor, "別の PR") }
            assertEquals(listOf(note), viewModel.state.value.notes)

            viewModel.removeNote(note.id)
            viewModel.state.first { it.notes.isEmpty() }
            assertEquals(
                listOf("別の PR"),
                notes.state.value.items
                    .map { it.text },
            )
        }

    private val noteAnchor = NoteAnchor(Note.Side.After, 1, 1, listOf("a"))

    private suspend fun DiffViewModel.loaded() = state.first { !it.isLoading && it.files.isNotEmpty() }

    private fun DiffViewModel.gaps() =
        state.value.files
            .single()
            .content.rows
            .filterIsInstance<DiffRow.Gap>()
            .map { it.hidden }

    private suspend fun TestScope.viewModel(paths: List<String>): DiffViewModel {
        val engine =
            MockEngine { request ->
                val body = request.body.toByteArray().decodeToString()
                requests += request.url.encodedPath
                when {
                    "/contents/" in request.url.encodedPath -> {
                        if (contentStatus == HttpStatusCode.OK) {
                            respond((1..100).joinToString("\n") { "line $it" })
                        } else {
                            respondError(contentStatus)
                        }
                    }

                    request.url.encodedPath.endsWith("/files") -> {
                        respond(paths.joinToString(",", "[", "]", transform = ::patch))
                    }

                    "FileAsViewed" in body -> {
                        viewRequests += body
                        if (viewStatus == HttpStatusCode.OK) {
                            respond("""{"data": {"markFileAsViewed": {}}}""")
                        } else {
                            respondError(viewStatus)
                        }
                    }

                    "isGenerated" in body -> {
                        respond("""{"data": {"repository": {"object": {}}}}""")
                    }

                    else -> {
                        val nodes =
                            paths.joinToString {
                                val viewed = if (it in viewedPaths) "VIEWED" else "UNVIEWED"
                                """{"path": "$it", "changeType": "MODIFIED", "viewerViewedState": "$viewed"}"""
                            }
                        respond(
                            """{"data": {"repository": {"pullRequest": {
                                "id": "pull-1", "title": "題名", "headRefOid": "head", "baseRefOid": "base",
                                "changedFiles": ${paths.size}, "files": {"nodes": [$nodes]}
                            }}}}""",
                        )
                    }
                }
            }
        notes = JsonFile(FakeFileSystem(), "/data/notes.json".toPath(), Notes.serializer(), Notes())
        val session = Session(FakeTokenStore("token-1")).apply { restore() }
        val settings =
            JsonFile(FakeFileSystem(), "/data/display.json".toPath(), DisplaySettings.serializer(), DisplaySettings())
        return DiffViewModel(
            PullRequestRef("toga4", "octavo", 42),
            DiffApi(GitHubClient(engine, session)),
            settings,
            notes,
            UnconfinedTestDispatcher(testScheduler),
        )
    }

    /** 50 行目から 54 行目までの差分 */
    private fun patch(path: String) =
        """{"filename": "$path", "status": "modified", "additions": 1, "deletions": 1,
            "patch": "@@ -50,5 +50,5 @@\n line 50\n-old\n+line 51\n line 52\n line 53\n line 54"}"""
}
