package dev.clomie.octavo.feature.file

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.code.CodeHit
import dev.clomie.octavo.core.code.CodeSpot
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.find.Hit
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FileViewModelTest : ViewModelTest() {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val settings = savedFile(serializer<DisplaySettings>(), DisplaySettings())
    private var blob = blob("fun a() = 1\n\tb()\nc\n")

    private var tag = "null"

    /** 書き込めるかと、版がブランチかを決める項目 */
    private var access = ""

    /** 内容を読んだコミットの ID */
    private val askedCommits = mutableListOf<String>()
    private var isInParent = true

    /** コード検索を使った回数 */
    private var searches = 0

    /** 送った REST の要求の、読む形 */
    private val rest = mutableListOf<String>()

    @Test
    fun showsLines() =
        runTest {
            val state = loadedViewModel("src/a.kt").state.value

            assertEquals("main", state.place.revision)
            assertEquals(FileView.Source, state.view)
            assertEquals(
                listOf("fun a() = 1", "\tb()", "c"),
                state.file
                    ?.code
                    ?.lines
                    ?.map { it.source },
            )
            assertEquals(11, state.file?.code?.maxColumns)
            assertEquals(false, state.hasViews)
            assertEquals(emptyList(), rest)
        }

    @Test
    fun showsTagMark() =
        runTest {
            assertEquals(
                Glyph.Branch,
                loadedViewModel("src/a.kt")
                    .state.value.revision
                    ?.glyph,
            )
            tag = """{"name": "main"}"""

            assertEquals(
                Glyph.Tag,
                loadedViewModel("src/a.kt")
                    .state.value.revision
                    ?.glyph,
            )
        }

    /** 1 行を押し、もう 1 行を押すと、間の行をすべて選ぶ。URL は、後で変わらないようにコミットを指す */
    @Test
    fun selectsLines() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")

            viewModel.perform(FileAction.SelectLine(3))
            assertEquals(LineRange(3), viewModel.state.value.selection)
            viewModel.perform(FileAction.SelectLine(2))

            val state = viewModel.state.value
            assertEquals(LineRange(2, 3), state.selection)
            assertEquals("https://github.com/toga4/octavo/blob/c0ffee/src/a.kt#L2-L3", state.permalink())
            assertEquals("https://github.com/toga4/octavo/blob/main/src/a.kt#L2-L3", state.branchLink())
            // コミットを見ているときは、どちらも同じ URL になる
            val commit = "0123456789abcdef0123456789abcdef01234567"
            assertNull(state.copy(place = state.place.copy(revision = commit)).branchLink())
            // 画面ではタブを空白に広げるが、コピーするコードは元のままにする
            assertEquals("\tb()\nc", state.selectedCode())

            viewModel.perform(FileAction.SelectLine(1))
            assertEquals(LineRange(1), viewModel.state.value.selection)
            viewModel.perform(FileAction.SelectLine(1))
            assertNull(viewModel.state.value.selection)
        }

    @Test
    fun showsDocumentFirst() =
        runTest {
            val viewModel = loadedViewModel("docs/a.md")

            assertEquals(FileView.Preview, viewModel.state.value.view)
            assertEquals(
                1,
                viewModel.state.value.document
                    ?.blocks
                    ?.size,
            )
            assertEquals(listOf("application/vnd.github.html+json"), rest)
            // 元の文と行き来しても、読み直さない
            viewModel.perform(FileAction.SelectView(FileView.Source))
            viewModel.perform(FileAction.SelectView(FileView.Preview))
            advanceUntilIdle()
            assertEquals(1, rest.size)
        }

    /** 行を指す URL からは、その行のある元の文を開く */
    @Test
    fun showsLinkedLinesOfDocument() =
        runTest {
            val viewModel = loadedViewModel("docs/a.md", LineRange(2, 3))

            val state = viewModel.state.value
            assertEquals(FileView.Source, state.view)
            assertEquals(LineRange(2, 3), state.selection)
            assertEquals(2, state.target)
            assertEquals(emptyList(), rest)
            viewModel.perform(FileAction.TargetShown)
            assertNull(viewModel.state.value.target)
        }

    @Test
    fun showsImage() =
        runTest {
            blob = """{"byteSize": 200, "isTruncated": false, "text": null}"""

            val state = loadedViewModel("a b.png").state.value

            assertEquals(FileView.Preview, state.view)
            assertEquals("https://github.com/toga4/octavo/raw/c0ffee/a%20b.png", state.file?.imageUrl)
            // 文が無いため、切り替えない
            assertEquals(false, state.hasViews)
        }

    /** GraphQL が途中で切った文は、REST API で全体を読み直す */
    @Test
    fun readsWholeLongFile() =
        runTest {
            blob = """{"byteSize": 600000, "isTruncated": true, "text": "a"}"""

            val state = loadedViewModel("src/a.kt").state.value

            assertEquals(
                2,
                state.file
                    ?.code
                    ?.lines
                    ?.size,
            )
            assertEquals(listOf("application/vnd.github.raw+json"), rest)
        }

    /** 画面に並べられない大きさなら読まず、ブラウザで開けるように、開いたことにする */
    @Test
    fun leavesHugeFile() =
        runTest {
            blob = """{"byteSize": 60000000, "isTruncated": true, "text": "a"}"""

            val state = loadedViewModel("src/a.kt").state.value

            assertNotNull(state.file)
            assertNull(state.file.code)
            assertEquals(emptyList(), rest)
        }

    @Test
    fun findsFolder() =
        runTest {
            blob = "{}"

            val state = loadedViewModel("docs").state.value

            assertEquals(CodePlace(octavo, "main", "docs"), state.folder)
            assertNull(state.file)
        }

    /** 画面に見えている行を変えたコミットだけを読む */
    @Test
    fun showsBlame() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")
            viewModel.perform(FileAction.ShowLines(listOf(1, 2)))
            advanceUntilIdle()
            assertEquals(emptyList(), askedCommits)

            viewModel.perform(FileAction.SelectView(FileView.Blame))
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("a1", state.blame?.at(2)?.sha)
            assertEquals(setOf("C_a1"), state.commits.keys)
            assertEquals("https://github.com/toga4/octavo/blame/main/src/a.kt", state.webUrl)
            viewModel.perform(FileAction.ShowLines(listOf(2, 3)))
            advanceUntilIdle()
            assertEquals(setOf("C_a1", "C_b2"), viewModel.state.value.commits.keys)
            assertEquals(listOf("C_a1", "C_b2"), askedCommits)
        }

    /** 元の文を見ている間は、送ってもコミットを読まない。blame に戻したら、見えている行の分を読む */
    @Test
    fun readsCommitsOnlyForBlame() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")
            viewModel.perform(FileAction.ShowLines(listOf(1)))
            viewModel.perform(FileAction.SelectView(FileView.Blame))
            advanceUntilIdle()

            viewModel.perform(FileAction.SelectView(FileView.Source))
            viewModel.perform(FileAction.ShowLines(listOf(3)))
            advanceUntilIdle()
            assertEquals(listOf("C_a1"), askedCommits)

            viewModel.perform(FileAction.SelectView(FileView.Blame))
            advanceUntilIdle()
            assertEquals(listOf("C_a1", "C_b2"), askedCommits)
        }

    /** 前の時点は別のファイルとして開き、戻ると今の行に戻れるようにする */
    @Test
    fun opensFileBeforeCommit() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")
            viewModel.perform(FileAction.SelectView(FileView.Blame))
            viewModel.perform(FileAction.ShowLines(listOf(1, 2, 3)))
            advanceUntilIdle()
            val range =
                assertNotNull(
                    viewModel.state.value.blame
                        ?.at(3),
                )

            viewModel.perform(FileAction.OpenBefore(range))
            advanceUntilIdle()

            val place = CodePlace(octavo, "b20", "src/a.kt")
            assertEquals(FileStart(place, "b20", isBlame = true, line = 3), viewModel.state.value.next)
            viewModel.perform(FileAction.NextOpened)
            assertNull(viewModel.state.value.next)
        }

    /** ファイルを作ったコミットでは、押した後に理由を見せ、もう一度押せないようにする */
    @Test
    fun tellsCreationOfFile() =
        runTest {
            isInParent = false
            val viewModel = loadedViewModel("src/a.kt")
            viewModel.perform(FileAction.SelectView(FileView.Blame))
            viewModel.perform(FileAction.ShowLines(listOf(1)))
            advanceUntilIdle()

            viewModel.perform(
                FileAction.OpenBefore(
                    assertNotNull(
                        viewModel.state.value.blame
                            ?.at(1),
                    ),
                ),
            )
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("This file does not exist before this commit", state.progress.error)
            assertNull(state.next)
            assertNull(state.commits.getValue("C_a1").parent)
        }

    /** 同じファイルの行はすぐに見せ、ほかのファイルの行は、見つけてから足す。同じ名前は、探し直さない */
    @Test
    fun findsUsages() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")

            viewModel.perform(FileAction.FindUsages("b", number = 1))
            val first = assertNotNull(viewModel.state.value.usages)
            assertTrue(first.isSearching)
            assertEquals(listOf("src/a.kt"), first.found.map { it.path })
            advanceUntilIdle()

            val found = assertNotNull(viewModel.state.value.usages)
            assertEquals(false, found.isSearching)
            assertEquals(listOf("src/b.kt"), found.definitions.map { it.path })
            assertEquals(1, searches)
            viewModel.perform(FileAction.CloseUsages)
            assertNull(viewModel.state.value.name)
            viewModel.perform(FileAction.FindUsages("b", number = 1))
            advanceUntilIdle()
            assertEquals(found, viewModel.state.value.usages)
            assertEquals(1, searches)
        }

    /** 別のファイルも、見ているコミットの時点で開く */
    @Test
    fun opensUsage() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")
            viewModel.perform(FileAction.FindUsages("b", number = 1))
            advanceUntilIdle()
            val definition = assertNotNull(viewModel.state.value.usages).definitions.single()

            viewModel.perform(FileAction.OpenUsage(definition))

            val state = viewModel.state.value
            val place = CodePlace(octavo, "main", "src/b.kt")
            assertEquals(FileStart(place, state.file?.commit, line = 1, name = "b"), state.next)
            // 戻ったときに、一覧の続きを見られる
            assertNotNull(state.usages)
        }

    /** 差分で選んだ名前から開く */
    @Test
    fun showsUsagesFromStart() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt", name = "b")

            val state = viewModel.state.value
            assertEquals("b", state.name)
            val usages = assertNotNull(state.usages)
            assertEquals(1, usages.definitions.size)
            assertEquals(2, usages.number)
        }

    /** 行を選んだら、一覧を閉じ、途中の検索もやめる */
    @Test
    fun closesUsagesBySelectingLine() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")
            viewModel.perform(FileAction.FindUsages("b", number = 1))

            viewModel.perform(FileAction.SelectLine(2))
            advanceUntilIdle()

            assertNull(viewModel.state.value.usages)
            assertEquals(LineRange(2), viewModel.state.value.selection)
        }

    /** 長い行の見せ方は、次に開くファイルでも使う */
    @Test
    fun keepsLineDisplay() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt")

            viewModel.perform(FileAction.SelectLineDisplay(LineDisplay.Scroll))
            viewModel.perform(FileAction.SetCodeSize(13))
            advanceUntilIdle()

            assertEquals(
                DisplaySettings(fileDisplay = LineDisplay.Scroll, codeSize = 13),
                viewModel.state.value.display,
            )
            assertEquals(DisplaySettings(fileDisplay = LineDisplay.Scroll, codeSize = 13), settings.state.value)
        }

    /** 見ている行から後ろの、最初の 1 つから見せる。文書の表示に替えると、検索を閉じる */
    @Test
    fun findsFromVisibleLine() =
        runTest {
            blob = blob("b\na b\nc\nb b\n")
            val viewModel = loadedViewModel("src/a.md")
            viewModel.perform(FileAction.SelectView(FileView.Source))
            viewModel.perform(FileAction.ShowLines(listOf(3, 4)))

            viewModel.perform(FileAction.Find(FindAction.Search("B")))
            advanceUntilIdle()

            val found = viewModel.state.value.found
            assertEquals(listOf(Hit(1, 0..0), Hit(2, 2..2), Hit(4, 0..0), Hit(4, 2..2)), found.hits)
            assertEquals(Hit(4, 0..0), found.shown)

            viewModel.perform(FileAction.SelectView(FileView.Preview))
            assertFalse(viewModel.state.value.found.isOpen)
        }

    /** 検索で見つけた所を探し、その行まで送る。文書でも、元の文を見せる */
    @Test
    fun showsHit() =
        runTest {
            blob = blob("a\nb\nab\n")

            val state = loadedViewModel("src/a.md", hit = CodeHit("b\nab", start = 3, end = 4)).state.value

            assertEquals(FileView.Source, state.view)
            assertEquals(3, state.target)
            assertEquals(CodeSpot(3, 1..1), state.spot)
        }

    /** ブランチを見ていて、書き込めるときだけ、行を直せる */
    @Test
    fun editsOnlyWritableBranch() =
        runTest {
            assertEquals(
                false,
                loadedViewModel("src/a.kt")
                    .state.value.file
                    ?.canCommit,
            )

            access = """, "viewerPermission": "WRITE", "isArchived": false, "branch0": {"name": "main"}"""
            val file = loadedViewModel("src/a.kt").state.value.file
            assertEquals(true to true, file?.canCommit to file?.isDefaultBranch)

            for (other in listOf(
                """, "viewerPermission": "READ", "isArchived": false, "branch0": {"name": "main"}""",
                """, "viewerPermission": "ADMIN", "isArchived": true, "branch0": {"name": "main"}""",
                """, "viewerPermission": "ADMIN", "isArchived": false, "branch0": null""",
            )) {
                access = other
                assertEquals(
                    false,
                    loadedViewModel("src/a.kt")
                        .state.value.file
                        ?.canCommit,
                )
            }
        }

    /** 行を直してコミットしたら、そのコミットの内容に入れ替え、選んだ行を外す */
    @Test
    fun showsCommittedFile() =
        runTest {
            val viewModel = loadedViewModel("src/a.kt", lines = LineRange(1))
            viewModel.perform(FileAction.SelectView(FileView.Blame))
            advanceUntilIdle()
            blob = blob("fun b() = 1\n")

            viewModel.showCommitted("c0ffee2")
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("fun b() = 1", state.file?.code?.sourceOf(LineRange(1)))
            assertNull(state.selection)
            assertNotNull(state.blame)
        }

    private suspend fun TestScope.loadedViewModel(
        path: String,
        lines: LineRange? = null,
        hit: CodeHit? = null,
        /** 2 行目の、定義と参照元を見せる名前 */
        name: String? = null,
    ): FileViewModel {
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                blameAnswer(body)?.let { return@fakeRestGitHub respond(it) }
                if (request.url.encodedPath == "/search/code") {
                    searches++
                    return@fakeRestGitHub respond(usageSearchResponse("src/a.kt", "src/b.kt"))
                }
                if ("file0" in body) return@fakeRestGitHub respond(usageFilesResponse(""""fun b() = 1""""))
                if (request.url.encodedPath != "/graphql") {
                    val accept = request.headers["Accept"].orEmpty()
                    rest += accept
                    return@fakeRestGitHub respond(if ("html" in accept) "<p>本文</p>" else "a\nb\n")
                }
                respond(
                    """{"data": {"repository": {"defaultBranchRef": {"name": "main"},
                      "content0": $blob, "commit0": {"oid": "c0ffee"}, "tag0": $tag$access}}}""",
                )
            }
        val clock = testDispatcher()
        val viewModel =
            FileViewModel(
                FileStart(
                    CodePlace(octavo, "main", path),
                    lines = lines,
                    line = name?.let { 2 },
                    name = name,
                    showsUsages = name != null,
                    hit = hit,
                ),
                FileApi(gitHub, clock),
                BlameApi(gitHub),
                UsageApi(gitHub, clock),
                DocumentApi(gitHub, clock),
                settings,
                clock,
            )
        advanceUntilIdle()
        return viewModel
    }

    /** blame の問い合わせへの応答。ほかの問い合わせなら null */
    private fun blameAnswer(body: String): String? =
        when {
            "blame(" in body -> {
                blameResponse(BlameSample(1, 2, "a1"), BlameSample(3, 3, "b2"))
            }

            "messageHeadline" in body -> {
                val ids = Regex("C_(\\w+)").findAll(body).map { it.groupValues[1] }.toList()
                askedCommits += ids.map { "C_$it" }
                """{"data": {"nodes": [${ids.joinToString { blamedCommitNode(it, isInParent = isInParent) }}]}}"""
            }

            "history(" in body -> {
                """{"data": {"repository": {"object": {"history":
                  {"totalCount": 0, "pageInfo": {"endCursor": null}, "nodes": []}}}}}"""
            }

            else -> {
                null
            }
        }

    private fun blob(text: String) =
        """{"byteSize": ${text.length}, "isTruncated": false, "text": ${JsonPrimitive(text)}}"""
}
