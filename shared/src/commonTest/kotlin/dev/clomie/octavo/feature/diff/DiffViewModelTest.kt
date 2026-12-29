package dev.clomie.octavo.feature.diff

import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.checks.CauseApi
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.checks.checksResponse
import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.nodes
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DiffViewModelTest : ViewModelTest() {
    private val ref = PullRequestRef("toga4", "octavo", 42)
    private val requests = mutableListOf<String>()
    private val settings = savedFile(serializer<DisplaySettings>(), DisplaySettings())
    private val notes = savedFile(serializer<Notes>(), Notes())
    private var contentStatus = HttpStatusCode.OK
    private var viewStatus = HttpStatusCode.OK
    private var viewAnswer = """{"data": {"markFileAsViewed": {}}}"""
    private var viewedPaths = emptySet<String>()
    private var initialTarget: DiffPosition? = null

    /** PR の最新のコミット */
    private var head = "head"

    /** 差分を問い合わせたときの HTTP の状態 */
    private var patchStatus = HttpStatusCode.OK
    private val viewRequests = Channel<String>(Channel.UNLIMITED)

    /** ファイルの中身を問い合わせても、完了するまで応答を返さない */
    private var contentResponse = CompletableDeferred(Unit)

    /** 確認済みを送っても、完了するまで応答を返さない */
    private var viewResponse = CompletableDeferred(Unit)

    @Test
    fun opensOnlySourceFilesAtFirst() =
        runTest {
            val state = viewModel(listOf("src/LineTest.kt", "src/Line.kt")).loaded()

            assertEquals(setOf(FileKind.Source), state.openKinds)
        }

    /** 先に読んだ差分は、開く前に push があれば読み直す。開いた後は、読んでいる位置を消さないように、利用者に任せる */
    @Test
    fun followsLatestCommitUntilOpened() =
        runTest {
            val viewModel = viewModel(listOf("a.kt"))
            assertEquals("head", viewModel.loaded().headCommit)

            head = "next"
            viewModel.follow("next")
            runCurrent()
            assertEquals("next", viewModel.state.value.headCommit)

            viewModel.open()
            head = "last"
            viewModel.follow("last")
            runCurrent()
            assertEquals("next", viewModel.state.value.headCommit)
        }

    /** 先に読んだときに通信が切れていても、開いたときに読み直す */
    @Test
    fun readsAgainWhenOpenedAfterFailure() =
        runTest {
            patchStatus = HttpStatusCode.BadGateway
            val viewModel = viewModel(listOf("a.kt"))
            runCurrent()
            assertNotNull(viewModel.state.value.progress.error)

            patchStatus = HttpStatusCode.OK
            viewModel.open()
            runCurrent()

            assertNull(viewModel.state.value.progress.error)
            assertEquals(
                listOf("a.kt"),
                viewModel.state.value.files
                    .map { it.file.path },
            )
        }

    /** 途中のコミットの差分には、行番号の違う PR 全体へのコメントを見せず、行を押しても選ばない */
    @Test
    fun showsCommitWithoutNotes() =
        runTest {
            notes.update {
                it.add(ref, "head", "src/Line.kt", NoteAnchor(DiffSide.After, 50, 50, listOf("line 50")), "直して")
            }

            val viewModel =
                viewModel(listOf("src/Line.kt"), DiffSubject.Commit(ref.repository, sha = "abc1234", pull = ref))
            val state = viewModel.loaded()
            val row =
                state.files
                    .single()
                    .content.rows
                    .firstNotNullOf { it as? DiffRow.Line }
            viewModel.perform(NoteAction.SelectLine("src/Line.kt", row))

            assertEquals("行の色を切り出す", state.title)
            assertEquals(emptyList(), viewModel.state.value.notes)
            assertNull(viewModel.state.value.selection)
            assertFalse(state.canMark)
            assertEquals("1", state.viewedCount)
            assertEquals("https://github.com/toga4/octavo/pull/42/commits/abc1234", state.subject.url)
        }

    /** 2 つの版の比較では、比べたコミットと、ファイルが欠けていることも見せる */
    @Test
    fun showsComparison() =
        runTest {
            val paths = List(300) { "src/File$it.kt" }

            val state = viewModel(paths, DiffSubject.Comparison(ref.repository, "v1", "v2")).loaded()

            assertEquals(listOf(ComparedCommit("abc1234", "行の色を切り出す")), state.comparison?.commits)
            assertEquals("abc1234", state.headCommit)
            assertTrue(state.isCut)
            assertFalse(state.canMark)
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

            viewModel.perform(DiffAction.Reveal("src/Line.kt", DiffRow.Gap(0, hidden = 49)))
            viewModel.state.first { it.files.single().loadingGap == null }
            // 終わりの行数も分かる
            assertEquals(listOf<Int?>(29, 46), viewModel.gaps())

            viewModel.perform(DiffAction.Reveal("src/Line.kt", DiffRow.Gap(0, hidden = 29)))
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

            viewModel.perform(DiffAction.Reveal("src/Line.kt", DiffRow.Gap(0, hidden = 49)))

            assertNotNull(
                viewModel.state
                    .first { it.progress.error != null }
                    .progress.error,
            )
            viewModel.state.first { it.files.single().loadingGap == null }
            assertEquals(listOf<Int?>(49, null), viewModel.gaps())
        }

    @Test
    fun foldsViewedFiles() =
        runTest {
            viewedPaths = setOf("src/Line.kt")

            val state = viewModel(listOf("src/Line.kt", "src/Row.kt")).loaded()

            assertEquals(listOf(false, true), state.files.map { it.isOpen })
            assertEquals("1/2", state.viewedCount)
        }

    @Test
    fun sendsViewedMarksInOrder() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()
            viewResponse = CompletableDeferred()

            // 応答を待たずに見た目を変える
            viewModel.perform(DiffAction.ToggleViewed("src/Line.kt"))
            assertEquals(true to false, viewModel.viewedToOpen())
            runCurrent()
            viewModel.perform(DiffAction.ToggleViewed("src/Line.kt"))
            assertEquals(false to true, viewModel.viewedToOpen())

            assertTrue("unmarkFileAsViewed" !in viewRequests.receive())
            assertTrue(viewRequests.isEmpty)
            viewResponse.complete(Unit)
            assertTrue("unmarkFileAsViewed" in viewRequests.receive())
        }

    @Test
    fun restoresViewedMarkWhenSendingFails() =
        runTest {
            viewStatus = HttpStatusCode.InternalServerError
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()

            viewModel.perform(DiffAction.ToggleViewed("src/Line.kt"))

            viewModel.state.first { it.progress.error != null }
            assertEquals(false to true, viewModel.viewedToOpen())
            assertTrue(viewRequests.receive().let { "pull-1" in it && "src/Line.kt" in it })
        }

    @Test
    fun restoresViewedMarkWhenGitHubRefuses() =
        runTest {
            viewAnswer = """{"data": {"markFileAsViewed": null}, "errors": [{"message": "no access"}]}"""
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()

            viewModel.perform(DiffAction.ToggleViewed("src/Line.kt"))

            assertEquals(
                "no access",
                viewModel.state
                    .first { it.progress.error != null }
                    .progress.error,
            )
            assertEquals(false to true, viewModel.viewedToOpen())
        }

    @Test
    fun discardsLinesReadForPreviousDiff() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()
            contentResponse = CompletableDeferred()
            val jobs = viewModel.viewModelScope.coroutineContext.job.children
            val running = jobs.toSet()
            viewModel.perform(DiffAction.Reveal("src/Line.kt", DiffRow.Gap(0, hidden = 49)))
            val reading = jobs.single { it !in running }

            // 行を読んでいる間に、差分を読み直す
            viewModel.perform(DiffAction.Load)
            viewModel.loaded()
            contentResponse.complete(Unit)
            reading.join()

            assertEquals(listOf<Int?>(49, null), viewModel.gaps())
            assertNull(viewModel.state.value.progress.error)
        }

    @Test
    fun matchesGitHubWhenSendingFailsAfterSecondToggle() =
        runTest {
            viewStatus = HttpStatusCode.InternalServerError
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()
            viewResponse = CompletableDeferred()

            viewModel.perform(DiffAction.ToggleViewed("src/Line.kt"))
            runCurrent()
            viewModel.perform(DiffAction.ToggleViewed("src/Line.kt"))
            viewResponse.complete(Unit)
            viewModel.state.first { it.progress.error != null }
            assertEquals(false to true, viewModel.viewedToOpen())

            // 1 つ目が失敗すると GitHub の状態は初めのままなので、2 つ目は送らない
            viewModel.perform(DiffAction.ToggleViewed("src/Line.kt"))
            repeat(2) { assertTrue("unmarkFileAsViewed" !in viewRequests.receive()) }
        }

    @Test
    fun opensFoldsOfTarget() =
        runTest {
            viewedPaths = setOf("src/LineTest.kt")
            val viewModel = viewModel(listOf("src/Line.kt", "src/LineTest.kt"))
            viewModel.loaded()

            viewModel.perform(DiffAction.Show(DiffPosition("src/LineTest.kt")))

            val state = viewModel.state.value
            assertEquals(DiffPosition("src/LineTest.kt"), state.target)
            assertEquals(setOf(FileKind.Source, FileKind.Test), state.openKinds)
            assertEquals(listOf(true, true), state.files.map { it.isOpen })
        }

    /** 画面に並ぶ順に探し、閉じたファイルの中で見つけたら、そこへ移るときに開く */
    @Test
    fun findsInFoldedFiles() =
        runTest {
            val viewModel = viewModel(listOf("src/LineTest.kt", "src/Line.kt"))
            viewModel.loaded()

            viewModel.perform(DiffAction.Find(FindAction.Search("LINE 51")))
            val found = viewModel.state.first { it.found.isDone }.found
            assertEquals(listOf("src/Line.kt", "src/LineTest.kt"), found.hits.map { it.place.path })
            assertEquals(RowPlace("src/Line.kt", "null-51"), found.shown?.place)
            assertEquals(setOf(FileKind.Source), viewModel.state.value.openKinds)

            viewModel.perform(DiffAction.Find(FindAction.Move(1)))
            assertEquals(setOf(FileKind.Source, FileKind.Test), viewModel.state.value.openKinds)
        }

    /** 見ている行から後ろの、最初の 1 つから見せる */
    @Test
    fun findsFromTopOfScreen() =
        runTest {
            val viewModel = viewModel(listOf("src/A.kt", "src/B.kt"))
            viewModel.loaded()

            for ((top, first) in listOf(null to 0, RowPlace("src/A.kt", "52-52") to 2, RowPlace("src/B.kt") to 5)) {
                viewModel.perform(DiffAction.ShowTop(top))
                viewModel.perform(DiffAction.Find(FindAction.Search("line")))
                assertEquals(
                    first,
                    viewModel.state
                        .first { it.found.isDone }
                        .found.current,
                )
                viewModel.perform(DiffAction.Find(FindAction.Close))
            }
        }

    /** 省いた行を開くと、その中も探す。見せている所は動かさない */
    @Test
    fun findsInRevealedLines() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            viewModel.loaded()
            viewModel.perform(DiffAction.Find(FindAction.Search("line 5")))
            val before = viewModel.state.first { it.found.isDone }.found

            viewModel.perform(DiffAction.Reveal("src/Line.kt", DiffRow.Gap(1, hidden = null)))
            val after = viewModel.state.first { it.found.hits.size > before.hits.size }.found

            assertEquals(before.shown to before.serial, after.shown to after.serial)
        }

    /** 読んでいない差分があれば、見つけた数に「+」を付ける */
    @Test
    fun tellsUnreadFiles() {
        val file = DiffFile("a.bin", null, FileKind.Source, 0, 0, DiffFile.Change.Modified, hunks = null)
        val state = DiffUiState(DiffSubject.Pull(ref))

        fun with(file: DiffFile) = state.copy(files = listOf(DiffFileState(file, DiffRowList(emptyList()))))
        assertFalse(state.hasUnread)
        assertFalse(with(file.copy(hunks = emptyList())).hasUnread)
        assertFalse(with(file.copy(path = "a.png")).hasUnread)
        assertTrue(with(file).hasUnread)
        assertTrue(state.copy(omittedFiles = 1).hasUnread)
    }

    @Test
    fun savesNoteOnSelectedLines() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            val file = viewModel.loaded().files.single()
            val line = file.content.rows.first { it is DiffRow.Line && it.code.text == "line 51" } as DiffRow.Line

            viewModel.perform(NoteAction.SelectLine("src/Line.kt", line))
            val next = file.content.rows.first { it is DiffRow.Line && it.code.text == "line 52" }
            viewModel.perform(NoteAction.MoveSelection(SelectionEdge.Last, next.key))
            assertEquals(
                listOf("line 51", "line 52"),
                viewModel.state.value.selectionAnchor
                    ?.code,
            )
            viewModel.perform(NoteAction.Add(" ここを直して\n"))

            val state = viewModel.state.first { it.notes.isNotEmpty() }
            val note = state.notes.single()
            assertEquals("ここを直して", note.text)
            assertEquals("51–52", note.range)
            // どう直ったかを後から比べられるように、見ていたコミットを残す
            assertEquals("head", note.commit)
            assertNull(state.selection)
        }

    @Test
    fun keepsSelectionWhenSavingNoteFails() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            val line =
                viewModel
                    .loaded()
                    .files
                    .single()
                    .content.rows
                    .filterIsInstance<DiffRow.Line>()
                    .first()
            viewModel.perform(NoteAction.SelectLine("src/Line.kt", line))
            // ディレクトリを作る場所に、ファイルがある
            fileSystem.write("/data".toPath()) {}

            viewModel.perform(NoteAction.Add("ここを直して"))

            val state = viewModel.state.first { it.progress.error != null }
            assertFalse(state.isSavingNote)
            assertEquals("Can't save to this device", state.progress.error)
            assertNotNull(state.selection)
            assertFalse(state.isNoteSaved)
            assertEquals(emptyList(), notes.state.value.items)
        }

    @Test
    fun tellsDraftToClearAfterSavingNote() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            val line =
                viewModel
                    .loaded()
                    .files
                    .single()
                    .content.rows
                    .filterIsInstance<DiffRow.Line>()
                    .first()
            viewModel.perform(NoteAction.SelectLine("src/Line.kt", line))

            viewModel.perform(NoteAction.Add("ここを直して"))

            val saved = viewModel.state.first { it.isNoteSaved }
            assertNull(saved.selection)
            viewModel.perform(NoteAction.DraftCleared)
            assertFalse(viewModel.state.value.isNoteSaved)
        }

    @Test
    fun savesOnlyNotesWithText() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            val line =
                viewModel
                    .loaded()
                    .files
                    .single()
                    .content.rows
                    .filterIsInstance<DiffRow.Line>()
                    .first()
            viewModel.perform(NoteAction.SelectLine("src/Line.kt", line))

            viewModel.perform(NoteAction.Add(" \n\t"))

            assertFalse(viewModel.state.value.isSavingNote)
            assertNotNull(viewModel.state.value.selection)
            assertEquals(emptyList(), notes.state.value.items)
        }

    @Test
    fun ignoresAddWhileSavingNote() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            val line =
                viewModel
                    .loaded()
                    .files
                    .single()
                    .content.rows
                    .filterIsInstance<DiffRow.Line>()
                    .first()
            viewModel.perform(NoteAction.SelectLine("src/Line.kt", line))

            viewModel.perform(NoteAction.Add("1 つ目"))
            viewModel.perform(NoteAction.Add("2 つ目"))

            viewModel.state.first { it.isNoteSaved }
            assertEquals(
                listOf("1 つ目"),
                notes.state.value.items
                    .map { it.text },
            )
        }

    @Test
    fun showsAndRemovesNotesOfThisPull() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            val anchor = NoteAnchor(DiffSide.After, 1, 1, listOf("a"))
            notes.update { it.add(ref, "head", "a.kt", anchor, "この PR") }
            notes.update { it.add(PullRequestRef("toga4", "octavo", 43), "head", "a.kt", anchor, "別の PR") }
            val note =
                viewModel.state
                    .first { it.notes.isNotEmpty() }
                    .notes
                    .single()
            assertEquals("この PR", note.text)

            viewModel.perform(NoteAction.Remove(note.id))

            viewModel.state.first { it.notes.isEmpty() }
            assertEquals(
                listOf("別の PR"),
                notes.state.value.items
                    .map { it.text },
            )
        }

    @Test
    fun findsFailuresToHandWithNotes() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))
            assertEquals(emptyList(), viewModel.loaded().failures)

            viewModel.perform(NoteAction.FindFailures)

            val failure =
                viewModel.state
                    .first { it.failures.isNotEmpty() }
                    .failures
                    .single()
            assertEquals("lint" to listOf("長すぎる"), failure.name to failure.excerpt)
        }

    /** 会話を隠したことは、次に開いた差分でも保つ */
    @Test
    fun keepsWhetherTalksAreShown() =
        runTest {
            val viewModel = viewModel(listOf("a.kt"))
            val _ = viewModel.loaded()

            viewModel.perform(DiffAction.ShowTalks(isShown = false))
            val _ = viewModel.state.first { !it.display.showsTalks }

            assertEquals(
                false,
                viewModel(listOf("b.kt"))
                    .loaded()
                    .display.showsTalks,
            )
        }

    /** 最後に選んだ見せ方を、次に開いた差分でも使う */
    @Test
    fun remembersFileTree() =
        runTest {
            val viewModel = viewModel(listOf("a.kt"))
            val _ = viewModel.loaded()

            viewModel.perform(DiffAction.ShowFileTree(isShown = false))
            val _ = viewModel.state.first { !it.display.showsFileTree }

            assertEquals(
                false,
                viewModel(listOf("b.kt"))
                    .loaded()
                    .display.showsFileTree,
            )
        }

    @Test
    fun opensAtInitialTarget() =
        runTest {
            viewedPaths = setOf("src/LineTest.kt")
            initialTarget = DiffPosition("src/LineTest.kt", DiffSide.After, 51)
            val viewModel = viewModel(listOf("src/Line.kt", "src/LineTest.kt"))

            val state = viewModel.loaded()

            assertEquals(initialTarget, state.target)
            assertEquals(listOf(true, true), state.files.map { it.isOpen })
            // 読み直したときは、見ている位置から動かさない
            viewModel.perform(DiffAction.TargetShown)
            viewModel.perform(DiffAction.Load)
            assertNull(viewModel.loaded().target)
        }

    /** 差分を読んでいる間に頼まれた場所へは、読み終えてから移る */
    @Test
    fun showsTargetAskedWhileLoading() =
        runTest {
            val target = DiffPosition("src/Line.kt", DiffSide.After, 51)
            val viewModel = viewModel(listOf("src/Line.kt"))
            assertEquals(emptyList(), viewModel.state.value.files)

            viewModel.perform(DiffAction.Show(target))

            assertEquals(target, viewModel.loaded().target)
        }

    /** リンクが指すファイルを開いて移り、続く行に印を付ける。追加した行と削除した行をまたいでもよい */
    @Test
    fun showsLinkedLines() =
        runTest {
            viewedPaths = setOf("README.md")
            val viewModel = viewModel(listOf("src/Line.kt", "README.md"))
            val before = DiffAnchor.Line(DiffSide.Before, 51)

            viewModel.perform(DiffAction.ShowLinked(DiffAnchor(README, before, DiffAnchor.Line(DiffSide.After, 52))))

            val state = viewModel.loaded()
            assertEquals(DiffPosition("README.md", DiffSide.Before, 51), state.target)
            assertEquals(LineSelection("README.md", "51-null", "52-52"), state.linked)
            assertEquals(listOf(true, true), state.files.map { it.isOpen })

            // 省いた所にある行なら、ファイルの見出しへ移る
            viewModel.perform(DiffAction.ShowLinked(DiffAnchor(README, DiffAnchor.Line(DiffSide.After, 1))))
            assertNull(viewModel.state.value.linked)
        }

    /** 差分に無いファイルを指していれば、先頭から見せる */
    @Test
    fun ignoresLinkToMissingFile() =
        runTest {
            val viewModel = viewModel(listOf("src/Line.kt"))

            viewModel.perform(DiffAction.ShowLinked(DiffAnchor(README)))

            assertNull(viewModel.loaded().target)
        }

    /** 読み終わるまで待つ */
    @IgnorableReturnValue
    private suspend fun DiffViewModel.loaded() = state.first { !it.progress.isLoading && it.files.isNotEmpty() }

    private fun DiffViewModel.viewedToOpen() =
        state.value.files
            .single()
            .let { it.isViewed to it.isOpen }

    private fun DiffViewModel.gaps() =
        state.value.files
            .single()
            .content.rows
            .filterIsInstance<DiffRow.Gap>()
            .map { it.hidden }

    private suspend fun TestScope.viewModel(
        paths: List<String>,
        subject: DiffSubject = DiffSubject.Pull(ref),
    ): DiffViewModel {
        val engine =
            testEngine { request ->
                val body = request.body.toByteArray().decodeToString()
                requests += request.url.encodedPath
                val failure = failureAnswer(request.url.encodedPath, body)
                when {
                    failure != null -> {
                        respond(failure)
                    }

                    "/contents/" in request.url.encodedPath -> {
                        contentResponse.await()
                        if (contentStatus == HttpStatusCode.OK) {
                            respond((1..100).joinToString("\n") { "line $it" })
                        } else {
                            respondError(contentStatus)
                        }
                    }

                    "/compare/" in request.url.encodedPath -> {
                        respond(comparisonAnswer(paths))
                    }

                    "/commits/" in request.url.encodedPath -> {
                        respond(commitAnswer(paths))
                    }

                    request.url.encodedPath.endsWith("/files") -> {
                        respond(paths.joinToString(",", "[", "]", transform = ::patch), patchStatus)
                    }

                    "FileAsViewed" in body -> {
                        viewRequests.send(body)
                        viewResponse.await()
                        if (viewStatus == HttpStatusCode.OK) {
                            respond(viewAnswer)
                        } else {
                            respondError(viewStatus)
                        }
                    }

                    "isGenerated" in body -> {
                        respond("""{"data": {"repository": {"object": {}}}}""")
                    }

                    else -> {
                        respond(pullAnswer(paths))
                    }
                }
            }
        val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
        val gitHub = GitHubClient(engine, session)
        return DiffViewModel(
            subject,
            DiffApi(gitHub),
            settings,
            NoteTools(
                notes,
                ChecksApi(gitHub, CauseApi(gitHub, UnconfinedTestDispatcher(testScheduler))),
                PeopleApi(gitHub),
            ),
            initialAction = initialTarget?.let { DiffAction.Show(it) },
            computation = UnconfinedTestDispatcher(testScheduler),
        )
    }

    private fun commitAnswer(paths: List<String>) =
        """{"sha": "abc1234", "node_id": "commit-1", "commit": {"message": "行の色を切り出す"},
            "parents": [], "files": [${paths.joinToString(transform = ::patch)}]}"""

    private fun comparisonAnswer(paths: List<String>): String {
        val commit = """{"sha": "abc1234", "commit": {"message": "行の色を切り出す"}}"""
        return """{"merge_base_commit": $commit, "total_commits": 1, "commits": [$commit],
            "files": [${paths.joinToString(transform = ::patch)}]}"""
    }

    private fun pullAnswer(paths: List<String>): String {
        val files =
            paths.map {
                val viewed = if (it in viewedPaths) "VIEWED" else "UNVIEWED"
                """{"path": "$it", "viewerViewedState": "$viewed"}"""
            }
        return """{"data": {"repository": {"pullRequest": {
            "id": "pull-1", "title": "Title", "headRefOid": "$head", "baseRefOid": "base", "baseRefName": "main", "viewerDidAuthor": true,
            "changedFiles": ${paths.size}, "files": ${nodes(*files.toTypedArray())}
        }}}}"""
    }

    /** 失敗したチェックと、その原因を読む問い合わせへの応答 */
    private fun failureAnswer(
        path: String,
        body: String,
    ): String? =
        when {
            "oid statusCheckRollup" in body -> {
                checksResponse(job("lint", "FAILURE", jobId = 11))
            }

            path.endsWith("/annotations") -> {
                """[{"path": "a.kt", "annotation_level": "failure", "message": "長すぎる"}]"""
            }

            else -> {
                null
            }
        }

    /** 50 行目から 54 行目までの差分 */
    private fun patch(path: String) =
        """{"filename": "$path", "status": "modified", "additions": 1, "deletions": 1,
            "patch": "@@ -50,5 +50,5 @@\n line 50\n-old\n+line 51\n line 52\n line 53\n line 54"}"""

    private companion object {
        /** `README.md` の SHA-256 */
        const val README = "b335630551682c19a781afebcf4d07bf978fb1f8ac04c6bf87428ed5106870f5"
    }
}
