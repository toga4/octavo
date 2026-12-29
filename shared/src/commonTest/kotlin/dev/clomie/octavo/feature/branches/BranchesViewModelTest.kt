package dev.clomie.octavo.feature.branches

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.github.BranchView
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class BranchesViewModelTest : ViewModelTest() {
    private val asked = mutableListOf<String>()
    private var branches =
        listOf(
            node("docs", "2026-05-01T00:00:00Z", "tanuki"),
            node("main", "2026-12-20T00:00:00Z", "hana-k"),
            node("wrap", "2026-12-28T00:00:00Z", "tanuki"),
            node("wrap-old", "2026-12-24T00:00:00Z", "hana-k"),
        )

    /** マージした PR の、最後のコミット */
    private var merged = "c40"

    /** 消す直前に読む、このブランチから作った PR と、このブランチに取り込む PR */
    private var from = ""
    private var into = ""

    @Test
    fun putsDefaultFirstAndNewestNext() =
        runTest {
            assertEquals(listOf("main", "wrap", "wrap-old", "docs"), shown().names())
        }

    @Test
    fun narrowsByViewAndWords() =
        runTest {
            val viewModel = shown()

            val names =
                BranchView.entries.associateWith {
                    viewModel.perform(BranchesAction.Show(it))
                    viewModel.names()
                }
            viewModel.perform(BranchesAction.Show(BranchView.All))
            viewModel.perform(BranchesAction.Search("WRAP"))
            advanceUntilIdle()

            assertEquals(listOf("wrap", "docs"), names[BranchView.Yours])
            assertEquals(listOf("wrap", "wrap-old"), names[BranchView.Active])
            assertEquals(listOf("docs"), names[BranchView.Stale])
            assertEquals(listOf("wrap", "wrap-old"), viewModel.names())
            assertEquals(1, asked.size)
        }

    /** すべてを読めないときは、名前で探した分を GitHub から読む */
    @Test
    fun searchesGitHubWhenTooMany() =
        runTest {
            branches = List(600) { node("b$it", "2026-12-01T00:00:00Z", "hana-k") } + branches
            val viewModel = shown()
            assertTrue(assertNotNull(viewModel.state.value.list).isCut)

            viewModel.perform(BranchesAction.Search("wrap"))
            assertTrue(viewModel.state.value.isLoading)
            advanceUntilIdle()

            assertEquals(listOf("wrap", "wrap-old"), viewModel.names())
            assertFalse(viewModel.state.value.isLoading)
        }

    /** 一覧のブランチを base にして比べるため、GitHub の数は、進んだ側と遅れた側が逆になる */
    @Test
    fun readsDetailsOfVisibleBranches() =
        runTest {
            val viewModel = shown()

            viewModel.perform(BranchesAction.See(listOf("R_main", "R_wrap", "R_wrap-old", "more")))
            advanceUntilIdle()

            val details = viewModel.state.value.details
            assertEquals(setOf("R_wrap", "R_wrap-old"), details.keys)
            assertEquals(
                BranchDetail(ahead = 2, behind = 7, BranchPull(pull(42), PullState.Open)),
                details["R_wrap"],
            )
            assertEquals(BranchPull(pull(40), PullState.Merged), details["R_wrap-old"]?.pull)
        }

    /** squash でマージした後に push したコミットは、消すと無くなる */
    @Test
    fun countsCommitsAfterMerge() =
        runTest {
            val counts =
                listOf("c40", "c39").map {
                    merged = it
                    val viewModel = shown()
                    viewModel.perform(BranchesAction.See(listOf("R_wrap-old")))
                    advanceUntilIdle()
                    viewModel.state.value.details["R_wrap-old"]
                        ?.unmerged
                }

            assertEquals(listOf(0, 3), counts)
        }

    @Test
    fun deletesBranch() =
        runTest {
            val viewModel = shown()

            delete(viewModel, "docs")

            assertEquals(listOf("main", "wrap", "wrap-old"), viewModel.names())
            assertEquals("R_docs", asked.last().variable("refId"))
        }

    /** GitHub は、消したブランチを使う PR を閉じる */
    @Test
    fun keepsBranchUsedByOpenPull() =
        runTest {
            val viewModel = shown()

            from = """{"number": 42, "state": "OPEN", "isDraft": false, "headRefOid": "c42"}"""
            delete(viewModel, "wrap")
            assertEquals("Can't delete: #42 is open from this branch", viewModel.state.value.progress.error)

            from = ""
            into = """{"number": 43, "state": "OPEN", "isDraft": true, "headRefOid": "c43"}"""
            delete(viewModel, "wrap")
            assertEquals("Can't delete: #43 is open into this branch", viewModel.state.value.progress.error)

            assertTrue(asked.none { "deleteRef" in it })
            assertEquals(4, viewModel.names().size)
        }

    @Test
    fun createsBranchFromSource() =
        runTest {
            val viewModel = shown()

            viewModel.perform(NewBranchAction.Open)
            assertEquals(
                "main",
                viewModel.state.value.draft
                    ?.source,
            )
            viewModel.perform(NewBranchAction.FindSources("wr"))
            advanceUntilIdle()
            assertEquals(
                listOf("wrap", "wrap-old"),
                viewModel.state.value.draft
                    ?.sources
                    ?.items
                    ?.map { it.name },
            )
            viewModel.perform(NewBranchAction.PickSource("wrap"))
            viewModel.perform(NewBranchAction.Create("wrap-next"))
            advanceUntilIdle()

            val created = asked.single { "createRef" in it }
            assertEquals(
                listOf("R_1", "refs/heads/wrap-next", "tip-of-wrap"),
                listOf("repositoryId", "name", "oid").map { created.variable(it) },
            )
            assertNull(viewModel.state.value.draft)
            assertTrue("wrap-next" in viewModel.names())
        }

    private suspend fun TestScope.shown(): BranchesViewModel {
        val gitHub =
            fakeGitHub {
                asked += it
                answer(it)
            }
        val viewModel = BranchesViewModel(REPOSITORY, BranchView.All, BranchesApi(gitHub), RefApi(gitHub))
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private fun answer(body: String): String =
        when {
            "deleteRef" in body -> """{"data": {"deleteRef": {"clientMutationId": null}}}"""
            "createRef" in body -> create(body)
            "nodes(ids" in body -> """{"data": {"nodes": [$WRAP_DETAIL, ${oldDetail()}]}}"""
            "baseRefName" in body -> uses()
            "target { oid }" in body -> tip(body)
            else -> list(body)
        }

    private fun create(body: String): String {
        val name = body.variable("name").removePrefix("refs/heads/")
        branches = branches + node(name, "2026-12-28T00:00:00Z", "tanuki")
        return """{"data": {"createRef": {"clientMutationId": null}}}"""
    }

    private fun tip(body: String): String {
        val name = body.variable("branch").removePrefix("refs/heads/")
        return """{"data": {"repository": {"ref": {"target": {"oid": "tip-of-$name"}}}}}"""
    }

    private fun uses() =
        """{"data": {"repository": {
          "ref": {"associatedPullRequests": {"nodes": [$from]}}, "pullRequests": {"nodes": [$into]}}}}"""

    private fun oldDetail() =
        """{"id": "R_wrap-old", "target": {"oid": "c40"}, "compare": {"aheadBy": 9, "behindBy": 3},
              "open": {"nodes": []},
              "latest": {"nodes": [{"number": 40, "state": "MERGED", "isDraft": false, "headRefOid": "$merged"}]}}"""

    private fun list(body: String): String {
        val word = body.variable("word")
        val start = body.variable("after").toIntOrNull() ?: 0
        val found = branches.filter { """"name": "$word""" in it || word.isEmpty() }
        val page =
            found
                .drop(start)
                .chunked(PAGE)
                .firstOrNull()
                .orEmpty()
        val next = (start + PAGE).takeIf { it < found.size }?.toString()
        return """{"data": {"viewer": {"login": "tanuki"}, "repository": {
          "id": "R_1", "viewerPermission": "WRITE", "isArchived": false, "defaultBranchRef": {"name": "main"},
          "refs": ${nodes(*page.toTypedArray(), next = next)}}}}"""
    }

    private fun node(
        name: String,
        date: String,
        author: String,
    ) = """{"id": "R_$name", "name": "$name", "target": {"committedDate": "$date", "author": {
      "name": "$author", "avatarUrl": "https://a/$author",
      "user": {"__typename": "User", "login": "$author", "avatarUrl": "https://a/$author"}}}}"""

    private fun BranchesViewModel.names() = state.value.shown(NOW).map { it.name }

    private fun TestScope.delete(
        viewModel: BranchesViewModel,
        name: String,
    ) {
        val list = assertNotNull(viewModel.state.value.list)
        viewModel.perform(BranchesAction.Delete(list.branches.single { it.name == name }))
        advanceUntilIdle()
    }

    private fun String.variable(name: String): String =
        Json
            .parseToJsonElement(this)
            .jsonObject
            .getValue("variables")
            .jsonObject
            .let { it["input"]?.jsonObject ?: it }[name]
            ?.jsonPrimitive
            ?.content
            .orEmpty()

    private companion object {
        const val PAGE = 100
        val REPOSITORY = RepositoryRef("hana-k", "wrap")
        val NOW = Instant.parse("2026-12-30T00:00:00Z")

        fun pull(number: Int) = PullRequestRef("hana-k", "wrap", number)

        const val WRAP_DETAIL =
            """{"id": "R_wrap", "target": {"oid": "c42"}, "compare": {"aheadBy": 7, "behindBy": 2},
              "open": {"nodes": [{"number": 42, "state": "OPEN", "isDraft": false, "headRefOid": "c42"}]},
              "latest": {"nodes": [{"number": 44, "state": "CLOSED", "isDraft": false, "headRefOid": "c42"}]}}"""
    }
}
