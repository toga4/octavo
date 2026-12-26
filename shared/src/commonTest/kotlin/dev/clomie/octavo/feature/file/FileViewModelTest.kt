package dev.clomie.octavo.feature.file

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.design.Glyph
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class FileViewModelTest : ViewModelTest() {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val settings = savedFile(serializer<DisplaySettings>(), DisplaySettings())
    private var blob = blob("fun a() = 1\n\tb()\nc\n")

    private var tag = "null"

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

    private suspend fun TestScope.loadedViewModel(
        path: String,
        lines: LineRange? = null,
    ): FileViewModel {
        val (gitHub, _) =
            fakeRestGitHub { request, _ ->
                if (request.url.encodedPath != "/graphql") {
                    val accept = request.headers["Accept"].orEmpty()
                    rest += accept
                    return@fakeRestGitHub respond(if ("html" in accept) "<p>本文</p>" else "a\nb\n")
                }
                respond(
                    """{"data": {"repository": {"defaultBranchRef": {"name": "main"},
                      "content0": $blob, "commit0": {"oid": "c0ffee"}, "tag0": $tag}}}""",
                )
            }
        val clock = testDispatcher()
        val viewModel =
            FileViewModel(
                CodePlace(octavo, "main", path),
                commit = null,
                lines,
                FileApi(gitHub, clock),
                DocumentApi(gitHub, clock),
                settings,
            )
        advanceUntilIdle()
        return viewModel
    }

    private fun blob(text: String) =
        """{"byteSize": ${text.length}, "isTruncated": false, "text": ${JsonPrimitive(text)}}"""
}
