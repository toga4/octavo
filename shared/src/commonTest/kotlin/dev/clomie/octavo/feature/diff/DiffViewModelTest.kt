package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.Session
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

@OptIn(ExperimentalCoroutinesApi::class)
class DiffViewModelTest {
    private val requests = mutableListOf<String>()
    private var contentStatus = HttpStatusCode.OK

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

                    "isGenerated" in body -> {
                        respond("""{"data": {"repository": {"object": {}}}}""")
                    }

                    else -> {
                        val nodes = paths.joinToString { """{"path": "$it", "changeType": "MODIFIED"}""" }
                        respond(
                            """{"data": {"repository": {"pullRequest": {
                                "title": "題名", "headRefOid": "head", "baseRefOid": "base",
                                "changedFiles": ${paths.size}, "files": {"nodes": [$nodes]}
                            }}}}""",
                        )
                    }
                }
            }
        val session = Session(FakeTokenStore("token-1")).apply { restore() }
        val settings =
            JsonFile(
                FakeFileSystem(),
                "/data".toPath(),
                "display.json",
                DisplaySettings.serializer(),
                DisplaySettings(),
            )
        return DiffViewModel(
            PullRequestRef("toga4", "octavo", 42),
            DiffApi(GitHubClient(engine, session)),
            settings,
            UnconfinedTestDispatcher(testScheduler),
        )
    }

    /** 50 行目から 54 行目までの差分 */
    private fun patch(path: String) =
        """{"filename": "$path", "status": "modified", "additions": 1, "deletions": 1,
            "patch": "@@ -50,5 +50,5 @@\n line 50\n-old\n+line 51\n line 52\n line 53\n line 54"}"""
}
