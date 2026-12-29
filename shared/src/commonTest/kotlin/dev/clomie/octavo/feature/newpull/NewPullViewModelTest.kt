package dev.clomie.octavo.feature.newpull

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class NewPullViewModelTest : ViewModelTest() {
    private val drafts = savedFile(serializer<PullDrafts>(), PullDrafts())
    private val sent = mutableListOf<JsonObject>()

    /** ブランチごとの、main に無いコミットの文。初めのものだけを返す */
    private var commits = mapOf("fix-line" to listOf("行番号をそろえる\n\n桁が変わるとずれるため"), "add_find" to listOf("1", "2"))
    private var templates = listOf("pull_request_template.md" to "## 概要")
    private var openPull: Int? = null

    /** 最後に push したブランチのうち、まだ PR の無いものから始める */
    @Test
    fun startsFromPushedBranch() =
        runTest {
            val viewModel = opened()

            val state = viewModel.state.value
            assertEquals("main" to "fix-line", state.base to state.draft.head)
            assertEquals("行番号をそろえる", state.title)
            assertEquals("桁が変わるとずれるため\n\n## 概要", state.body)
        }

    @Test
    fun createsDraft() =
        runTest {
            val viewModel = opened()
            viewModel.perform(NewPullAction.SetDraft(true))
            viewModel.perform(NewPullAction.Write("書いた題名", "書いた本文"))
            advanceUntilIdle()

            viewModel.perform(NewPullAction.Create(" 書いた題名 ", "書いた本文"))
            advanceUntilIdle()

            assertEquals(
                mapOf(
                    "repositoryId" to "id-of-octavo",
                    "baseRefName" to "main",
                    "headRefName" to "fix-line",
                    "title" to "書いた題名",
                    "body" to "書いた本文",
                    "draft" to "true",
                ),
                sent.single().mapValues { it.value.jsonPrimitive.content },
            )
            assertEquals(PullRequestRef("toga4", "octavo", 12), viewModel.state.value.created)
            assertFalse(viewModel.state.value.canCreate)
            // 次に作るときも Draft にし、書いた文は残さない
            assertEquals(PullDrafts(createsDraft = true), drafts.state.value)
        }

    /** コミットが 2 つ以上あれば、題名をブランチの名前から作る */
    @Test
    fun followsPickedBranch() =
        runTest {
            val viewModel = opened()

            viewModel.perform(NewPullAction.PickHead("add_find"))
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(listOf("Add find", "## 概要"), listOf(state.title, state.body))
            assertEquals(2, state.comparison?.commits)
        }

    /** 書いた文は、選び直したブランチへ持っていき、前のブランチには残さない */
    @Test
    fun keepsWrittenTextWhenBranchChanges() =
        runTest {
            val viewModel = opened()
            viewModel.perform(NewPullAction.Write("書いた題名", viewModel.state.value.body))
            viewModel.perform(NewPullAction.PickHead("add_find"))
            viewModel.perform(NewPullAction.PickBase("release"))
            advanceUntilIdle()

            assertEquals("書いた題名" to "## 概要", viewModel.state.value.let { it.title to it.body })
            val expected = PullDraft(OCTAVO, "add_find", "release", title = "書いた題名")
            assertEquals(PullDrafts(listOf(expected)), drafts.state.value)
            assertEquals(expected, opened(PullDraft(OCTAVO, "add_find")).state.value.draft)
        }

    /** リンクが決めた文を、端末に残した書きかけより先に使う */
    @Test
    fun usesTextOfLink() =
        runTest {
            drafts.update { it.replace(PullDraft(OCTAVO), PullDraft(OCTAVO, "fix-line", title = "前の題名")) }

            val linked = PullDraft(OCTAVO, "fix-line", "release", "リンクの題名", "リンクの本文")
            val state = opened(linked).state.value

            assertEquals(listOf("release", "リンクの題名", "リンクの本文"), listOf(state.base, state.title, state.body))
        }

    /** GitHub は、同じ 2 つのブランチの PR を 2 つ作らせない */
    @Test
    fun findsOpenPull() =
        runTest {
            openPull = 7

            val state = opened(PullDraft(OCTAVO, "fix-line")).state.value

            assertEquals(PullRequestRef("toga4", "octavo", 7), state.comparison?.pull)
            assertFalse(state.canCreate)
        }

    @Test
    fun refusesWithoutCommits() =
        runTest {
            commits = emptyMap()

            assertFalse(opened(PullDraft(OCTAVO, "fix-line")).state.value.canCreate)
        }

    /** GitHub の Web と同じく、初めから使うのは、決まった名前の雛形だけにする */
    @Test
    fun picksTemplate() =
        runTest {
            templates = listOf("feature.md" to "## 機能", "bug.md" to "## 不具合")
            val viewModel = opened(PullDraft(OCTAVO, "add_find"))
            assertEquals("", viewModel.state.value.body)

            val template =
                viewModel.state.value.target
                    ?.templates
                    .orEmpty()
                    .last()
            viewModel.perform(NewPullAction.PickTemplate(template))

            assertEquals("## 不具合", viewModel.state.value.body)
            assertTrue(viewModel.state.value.canCreate)
        }

    private suspend fun TestScope.opened(draft: PullDraft = PullDraft(OCTAVO)): NewPullViewModel {
        val (gitHub) = fakeRestGitHub { request, body -> respond(answer(request.url.encodedPath, body)) }
        val viewModel = NewPullViewModel(draft, NewPullApi(gitHub), PeopleApi(gitHub), drafts)
        viewModel.perform(NewPullAction.Load)
        advanceUntilIdle()
        return viewModel
    }

    private fun answer(
        path: String,
        body: String,
    ): String {
        if (path.endsWith("/activity")) return ACTIVITIES
        val variables =
            Json
                .parseToJsonElement(body)
                .jsonObject
                .getValue("variables")
                .jsonObject
        return when {
            "createPullRequest" in body -> {
                sent += variables.getValue("input").jsonObject
                """{"data": {"result": {"pullRequest": {"number": 12}}}}"""
            }

            "pullRequestTemplates" in body -> {
                val items = templates.joinToString { """{"filename": "${it.first}", "body": "${it.second}"}""" }
                """{"data": {"repository": {"id": "id-of-octavo", "defaultBranchRef": {"name": "main"},
                    "pullRequestTemplates": [$items]}}}"""
            }

            "viewer" in body -> {
                val opened = nodes(opened("opened"), opened("fix-line", isFork = true))
                """{"data": {"viewer": {"login": "toga4"}, "repository": {
                    "defaultBranchRef": {"name": "main"}, "pullRequests": $opened}}}"""
            }

            else -> {
                val added = commits[variables.getValue("head").jsonPrimitive.content].orEmpty()
                val first = added.take(1).joinToString { """{"message": ${Json.encodeToString(it)}}""" }
                val fork = """{"number": 3, "isCrossRepository": true}"""
                val same = openPull?.let { """{"number": $it, "isCrossRepository": false}""" }
                """{"data": {"repository": {
                    "ref": {"compare": {"aheadBy": ${added.size}, "commits": {"nodes": [$first]}}},
                    "pullRequests": ${nodes(*listOfNotNull(fork, same).toTypedArray())}}}}"""
            }
        }
    }

    private fun opened(
        name: String,
        isFork: Boolean = false,
    ) = """{"headRefName": "$name", "isCrossRepository": $isFork}"""

    private companion object {
        val OCTAVO = RepositoryRef("toga4", "octavo")

        /** 新しい順に並ぶ */
        const val ACTIVITIES = """[
            {"ref": "refs/heads/main", "activity_type": "pr_merge"},
            {"ref": "refs/heads/opened", "activity_type": "push"},
            {"ref": "refs/heads/deleted", "activity_type": "branch_deletion"},
            {"ref": "refs/heads/deleted", "activity_type": "push"},
            {"ref": "refs/heads/fix-line", "activity_type": "force_push"},
            {"ref": "refs/heads/add_find", "activity_type": "branch_creation"}
        ]"""
    }
}
