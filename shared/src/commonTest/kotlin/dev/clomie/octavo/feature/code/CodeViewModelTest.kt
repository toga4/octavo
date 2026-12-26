package dev.clomie.octavo.feature.code

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CodeViewModelTest : ViewModelTest() {
    private val octavo = RepositoryRef("toga4", "octavo")

    /** 版の名前と、それが指すコミット */
    private val heads = mutableMapOf("HEAD" to "c1", "main" to "c1", "v1" to "c2")

    /** コミットの先頭 2 文字によらず、どの版も同じ中身にする */
    private val folders =
        mutableMapOf(
            "" to listOf("README.md", "app/", "docs/", "lib@"),
            "app" to listOf("src/"),
            "app/src" to listOf("App.kt", "link~"),
            "docs" to listOf("a.md"),
        )

    /** 読んだ GraphQL の場所。`コミット:パス` の形にする */
    private val places = mutableListOf<String>()
    private val rest = mutableListOf<String>()
    private var isCut = false
    private var isOffline = false

    @Test
    fun showsRootAndReadme() =
        runTest {
            val viewModel = loadedViewModel()

            val state = viewModel.state.value
            assertEquals("main", state.revision)
            assertEquals("c1", state.commit)
            // フォルダーを先に並べる
            assertEquals(listOf("app", "docs", "lib", "README.md"), viewModel.labels)
            assertEquals("README.md", state.readme?.path)
            // すべてのファイルは、名前で探すまで読まない
            assertEquals(listOf("readme"), rest)
        }

    /** 中身がフォルダー 1 つだけなら、その先も続けて開く */
    @Test
    fun opensFolder() =
        runTest {
            val viewModel = loadedViewModel()
            places.clear()

            viewModel.perform(CodeAction.Toggle("app"))
            assertTrue(viewModel.rows.first().isReading)
            advanceUntilIdle()

            assertEquals(listOf("app/src", "  App.kt", "  link", "docs", "lib", "README.md"), viewModel.labels)
            assertEquals(listOf("c1:app", "c1:app/src"), places)
            // 閉じてもう一度開いても、読み直さない
            repeat(2) { viewModel.perform(CodeAction.Toggle("app")) }
            advanceUntilIdle()
            assertEquals(2, places.size)
        }

    @Test
    fun knowsKinds() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.perform(CodeAction.Toggle("app"))
            advanceUntilIdle()

            val entries = viewModel.rows.associate { it.entry.path to it.entry }
            assertEquals(CodeEntry.Kind.Link, entries.getValue("app/src/link").kind)
            assertEquals(CodeEntry.Kind.Submodule, entries.getValue("lib").kind)
            assertEquals(CodePlace(RepositoryRef("hana-k", "lib"), "5ab"), entries.getValue("lib").submodule)
        }

    /** 開けなかったフォルダーは閉じ、もう一度押すと読み直す */
    @Test
    fun closesFolderAfterFailure() =
        runTest {
            val viewModel = loadedViewModel()
            isOffline = true
            viewModel.perform(CodeAction.Toggle("docs"))
            advanceUntilIdle()

            assertEquals("Bad Gateway", viewModel.state.value.folderError)
            assertEquals(emptySet(), viewModel.state.value.open)

            isOffline = false
            viewModel.perform(CodeAction.Toggle("docs"))
            advanceUntilIdle()
            assertNull(viewModel.state.value.folderError)
            assertTrue("  a.md" in viewModel.labels)
        }

    /** 版を変えても、開いたフォルダーは開いたままにする */
    @Test
    fun keepsOpenFoldersAfterSelectingTag() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.perform(CodeAction.Toggle("docs"))
            advanceUntilIdle()
            places.clear()

            viewModel.perform(CodeAction.SelectRef(RefChoice("v1", isTag = true)))
            assertEquals(emptyList(), viewModel.labels)
            advanceUntilIdle()

            assertEquals("c2", viewModel.state.value.commit)
            assertTrue("  a.md" in viewModel.labels)
            assertTrue(places.drop(1).all { it.startsWith("c2:") }, "$places")
        }

    /** 戻ってくるたびに確かめ、ブランチが進んだときだけ読み直す */
    @Test
    fun readsAgainOnlyAfterPush() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(listOf("readme"), rest)

            heads["main"] = "c3"
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertEquals("c3", viewModel.state.value.commit)
            assertEquals(listOf("readme", "readme"), rest)
        }

    /** フォルダーの URL から開いたら、その場所まで開いて見せる */
    @Test
    fun opensLinkedFolder() =
        runTest {
            val viewModel = loadedViewModel(CodePlace(octavo, "main", "app/src"))

            assertTrue("  App.kt" in viewModel.labels)
            assertEquals("app/src", viewModel.state.value.target)
            viewModel.perform(CodeAction.TargetShown)
            assertNull(viewModel.state.value.target)
        }

    /** リンクは、ブランチとタグのどちらを指すかを伝えない */
    @Test
    fun tellsLinkedTag() =
        runTest {
            assertEquals(true, loadedViewModel(CodePlace(octavo, "v1", "docs")).state.value.isTag)
            assertEquals(false, loadedViewModel(CodePlace(octavo, "main", "docs")).state.value.isTag)
        }

    @Test
    fun findsFilesByName() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.perform(CodeAction.Search(""))
            advanceUntilIdle()
            assertEquals(listOf("readme"), rest)

            isCut = true
            viewModel.perform(CodeAction.Search("app"))
            assertNull(
                viewModel.state.value.search
                    ?.hits,
            )
            advanceUntilIdle()

            val search = viewModel.state.value.search
            assertEquals(listOf("app/src/App.kt"), search?.hits)
            assertEquals(true, search?.isCut)
            viewModel.perform(CodeAction.Search("md"))
            advanceUntilIdle()
            assertEquals(
                listOf("README.md", "docs/a.md"),
                viewModel.state.value.search
                    ?.hits,
            )
            // 同じコミットのファイルは、1 回だけ読む
            assertEquals(listOf("readme", "trees/c1"), rest)
            viewModel.perform(CodeAction.CloseSearch)
            assertNull(viewModel.state.value.search)
        }

    /** 探している間に版を変えたら、新しい版の中を探し直す */
    @Test
    fun searchesSelectedRevision() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.perform(CodeAction.Search("app"))
            advanceUntilIdle()

            viewModel.perform(CodeAction.SelectRef(RefChoice("v1", isTag = true)))
            advanceUntilIdle()

            assertEquals(listOf("trees/c1", "trees/c2"), rest.filter { it != "readme" })
            assertEquals(
                listOf("app/src/App.kt"),
                viewModel.state.value.search
                    ?.hits,
            )
        }

    @Test
    fun findsBranchesAndTags() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(CodeAction.FindRefs(""))
            advanceUntilIdle()

            assertEquals(
                listOf(RefChoice("main", isTag = false), RefChoice("v1", isTag = true)),
                viewModel.state.value.refs.items,
            )
        }

    @Test
    fun allowsEmptyRepository() =
        runTest {
            heads.clear()
            val viewModel = loadedViewModel()

            assertTrue(viewModel.state.value.isEmpty)
            assertNull(viewModel.state.value.progress.error)
        }

    private val CodeViewModel.rows get() = state.value.run { codeRows(folders, open) }
    private val CodeViewModel.labels get() = rows.map { "  ".repeat(it.depth) + it.label }

    private suspend fun TestScope.loadedViewModel(target: CodePlace? = null): CodeViewModel {
        val gitHub = gitHub()
        val clock = testDispatcher()
        val viewModel =
            CodeViewModel(octavo, CodeApi(gitHub), DocumentApi(gitHub, clock), RefApi(gitHub), target, clock)
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun gitHub(): GitHubClient =
        fakeRestGitHub { request, body ->
            val path = request.url.encodedPath
            when {
                isOffline -> {
                    status(HttpStatusCode.BadGateway, "Bad Gateway")
                }

                path.endsWith("/readme") -> {
                    rest += "readme"
                    respond("""<div id="readme" class="md" data-path="README.md"><p>説明</p></div>""")
                }

                "/git/trees/" in path -> {
                    rest += "trees/" + path.substringAfterLast('/')
                    val files = listOf("README.md", "app/src/App.kt", "docs/a.md")
                    val tree = files.joinToString { """{"path": "$it", "type": "blob"}""" }
                    respond("""{"tree": [{"path": "app", "type": "tree"}, $tree], "truncated": $isCut}""")
                }

                "refPrefix" in body -> {
                    val name = if ("refs/heads/" in body) "main" else "v1"
                    respond("""{"data": {"repository": {"refs": ${nodes("""{"name": "$name"}""")}}}}""")
                }

                else -> {
                    respond("""{"data": {"repository": ${answer(body)}}}""")
                }
            }
        }.first

    /** 変数にある `版:パス`・`版^{commit}`・`refs/tags/版` の答えを、問い合わせの別名に合わせて返す */
    private fun answer(body: String): JsonObject {
        val variables =
            Json
                .parseToJsonElement(body)
                .jsonObject
                .getValue("variables")
                .jsonObject
        val fields =
            variables
                .filterKeys { it != "owner" && it != "repo" }
                .map { (name, value) -> name.replace("place", "folder") to resolve(value.jsonPrimitive.content) }
        val branch = if (heads.isEmpty()) JsonNull else Json.parseToJsonElement("""{"name": "main"}""")
        return JsonObject(fields.toMap() + ("defaultBranchRef" to branch))
    }

    private fun resolve(expression: String) =
        if (expression.endsWith("^{commit}")) {
            heads[expression.removeSuffix("^{commit}")]
                ?.let { JsonObject(mapOf("oid" to JsonPrimitive(it))) }
                ?: JsonNull
        } else if (expression.startsWith("refs/tags/")) {
            if (expression == "refs/tags/v1") Json.parseToJsonElement("""{"name": "v1"}""") else JsonNull
        } else {
            places += expression
            val (revision, path) = expression.split(':')
            folders[path]
                ?.takeIf { revision in heads || revision in heads.values }
                ?.let { names ->
                    Json.parseToJsonElement("""{"entries": [${names.joinToString(transform = ::entry)}]}""")
                }
                ?: JsonNull
        }

    /** 名前の末尾の記号で、種類を決める */
    private fun entry(name: String): String =
        when (name.last()) {
            '/' -> {
                """{"name": "${name.dropLast(1)}", "type": "tree", "mode": 16384}"""
            }

            '~' -> {
                """{"name": "${name.dropLast(1)}", "type": "blob", "mode": 40960}"""
            }

            '@' -> {
                """{"name": "${name.dropLast(1)}", "type": "commit", "mode": 57344,
                  "submodule": {"gitUrl": "https://github.com/hana-k/lib.git", "subprojectCommitOid": "5ab"}}"""
            }

            else -> {
                """{"name": "$name", "type": "blob", "mode": 33188}"""
            }
        }
}
