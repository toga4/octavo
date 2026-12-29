package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ComparisonApiTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val since = DiffSubject.Comparison(octavo, "v1", "v2")
    private val direct = DiffSubject.Comparison(octavo, "old", "new", isDirect = true)
    private val pull = PullRequestRef("toga4", "octavo", 42)
    private val push = direct.copy(pull = pull)

    @Test
    fun readsChangesSinceFork() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.sides["v1...v2"] = side("src/Line.kt", commits = listOf("c1", "c2"))

            val diff = gitHub.load(since)

            assertEquals(listOf("src/Line.kt"), diff.files.map { it.path })
            assertEquals("c2", diff.headCommit)
            // GitHub は古い順に返す
            assertEquals(ComparisonDetail(listOf(commit("c2"), commit("c1"))), diff.comparison)
        }

    /** タグどうしと、加わったコミットの無いブランチからは、PR を作れない */
    @Test
    fun tellsThatPullCanBeCreated() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.sides["v1...v2"] = side("a.kt", commits = listOf("c1"))
            assertEquals(false, gitHub.load(since).comparison?.canCreatePull)

            gitHub.areBranches = true
            assertEquals(true, gitHub.load(since).comparison?.canCreatePull)

            gitHub.sides["v1...v2"] = side()
            assertEquals(false, gitHub.load(since).comparison?.canCreatePull)
        }

    /** コミットが多いと、GitHub は分けて返す。新しいコミットは後ろのページにある */
    @Test
    fun readsNewestCommits() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.sides["v1...v2"] = side("a.kt", commits = listOf("c1"), total = 201)
            gitHub.pages[2] = side(commits = listOf("c199", "c200"), total = 201)
            gitHub.pages[3] = side(commits = listOf("c201"), total = 201)

            val diff = gitHub.load(since)

            assertEquals("c201", diff.headCommit)
            assertEquals(
                ComparisonDetail(listOf(commit("c201"), commit("c200"), commit("c199")), omittedCommits = 198),
                diff.comparison,
            )
            assertEquals(listOf("a.kt"), diff.files.map { it.path })
        }

    /** GitHub は 300 ファイルまでしか返さず、残りの数も伝えない */
    @Test
    fun tellsThatFilesAreCut() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.sides["v1...v2"] = side(*Array(300) { "File$it.kt" }, commits = listOf("c1"))

            assertTrue(gitHub.load(since).isCut)
        }

    @Test
    fun comparesFilesOfTwoVersions() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] =
                listOf("Same.kt" to "same", "Edited.kt" to "a", "Gone.kt" to "gone", "Before.kt" to "moved")
            gitHub.trees["new1"] =
                listOf("Same.kt" to "same", "Edited.kt" to "b", "Added.kt" to "added", "After.kt" to "moved")
            gitHub.texts += mapOf("a" to "1\\n2\\n", "b" to "1\\n3\\n", "gone" to "x\\n", "added" to "y\\nz\\n")

            val diff = gitHub.load(direct)

            assertEquals(
                listOf(
                    "Added.kt" to DiffFile.Change.Added,
                    "After.kt" to DiffFile.Change.Moved,
                    "Edited.kt" to DiffFile.Change.Modified,
                    "Gone.kt" to DiffFile.Change.Removed,
                ),
                diff.files.map { it.path to it.change },
            )
            assertEquals(listOf(2 to 0, 0 to 0, 1 to 1, 0 to 1), diff.files.map { it.additions to it.deletions })
            assertEquals("Before.kt", diff.files[1].previousPath)
            assertEquals("new1", diff.headCommit)
            assertEquals(ComparisonDetail(listOf(commit("new1"), commit("old1"))), diff.comparison)
            // 中身が同じファイルは読まない
            assertEquals(setOf("a", "b", "gone", "added"), gitHub.readBlobs.toSet())
        }

    /** バイナリのように、GitHub が中身を文字で返せないファイルは、変わったことだけを見せる */
    @Test
    fun showsUnreadableFileWithoutLines() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = listOf("icon.png" to "a")
            gitHub.trees["new1"] = listOf("icon.png" to "b")

            assertNull(
                gitHub
                    .load(direct)
                    .files
                    .single()
                    .hunks,
            )
        }

    /** 空のファイルどうしは中身が同じだが、名前を変えたことにはしない */
    @Test
    fun doesNotJoinEmptyFiles() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = listOf("a/__init__.py" to EMPTY_BLOB)
            gitHub.trees["new1"] = listOf("b/__init__.py" to EMPTY_BLOB)
            gitHub.texts[EMPTY_BLOB] = ""

            val files = gitHub.load(direct).files

            assertEquals(listOf(DiffFile.Change.Removed, DiffFile.Change.Added), files.map { it.change })
        }

    /** rebase すると、base から取り込んだ変更も、前と後の違いに入る */
    @Test
    fun excludesFilesChangedOnlyInBase() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = listOf("Base.kt" to "a", "Mine.kt" to "a")
            gitHub.trees["new1"] = listOf("Base.kt" to "b", "Mine.kt" to "b")
            gitHub.texts += mapOf("a" to "1\\n", "b" to "2\\n")
            gitHub.sides["base1...old1"] = side("Mine.kt")
            gitHub.sides["base1...new1"] = side("Mine.kt")

            val diff = gitHub.load(push)

            assertEquals(listOf("Mine.kt"), diff.files.map { it.path })
            assertEquals(true, diff.comparison?.excludesBase)
        }

    /** 間に base を取り込んでいても、PR の最初のコミットからの範囲に、base の変更を含めない */
    @Test
    fun readsRangeFromFirstCommit() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.sides["base1...new"] = side("Mine.kt", commits = listOf("first", "new"))

            val diff = gitHub.load { it.load(DiffSubject.Range(pull, CommitRange("new", oldest = "first"))) }

            assertEquals(listOf("Mine.kt"), diff.files.map { it.path })
        }

    @Test
    fun readsRangeFromMiddle() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = listOf("Base.kt" to "a", "Mine.kt" to "a")
            gitHub.trees["new1"] = listOf("Base.kt" to "b", "Mine.kt" to "b")
            gitHub.texts += mapOf("a" to "1\\n", "b" to "2\\n")
            gitHub.sides["base1...old1"] = side("Mine.kt")
            gitHub.sides["base1...new1"] = side("Mine.kt")

            val range = CommitRange("new", oldest = "middle", previous = "old")
            val diff = gitHub.load { it.load(DiffSubject.Range(pull, range)) }

            assertEquals(listOf("Mine.kt"), diff.files.map { it.path })
            assertEquals(true, diff.comparison?.excludesBase)
        }

    /** PR が変えたファイルをすべては読めないときに絞ると、PR の変更まで消えることがある */
    @Test
    fun showsEveryFileWhenPullIsTooLarge() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = listOf("Mine.kt" to "a")
            gitHub.trees["new1"] = listOf("Mine.kt" to "b")
            gitHub.texts += mapOf("a" to "1\\n", "b" to "2\\n")
            gitHub.sides["base1...old1"] = side(*Array(300) { "File$it.kt" })
            gitHub.sides["base1...new1"] = side("Other.kt")

            val diff = gitHub.load(push)

            assertEquals(listOf("Mine.kt"), diff.files.map { it.path })
            assertEquals(false, diff.comparison?.excludesBase)
        }

    /** 前か後のコミットが base に入っていると、GitHub は、分かれた所からの変更は無いと答える */
    @Test
    fun showsEveryFileWhenCommitIsInBase() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = listOf("Mine.kt" to "a")
            gitHub.trees["new1"] = listOf("Mine.kt" to "b")
            gitHub.texts += mapOf("a" to "1\\n", "b" to "2\\n")
            gitHub.sides["base1...old1"] = side()
            gitHub.sides["base1...new1"] = side()

            assertEquals(listOf("Mine.kt"), gitHub.load(push).files.map { it.path })
        }

    /** PR の先端までの変更なら、行番号が PR の差分と同じになる */
    @Test
    fun tellsWhetherRangeReachesHead() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = emptyList()
            gitHub.trees["new1"] = emptyList()
            gitHub.sides["base1...old1"] = side()
            gitHub.sides["base1...new1"] = side()
            gitHub.sides["base1...new"] = side(commits = listOf("new1"))
            val ranges =
                listOf(CommitRange("new", oldest = "middle", previous = "old"), CommitRange("new", oldest = "first"))

            val reached = ranges.map { range -> gitHub.load { it.load(DiffSubject.Range(pull, range)) } }
            gitHub.head = "newer"
            val behind = ranges.map { range -> gitHub.load { it.load(DiffSubject.Range(pull, range)) } }

            assertEquals(listOf(true, true, false, false), (reached + behind).map { it.isAtHead })
            assertEquals(setOf<Boolean?>(false), (reached + behind).map { it.isMine }.toSet())
        }

    /** 途中で切れた一覧と比べると、切れた後ろのファイルが、消えたか足したように見える */
    @Test
    fun comparesOnlyListedRange() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = listOf("a.kt" to "a", "b.kt" to "a", "c.kt" to "a")
            gitHub.trees["new1"] = listOf("a.kt" to "b", "b.kt" to "a")
            gitHub.cutTrees += "new1"
            gitHub.texts += mapOf("a" to "1\\n", "b" to "2\\n")

            val diff = gitHub.load(direct)

            assertEquals(listOf("a.kt"), diff.files.map { it.path })
            assertTrue(diff.isCut)
        }

    @Test
    fun limitsFilesToRead() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = emptyList()
            gitHub.trees["new1"] = List(305) { "File${1000 + it}.kt" to "a" }
            gitHub.texts["a"] = "1\\n"

            val diff = gitHub.load(direct)

            assertEquals(300 to 5, diff.files.size to diff.omittedFiles)
        }

    @Test
    fun findsGeneratedFiles() =
        runTest {
            val gitHub = FakeComparison()
            gitHub.trees["old1"] = emptyList()
            gitHub.trees["new1"] = listOf("api/Client.kt" to "a")
            gitHub.texts["a"] = "1\\n"
            gitHub.isGenerated = true

            assertEquals(
                FileKind.Generated,
                gitHub
                    .load(direct)
                    .files
                    .single()
                    .kind,
            )
        }

    private fun commit(sha: String) = ComparedCommit(sha, "$sha の題名")

    private fun side(
        vararg paths: String,
        commits: List<String> = emptyList(),
        total: Int = commits.size,
    ): String {
        val files =
            paths.joinToString { """{"filename": "$it", "status": "modified", "additions": 0, "deletions": 0}""" }
        val shown = commits.joinToString { """{"sha": "$it", "commit": {"message": "$it の題名\n\n本文"}}""" }
        return """{"merge_base_commit": {"sha": "fork", "commit": {"message": ""}}, "total_commits": $total,
            "commits": [$shown], "files": [$files]}"""
    }

    /** 2 つの版の比較に答える GitHub */
    private class FakeComparison {
        /** 分かれた所からの変更。鍵は、比べる 2 つの名前 */
        val sides = mutableMapOf<String, String>()

        /** 2 ページ目からの応答 */
        val pages = mutableMapOf<Int, String>()

        /** コミットの番号ごとの、ファイルの場所と中身の番号 */
        val trees = mutableMapOf<String, List<Pair<String, String>>>()

        /** GitHub が途中で切った一覧 */
        val cutTrees = mutableSetOf<String>()

        /** 中身の番号ごとの、ファイルの中身 */
        val texts = mutableMapOf<String, String>()
        val readBlobs = mutableListOf<String>()
        var isGenerated = false
        var areBranches = false

        /** PR の先端のコミット */
        var head = "new1"

        suspend fun load(subject: DiffSubject.Comparison): Diff = load { it.load(subject) }

        suspend fun load(read: suspend (DiffApi) -> Diff): Diff {
            val engine =
                testEngine { request ->
                    val name = request.url.encodedPath.substringAfterLast('/')
                    val answer =
                        when {
                            "/compare/" in request.url.encodedPath -> {
                                val page = request.url.parameters["page"]?.toInt()
                                pages[page] ?: sides.getValue(name)
                            }

                            "/git/trees/" in request.url.encodedPath -> {
                                tree(name)
                            }

                            else -> {
                                graphQl(request.body.toByteArray().decodeToString())
                            }
                        }
                    respond(answer, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                }
            return read(DiffApi(GitHubClient(engine, fakeSession().apply { restore() })))
        }

        private fun tree(commit: String): String {
            val files =
                trees.getValue(commit).map { (path, sha) ->
                    """{"path": "$path", "mode": "100644", "type": "blob", "sha": "$sha"}"""
                }
            val folder = """{"path": "a", "mode": "040000", "type": "tree", "sha": "$commit"}"""
            return """{"tree": [${(files + folder).joinToString()}], "truncated": ${commit in cutTrees}}"""
        }

        private fun graphQl(body: String): String =
            when {
                "isGenerated" in body -> {
                    """{"data": {"repository": {"object": {"f0": {"isGenerated": $isGenerated}}}}}"""
                }

                "isTruncated" in body -> {
                    val blobs =
                        BlobVariable.findAll(body).map { it.groupValues[1] to it.groupValues[2] }.toList()
                    readBlobs += blobs.map { it.second }
                    val nodes =
                        blobs.joinToString { (index, id) ->
                            val text = texts[id]?.let { "\"$it\"" }
                            """"f$index": {"isBinary": ${text == null}, "isTruncated": false, "text": $text}"""
                        }
                    """{"data": {"repository": {$nodes}}}"""
                }

                "before: ref" in body -> {
                    val branch = if (areBranches) """{"id": "branch"}""" else "null"
                    """{"data": {"repository": {"before": $branch, "after": $branch}}}"""
                }

                "before: object" !in body -> {
                    """{"data": {"repository": {"pullRequest": ${pullEnds()}}}}"""
                }

                else -> {
                    val pull = if (""""hasPull":true""" in body) """, "pullRequest": ${pullEnds()}""" else ""
                    """{"data": {"repository": {
                        "before": {"oid": "old1", "messageHeadline": "old1 の題名"},
                        "after": {"oid": "new1", "messageHeadline": "new1 の題名"}$pull}}}"""
                }
            }

        private fun pullEnds() = """{"baseRefOid": "base1", "headRefOid": "$head", "viewerDidAuthor": false}"""

        private companion object {
            val BlobVariable = Regex(""""f(\d+)":"([^"]+)"""")
        }
    }
}
