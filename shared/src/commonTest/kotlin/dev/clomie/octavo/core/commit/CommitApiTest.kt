package dev.clomie.octavo.core.commit

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.Credentials
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.testEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CommitApiTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val edit = LineEdit(CodePlace(octavo, "main", "src/a.kt"), "c0ffee", LineRange(2), listOf("B"))
    private var file = "a\r\nb\r\n".encodeToByteArray()
    private var latest = "blob-1"
    private var branches = emptyList<String>()
    private val sent = mutableListOf<JsonObject>()
    private val paths = mutableListOf<String>()

    /** 直していない行と改行を変えず、ブランチの先端に重ねる */
    @Test
    fun commitsToTip() =
        runTest {
            val commit = api().commit(edit, "main", "Update a.kt")

            assertEquals("c0ffee2", commit)
            val input = sent.single()
            assertEquals(
                mapOf("repositoryNameWithOwner" to "toga4/octavo", "branchName" to "main"),
                input.getValue("branch").jsonObject.mapValues { it.value.jsonPrimitive.content },
            )
            assertEquals("tip", input.text("expectedHeadOid"))
            assertEquals("Update a.kt", input.getValue("message").jsonObject.text("headline"))
            val addition = input.additions().single()
            assertEquals("src/a.kt", addition.text("path"))
            assertEquals("a\r\nB\r\n", Base64.decode(addition.text("contents")).decodeToString())
            // シンボリックリンクが指す先のファイルを読まないように、ファイルの場所ではなく ID で読む
            assertEquals(listOf("/repos/toga4/octavo/git/blobs/blob-1"), paths)
        }

    /** 見ていた版から変わったファイルの、別の行を書き換えない */
    @Test
    fun refusesChangedFile() =
        runTest {
            latest = "blob-2"

            val failure = assertFailsWith<GitHubException.Refused> { api().commit(edit, "main", "Update a.kt") }

            assertEquals("This file has changed on main since you opened it", failure.message)
            assertEquals(emptyList(), sent)
        }

    /** 読めない文字を別の文字に置き換えて、書き戻さない */
    @Test
    fun refusesOtherEncodings() =
        runTest {
            file = byteArrayOf(0x82.toByte(), 0xA0.toByte(), 0x0A, 0x62)

            val _ = assertFailsWith<GitHubException.Refused> { api().commit(edit, "main", "Update a.kt") }

            assertEquals(emptyList(), sent)
        }

    /** 名前は、使っていない番号のうち、いちばん小さいものにする */
    @Test
    fun namesBranchLikeWeb() =
        runTest {
            branches = listOf("hana-k-patch-1", "hana-k-patch-3", "x-hana-k-patch-2")

            assertEquals("hana-k-patch-2", api().createBranch(octavo, "c0ffee"))

            assertEquals(
                mapOf("repositoryId" to "R_1", "name" to "refs/heads/hana-k-patch-2", "oid" to "c0ffee"),
                sent.single().mapValues { it.value.jsonPrimitive.content },
            )
        }

    /** ワークフローを変えるときだけ、普段のログインでは頼まない許可を足すように頼む */
    @Test
    fun asksWorkflowScope() =
        runTest {
            val session = fakeSession(FakeTokenStore("token-1")).apply { restore() }
            val granted = mutableListOf<String?>()
            val engine =
                testEngine { request ->
                    val body = request.body.toByteArray().decodeToString()
                    val isAllowed = request.headers["Authorization"] == "Bearer token-2"
                    if ("createCommitOnBranch" in body) granted += request.headers["Authorization"]
                    respond(
                        if ("createCommitOnBranch" in body &&
                            !isAllowed
                        ) {
                            FORBIDDEN
                        } else {
                            answer(request.url.encodedPath, body)
                        },
                        headers = headersOf("X-OAuth-Scopes", if (isAllowed) "repo, workflow" else "repo"),
                    )
                }
            val api = CommitApi(GitHubClient(engine, session))
            val workflow = edit.copy(place = edit.place.copy(path = ".github/workflows/ci.yaml"))

            val commit = async { api.commit(workflow, "main", "Update ci.yaml") }
            val waiting = session.state.first { it is Session.State.SignedIn && it.needsScopes }
            assertEquals("workflow", (waiting as Session.State.SignedIn).extraScope)
            session.signIn(Credentials("token-2"))

            assertEquals("c0ffee2", commit.await())
            assertEquals(listOf<String?>("Bearer token-1", "Bearer token-2"), granted)
        }

    private suspend fun api(): CommitApi {
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                if (path == "/graphql") {
                    if ("input" in body) {
                        val variables =
                            Json
                                .parseToJsonElement(body)
                                .jsonObject
                                .getValue("variables")
                                .jsonObject
                        variables["input"]?.let { sent += it.jsonObject }
                    }
                    respond(answer(path, body))
                } else {
                    paths += path
                    respond(file)
                }
            }
        return CommitApi(gitHub)
    }

    private fun answer(
        path: String,
        body: String,
    ): String =
        when {
            path != "/graphql" -> {
                file.decodeToString()
            }

            "createCommitOnBranch" in body -> {
                """{"data": {"result": {"commit": {"oid": "c0ffee2"}}}}"""
            }

            "createRef" in body -> {
                """{"data": {"createRef": {"clientMutationId": null}}}"""
            }

            "refPrefix" in body -> {
                val nodes = branches.joinToString { """{"name": "$it"}""" }
                """{"data": {"repository": {"id": "R_1", "refs": {"nodes": [$nodes]}}}}"""
            }

            "viewer" in body -> {
                """{"data": {"viewer": {"login": "hana-k"}}}"""
            }

            else -> {
                """{"data": {"repository": {"ref": {"target": {"oid": "tip"}},
                  "read": {"oid": "blob-1"}, "latest": {"oid": "$latest"}}}}"""
            }
        }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun JsonObject.additions() =
        getValue("fileChanges")
            .jsonObject
            .getValue("additions")
            .jsonArray
            .map { it.jsonObject }

    private companion object {
        /** `workflow` の許可が無いときの、GitHub の応答 */
        const val FORBIDDEN =
            """{"data": {"result": null}, "errors": [{"type": "FORBIDDEN", "path": ["result"], "message":
              "hana-k does not have the correct permissions to execute `CreateCommitOnBranch`"}]}"""
    }
}
