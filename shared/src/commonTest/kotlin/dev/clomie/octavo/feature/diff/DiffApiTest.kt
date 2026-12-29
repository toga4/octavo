package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.Records
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DiffApiTest {
    private val ref = PullRequestRef("toga4", "octavo", 42)

    /** マージする先が変わったかは、両方を読んでから比べる */
    @Test
    fun comparesBase() {
        val state = DiffUiState(DiffSubject.Pull(PullRequestRef("toga4", "octavo", 42)), base = "main")

        assertEquals(listOf(true, false, false), listOf("release", "main", null).map(state::isAgainstOtherThan))
        assertEquals(false, state.copy(base = null).isAgainstOtherThan("release"))
    }

    @Test
    fun readsFiles() =
        runTest {
            val diff = api(FakeDiff(PATCHES, PATHS, generated = setOf("api/Client.kt"))).load(ref)

            assertEquals("Title", diff.title)
            assertEquals(
                listOf(
                    "src/Line.kt" to FileKind.Source,
                    "src/LineTest.kt" to FileKind.Test,
                    "api/Client.kt" to FileKind.Generated,
                    "src/New.kt" to FileKind.Source,
                    "logo.png" to FileKind.Source,
                    "run.sh" to FileKind.Source,
                    "empty.txt" to FileKind.Source,
                ),
                diff.files.map { it.path to it.kind },
            )
            val (changed, added, removed, renamed, binary) = diff.files
            assertEquals(1, changed.hunks?.size)
            assertEquals(
                listOf(DiffFile.Change.Modified, DiffFile.Change.Added, DiffFile.Change.Removed, DiffFile.Change.Moved),
                listOf(changed, added, removed, renamed).map { it.change },
            )
            assertEquals("src/Old.kt", renamed.previousPath)
            assertEquals(emptyList(), renamed.hunks)
            // GitHub が patch を返さない理由が、中身を変えていないことだけのファイルは、変えた行が無い差分として扱う
            assertNull(binary.hunks)
            assertEquals(emptyList(), diff.files.single { it.path == "run.sh" }.hunks)
            assertEquals(emptyList(), diff.files.single { it.path == "empty.txt" }.hunks)
            // 見た後に変わったファイル (DISMISSED) は、確認済みに数えない
            assertEquals(setOf("src/Line.kt"), diff.viewedPaths)
        }

    /** 変更前の画像は、分かれた後に進んだ base ではなく、分かれたコミットから読む */
    @Test
    fun readsForkPointForChangedImage() =
        runTest {
            val patch = """{"filename": "logo.png", "status": "modified", "additions": 0, "deletions": 0, "sha": "a"}"""

            assertEquals("fork", api(FakeDiff(listOf(patch), listOf("logo.png"))).load(ref).baseCommit)
            assertEquals("base", api(FakeDiff(PATCHES, PATHS)).load(ref).baseCommit)
        }

    @Test
    fun readsAllPages() =
        runTest {
            val paths = (1..250).map { "src/File$it.kt" }
            val patches = paths.map { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }

            val diff =
                api(FakeDiff(patches, paths, generated = setOf(paths.last()))).load(ref)

            assertEquals(paths, diff.files.map { it.path })
            assertEquals(listOf(paths.last()), diff.files.filter { it.kind == FileKind.Generated }.map { it.path })
        }

    @Test
    fun countsFilesThatGitHubOmits() =
        runTest {
            val diff = api(FakeDiff(PATCHES.dropLast(1), PATHS)).load(ref)

            assertEquals(1, diff.omittedFiles)
        }

    @Test
    fun decidesKindByNameWhenGeneratedStatusIsUnavailable() =
        runTest {
            val paths = listOf("api/Client.kt", "src/Line.kt", "yarn.lock")
            val patches = paths.map { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }
            val fake =
                FakeDiff(patches, paths, setOf("api/Client.kt"), HttpStatusCode.BadGateway)

            val diff = api(fake).load(ref)

            assertEquals(
                listOf(FileKind.Source, FileKind.Source, FileKind.Generated),
                diff.files.map { it.kind },
            )
        }

    /** 10 MB を超えるファイルでは、GitHub がファイルの代わりにエラーを返す */
    @Test
    fun treatsTooLargeFileAsGenerated() =
        runTest {
            val paths = listOf("graph/server_gen.go", "graph/server.go", "e2e/client_gen.go")
            val patches = paths.map { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }
            val fake = FakeDiff(patches, paths, emptySet())
            fake.tooLarge = setOf("graph/server_gen.go", "e2e/client_gen.go")

            val diff = api(fake).load(ref)

            assertEquals(
                listOf(FileKind.Generated, FileKind.Source, FileKind.Generated),
                diff.files.map { it.kind },
            )
        }

    @Test
    fun failsWhenSignedOutWhileReadingGeneratedStatus() =
        runTest {
            val fake = FakeDiff(PATCHES, PATHS, emptySet(), HttpStatusCode.Unauthorized)

            assertFailsWith<GitHubException.SignedOut> { api(fake).load(ref) }
        }

    @Test
    fun readsRestPagesWithoutWaitingForAllGraphQlPages() =
        runTest {
            val paths = (1..250).map { "src/File$it.kt" }
            val patches = paths.map { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }
            val fake = FakeDiff(patches, paths, emptySet())
            fake.holdsSecondEntriesPage = true

            val diff = api(fake).load(ref)

            assertEquals(paths, diff.files.map { it.path })
        }

    /** 種類の判定は時間がかかるため、読めたページの分から始める */
    @Test
    fun asksGeneratedStatusWithoutWaitingForOtherPages() =
        runTest {
            val paths = (1..150).map { "src/File$it.kt" }
            val patches = paths.map { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }
            val fake = FakeDiff(patches, paths, setOf(paths.first(), paths.last()))
            fake.holdsSecondPatchesPage = true

            val diff = api(fake).load(ref)

            assertEquals(
                listOf(paths.first(), paths.last()),
                diff.files.filter { it.kind == FileKind.Generated }.map { it.path },
            )
        }

    @Test
    fun doesNotAskGeneratedStatusOfFilesBeyondRestLimit() =
        runTest {
            val paths = (1..3100).map { "src/File$it.kt" }
            val patches =
                paths.take(3000).map { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }
            val fake = FakeDiff(patches, paths, emptySet())

            val diff = api(fake).load(ref)

            assertEquals(3000, diff.files.size)
            assertEquals(100, diff.omittedFiles)
            assertEquals(paths.take(3000).toSet(), fake.generatedQueries.toSet())
        }

    /** 消したファイルは、親のコミットの版で、生成ファイルかを判定する */
    @Test
    fun readsCommit() =
        runTest {
            val requests = mutableListOf<String>()
            val engine =
                testEngine { request ->
                    val body = request.body.toByteArray().decodeToString()
                    requests += request.url.encodedPathAndQuery + body
                    respond(
                        when {
                            "isGenerated" in body -> {
                                """{"data": {"repository": {"object": {"f0": {"isGenerated": ${"parent" in body}}}}}}"""
                            }

                            "messageBodyHTML" in body -> {
                                commitResponse()
                            }

                            else -> {
                                commitPage(PATCHES.slice(listOf(0, 2)))
                            }
                        },
                    )
                }

            val diff = DiffApi(GitHubClient(engine, session())).load(ref.repository, "abc1234")

            assertEquals("行の色を切り出す", diff.title)
            assertEquals("abc1234567", diff.headCommit)
            assertNull(diff.isMine)
            assertEquals(
                listOf("src/Line.kt" to FileKind.Source, "api/Client.kt" to FileKind.Generated),
                diff.files.map { it.path to it.kind },
            )
            assertEquals("hana-k", diff.commit?.author?.name)
            assertContains(requests, "/repos/toga4/octavo/commits/abc1234?per_page=100&page=1")
        }

    /** PR の先端のコミットなら、行番号が PR の差分と同じになる。PR の外で開いたコミットでは、PR を調べない */
    @Test
    fun tellsWhetherCommitIsHead() =
        runTest {
            val asked = Records<String>()
            var head = "abc1234"
            val engine =
                testEngine { request ->
                    val body = request.body.toByteArray().decodeToString()
                    when {
                        "/commits/" in request.url.encodedPath -> {
                            respond(commitFilesResponse("abc1234", "Title", PATCHES.first()))
                        }

                        "viewerDidAuthor" in body -> {
                            asked += body
                            val ends = """{"baseRefOid": "base", "headRefOid": "$head", "viewerDidAuthor": true}"""
                            respond("""{"data": {"repository": {"pullRequest": $ends}}}""")
                        }

                        "isGenerated" in body -> {
                            respond("""{"data": {"repository": {"object": {}}}}""")
                        }

                        else -> {
                            respond(commitResponse())
                        }
                    }
                }
            val api = DiffApi(GitHubClient(engine, session()))

            val atHead = api.load(ref.repository, "abc1234", ref)
            head = "newer"
            val behind = api.load(ref.repository, "abc1234", ref)
            assertEquals(listOf(true, false), listOf(atHead, behind).map { it.isAtHead })
            assertEquals(listOf<Boolean?>(true, true), listOf(atHead, behind).map { it.isMine })
            assertEquals(2, asked.all.size)

            val alone = api.load(ref.repository, "abc1234")
            assertEquals(false to null, alone.isAtHead to alone.isMine)
            assertEquals(2, asked.all.size)
        }

    /** 見出しに見せることを GitHub が返せなくても、差分は見せる */
    @Test
    fun readsCommitWithoutDetail() =
        runTest {
            val engine =
                testEngine { request ->
                    when {
                        "/commits/" in request.url.encodedPath -> respond(commitPage(PATCHES.take(1)))
                        else -> respond("""{"data": {"repository": null}, "errors": [{"message": "読めない"}]}""")
                    }
                }

            val diff = DiffApi(GitHubClient(engine, session())).load(ref.repository, "abc1234")

            assertNull(diff.commit)
            assertEquals(listOf("src/Line.kt"), diff.files.map { it.path })
        }

    @Test
    fun readsEveryPageOfCommit() =
        runTest {
            val paths = (1..200).map { "src/File$it.kt" }
            val patches = paths.map { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }
            val engine =
                testEngine { request ->
                    when (val page = request.url.parameters["page"]?.toInt()) {
                        null -> respond("""{"data": {"repository": {"object": {}}}}""")
                        else -> respond(commitPage(patches.chunked(100).getOrNull(page - 1).orEmpty()))
                    }
                }

            val diff = DiffApi(GitHubClient(engine, session())).load(ref.repository, "abc1234")

            assertEquals(paths, diff.files.map { it.path })
        }

    private fun commitPage(files: List<String>) =
        commitFilesResponse("abc1234567", "行の色を切り出す\\n\\n理由", *files.toTypedArray())

    @Test
    fun readsLinesOfFile() =
        runTest {
            val engine = testEngine { respond("a\r\nb\n\n") }

            val lines = DiffApi(GitHubClient(engine, session())).lines(ref.repository, "abc", "src/a file.kt")

            assertEquals(listOf("a", "b", ""), lines)
            assertEquals(
                "https://api.github.com/repos/toga4/octavo/contents/src/a%20file.kt?ref=abc",
                engine.requestHistory
                    .single()
                    .url
                    .toString(),
            )
        }

    private suspend fun api(diff: FakeDiff) = DiffApi(GitHubClient(diff.engine(), session()))

    private suspend fun session() = fakeSession(FakeTokenStore("token-1")).apply { restore() }

    /** 1 ページの大きさや、まとめて問い合わせる数に合わせて答える GitHub */
    private class FakeDiff(
        private val patches: List<String>,
        /** GraphQL が返す、変えたファイル */
        private val paths: List<String>,
        private val generated: Set<String> = emptySet(),
        /** 生成ファイルの判定を問い合わせたときの HTTP の状態 */
        private val generatedStatus: HttpStatusCode = HttpStatusCode.OK,
    ) {
        private val lock = Mutex()

        /** REST の 2 ページ目の要求が届いた */
        val secondPageRequested = CompletableDeferred<Unit>()

        /** 生成ファイルの判定の要求が届いた */
        private val generatedRequested = CompletableDeferred<Unit>()

        /** 生成ファイルの判定を問い合わせた path */
        val generatedQueries = mutableListOf<String>()

        /** 大きすぎて、GitHub が判定を断るファイル */
        var tooLarge = emptySet<String>()

        /** true なら、GraphQL の 2 ページ目の応答を、REST の 2 ページ目の要求が届くまで返さない */
        var holdsSecondEntriesPage = false

        /** true なら、REST の 2 ページ目の応答を、生成ファイルの判定の要求が届くまで返さない */
        var holdsSecondPatchesPage = false

        suspend fun engine() =
            testEngine { request ->
                val body = request.body.toByteArray().decodeToString()
                val page = request.url.parameters["page"]?.toInt()
                when {
                    // トークンが有効かの確認にも、同じ状態を返す
                    request.url.encodedPath == "/rate_limit" -> {
                        respondError(generatedStatus)
                    }

                    request.url.encodedPath.endsWith("/compare/base...head") -> {
                        respond("""{"merge_base_commit": $FORK, "total_commits": 0, "commits": [], "files": []}""")
                    }

                    page != null -> {
                        if (page == 2) secondPageRequested.complete(Unit)
                        if (page == 2 && holdsSecondPatchesPage) withTimeout(HOLD_MILLIS) { generatedRequested.await() }
                        respond(patches.chunked(100)[page - 1].joinToString(",", "[", "]"))
                    }

                    "isGenerated" in body -> {
                        answerGenerated(body)
                    }

                    else -> {
                        val start =
                            After
                                .find(body)
                                ?.groupValues
                                ?.get(1)
                                ?.toInt() ?: 0
                        if (start > 0 && holdsSecondEntriesPage) {
                            // 待つ先の要求が届かなければ、この応答は時間切れになり、読み込みが失敗する
                            withTimeout(HOLD_MILLIS) { secondPageRequested.await() }
                        }
                        val entries = paths.drop(start).take(100)
                        val nodes =
                            entries.joinToString {
                                """{"path": "$it", "viewerViewedState": "${ViewedStates[it] ?: "UNVIEWED"}"}"""
                            }
                        val hasNext = start + 100 < paths.size
                        respond(
                            """{"data": {"repository": {"pullRequest": {
                                "id": "pull-1", "title": "Title", "headRefOid": "head", "baseRefOid": "base", "baseRefName": "main", "viewerDidAuthor": true,
                                "changedFiles": ${paths.size},
                                "files": {
                                  "pageInfo": {"hasNextPage": $hasNext, "endCursor": "${start + 100}"},
                                  "nodes": [$nodes]
                                }
                            }}}}""",
                        )
                    }
                }
            }

        private suspend fun MockRequestHandleScope.answerGenerated(body: String): HttpResponseData {
            generatedRequested.complete(Unit)
            val paths = PathVariable.findAll(body).map { it.groupValues[1] to it.groupValues[2] }.toList()
            lock.withLock { generatedQueries += paths.map { it.second } }
            if (generatedStatus != HttpStatusCode.OK) return respondError(generatedStatus)
            val files =
                paths.joinToString { (index, path) ->
                    val file = if (path in tooLarge) "null" else """{"isGenerated": ${path in generated}}"""
                    """"f$index": $file"""
                }
            val errors =
                paths.filter { (_, path) -> path in tooLarge }.joinToString { (index, _) ->
                    """{"type": "UNPROCESSABLE", "path": ["repository", "object", "f$index"],
                        "message": "Could not resolve file over 10mb."}"""
                }
            val data = """{"repository": {"object": {$files}}}"""
            return respond(
                if (errors.isEmpty()) """{"data": $data}""" else """{"data": $data, "errors": [$errors]}""",
            )
        }

        private companion object {
            val ViewedStates = mapOf("src/Line.kt" to "VIEWED", "src/New.kt" to "DISMISSED")
            val PathVariable = Regex(""""p(\d+)":"([^"]+)"""")
            val After = Regex(""""after":"(\d+)"""")
            const val HOLD_MILLIS = 3_000L
            const val FORK = """{"sha": "fork", "commit": {"message": "Title"}}"""
        }
    }

    private companion object {
        val PATHS =
            listOf(
                "src/Line.kt",
                "src/LineTest.kt",
                "api/Client.kt",
                "src/New.kt",
                "logo.png",
                "run.sh",
                "empty.txt",
            )
        val PATCHES =
            listOf(
                """{"filename": "src/Line.kt", "status": "modified", "additions": 1, "deletions": 1,
                    "patch": "@@ -1 +1 @@\n-a\n+b"}""",
                """{"filename": "src/LineTest.kt", "status": "added", "additions": 1, "deletions": 0,
                    "patch": "@@ -0,0 +1 @@\n+a"}""",
                """{"filename": "api/Client.kt", "status": "removed", "additions": 0, "deletions": 1,
                    "patch": "@@ -1 +0,0 @@\n-a"}""",
                """{"filename": "src/New.kt", "status": "renamed", "additions": 0, "deletions": 0,
                    "previous_filename": "src/Old.kt"}""",
                """{"filename": "logo.png", "status": "added", "additions": 0, "deletions": 0,
                    "sha": "5ba0b2dbb3c1b2f5b3f0d3b0c3d5d0e8b7a1c0de"}""",
                """{"filename": "run.sh", "status": "modified", "additions": 0, "deletions": 0, "sha": null}""",
                """{"filename": "empty.txt", "status": "added", "additions": 0, "deletions": 0,
                    "sha": "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391"}""",
            )
    }
}
