package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.checks.CauseApi
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 差分の画面で、空白だけの変更の見せ方を切り替える */
@OptIn(ExperimentalCoroutinesApi::class)
class HideWhitespaceViewModelTest : ViewModelTest() {
    private val settings = savedFile(serializer<DisplaySettings>(), DisplaySettings())
    private var loads = 0

    /** 差分を問い合わせても、完了するまで応答を返さない */
    private var response = CompletableDeferred(Unit)

    /** 差分を読み直さずに切り替え、次に開いた差分でも同じ見せ方にする */
    @Test
    fun switchesWithoutLoading() =
        runTest {
            val viewModel = viewModel()
            viewModel.awaitLines(ALL)
            assertTrue(viewModel.state.value.hasSpaceChanges)

            viewModel.perform(DiffAction.HideWhitespace(true))
            viewModel.awaitLines(HIDDEN)
            assertEquals(1, loads)
            viewModel().awaitLines(HIDDEN)

            viewModel.perform(DiffAction.HideWhitespace(false))
            viewModel.awaitLines(ALL)
            assertEquals(2, loads)
        }

    /** 差分を読んでいる間に切り替えても、最後に選んだ見せ方にする */
    @Test
    fun switchesWhileLoading() =
        runTest {
            response = CompletableDeferred()
            val viewModel = viewModel()
            runCurrent()

            viewModel.perform(DiffAction.HideWhitespace(true))
            viewModel.state.first { it.display.hidesWhitespace }
            response.complete(Unit)

            viewModel.awaitLines(HIDDEN)
        }

    @IgnorableReturnValue
    private suspend fun DiffViewModel.awaitLines(expected: List<String>) =
        state.first { state ->
            val rows = state.files.flatMap { it.content.rows }
            rows.filterIsInstance<DiffRow.Line>().map { it.line.text } == expected
        }

    private suspend fun TestScope.viewModel(): DiffViewModel {
        val engine =
            testEngine { request ->
                if ("/commits/" in request.url.encodedPath) {
                    loads++
                    response.await()
                    respond(commitFilesResponse("abc1234", "Title", PATCH))
                } else {
                    respond(commitResponse())
                }
            }
        val gitHub = GitHubClient(engine, fakeSession(FakeTokenStore("token-1")).apply { restore() })
        val computation = UnconfinedTestDispatcher(testScheduler)
        return DiffViewModel(
            DiffSubject.Commit(RepositoryRef("toga4", "octavo"), "abc1234"),
            DiffApi(gitHub),
            settings,
            NoteTools(
                savedFile(serializer<Notes>(), Notes()),
                ChecksApi(gitHub, CauseApi(gitHub, computation)),
                PeopleApi(gitHub),
            ),
            initialAction = null,
            computation = computation,
        )
    }

    private companion object {
        const val PATCH =
            """{"filename": "a.kt", "status": "modified", "additions": 2, "deletions": 2,
                "patch": "@@ -1,3 +1,3 @@\n-a\n-b\n+  a\n+c\n d"}"""
        val ALL = listOf("a", "b", "  a", "c", "d")
        val HIDDEN = listOf("  a", "b", "c", "d")
    }
}
