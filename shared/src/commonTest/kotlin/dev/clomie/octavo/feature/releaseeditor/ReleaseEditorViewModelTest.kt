package dev.clomie.octavo.feature.releaseeditor

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.release.ReleaseChangesApi
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReleaseEditorViewModelTest : ViewModelTest() {
    private val drafts = savedFile(serializer<ReleaseDrafts>(), ReleaseDrafts())

    /** 送った方法とパスと、その内容 */
    private val sent = mutableListOf<Pair<String, Map<String, String>>>()
    private var stored = release("v0.2.0", isDraft = false, body = "直した所")

    /** 新しいタグは、公開するときに、選んだブランチに付ける */
    @Test
    fun publishesWithNewTag() =
        runTest {
            val viewModel = opened()
            assertFalse(viewModel.state.value.canSave)

            viewModel.perform(ReleaseTagAction.FindTags("v0.3"))
            advanceUntilIdle()
            val choices = viewModel.state.value.tagChoices.items
            assertEquals(listOf(TagChoice("v0.3.0-beta"), TagChoice("v0.3", isNew = true)), choices)
            viewModel.perform(ReleaseTagAction.PickTag(choices.last()))
            viewModel.perform(ReleaseEditorAction.Save("v0.3", "文"))
            advanceUntilIdle()

            assertEquals(
                "POST releases" to
                    mapOf(
                        "tag_name" to "v0.3",
                        "target_commitish" to "main",
                        "name" to "v0.3",
                        "body" to "文",
                        "draft" to "false",
                        "prerelease" to "false",
                        "make_latest" to "true",
                    ),
                sent.single(),
            )
            assertEquals(SavedRelease(ReleaseRef(REPOSITORY, "v0.3")), viewModel.state.value.saved)
            assertEquals(ReleaseDrafts(), drafts.state.value)
        }

    /** 下書きでは、最新版を変えない。今あるタグでは、付ける場所を送らない */
    @Test
    fun savesDraft() =
        runTest {
            val viewModel = opened()

            viewModel.perform(ReleaseTagAction.PickTag(TagChoice("v0.2.0")))
            viewModel.perform(ReleaseTagAction.SetLabel(ReleaseLabel.Prerelease))
            viewModel.perform(ReleaseEditorAction.SetDraft(true))
            viewModel.perform(ReleaseEditorAction.Save("名前", ""))
            advanceUntilIdle()

            assertEquals(
                mapOf(
                    "tag_name" to "v0.2.0",
                    "name" to "名前",
                    "body" to "",
                    "draft" to "true",
                    "prerelease" to "true",
                ),
                sent.single().second,
            )
            assertEquals(SavedRelease(published = null), viewModel.state.value.saved)
        }

    /** 古い版の文を直しただけで、最新版の印を動かさない */
    @Test
    fun updatesPublished() =
        runTest {
            val viewModel = opened(id = 7)
            val state = viewModel.state.value
            assertTrue(state.isPublished)
            assertEquals("直した所", state.text.body)
            assertFalse(state.canSave)

            viewModel.perform(ReleaseEditorAction.Save("v0.2.0", "直した所と、足した所"))
            advanceUntilIdle()

            val (path, body) = sent.single()
            assertEquals("PATCH releases/7", path)
            assertEquals("直した所と、足した所", body["body"])
            assertFalse("make_latest" in body)
            assertFalse("target_commitish" in body)
        }

    @Test
    fun changesLatest() =
        runTest {
            val viewModel = opened(id = 7)

            viewModel.perform(ReleaseTagAction.SetLabel(ReleaseLabel.None))
            viewModel.perform(ReleaseEditorAction.Save("v0.2.0", "直した所"))
            advanceUntilIdle()

            assertEquals("false", sent.single().second["make_latest"])
        }

    /** GitHub が書いた文は、書いてあった文の後に足す */
    @Test
    fun addsNotes() =
        runTest {
            val viewModel = opened()
            viewModel.perform(ReleaseTagAction.PickTag(TagChoice("v0.3", isNew = true)))
            viewModel.perform(ReleaseEditorAction.Write("v0.3", "書いた文\n"))

            viewModel.perform(ReleaseTagAction.WriteNotes)
            advanceUntilIdle()

            assertEquals("書いた文\n\n## What's Changed", viewModel.state.value.text.body)
            assertEquals(mapOf("tag_name" to "v0.3", "target_commitish" to "main"), sent.single().second)
        }

    /** 閉じても続きを書ける。GitHub の内容が変わっていたら、古い内容に戻さない */
    @Test
    fun keepsUnsentText() =
        runTest {
            opened(id = 7).perform(ReleaseEditorAction.Write("v0.2.0", "書きかけ"))
            advanceUntilIdle()

            assertEquals(
                "書きかけ",
                opened(id = 7)
                    .state.value.text.body,
            )
            assertEquals(
                "",
                opened()
                    .state.value.text.body,
            )
            stored = release("v0.2.0", isDraft = false, body = "ほかの人が直した")
            assertEquals(
                "ほかの人が直した",
                opened(id = 7)
                    .state.value.text.body,
            )
        }

    @Test
    fun discardsUnsentText() =
        runTest {
            val viewModel = opened(id = 7)
            viewModel.perform(ReleaseEditorAction.Write("v0.2.0", "書きかけ"))

            viewModel.perform(ReleaseEditorAction.Discard)
            advanceUntilIdle()

            assertEquals(ReleaseDrafts(), drafts.state.value)
        }

    /** 下書きは、初めは下書きのまま直し、選び直すと公開する */
    @Test
    fun publishesStoredDraft() =
        runTest {
            stored = release("v0.3", isDraft = true, body = "", target = "topic")
            val viewModel = opened(id = 7)
            val state = viewModel.state.value
            assertTrue(state.staysDraft)
            assertEquals("topic", state.newTagTarget)
            assertEquals("v0.2.0", state.previous)

            viewModel.perform(ReleaseEditorAction.SetDraft(false))
            viewModel.perform(ReleaseEditorAction.Save("v0.3", ""))
            advanceUntilIdle()

            val body = sent.single().second
            assertEquals(
                listOf("false", "topic", "true"),
                listOf("draft", "target_commitish", "make_latest").map(body::get),
            )
        }

    /** 試しの版の下書きは、最新版にしない。試しの版は、前の試しの版と比べる */
    @Test
    fun readsPrereleaseDraft() =
        runTest {
            stored = release("v0.3", isDraft = true, body = "", isPrerelease = true)
            val viewModel = opened(id = 7)
            assertEquals(ReleaseLabel.Prerelease, viewModel.state.value.text.label)
            assertEquals("v0.3.0-beta", viewModel.state.value.previous)

            viewModel.perform(ReleaseTagAction.SetLabel(ReleaseLabel.None))

            assertEquals("v0.2.0", viewModel.state.value.previous)
        }

    /** タグを選んでいない下書きは、公開できない */
    @Test
    fun keepsUntaggedDraft() =
        runTest {
            stored = release("", isDraft = true, body = "")
            val viewModel = opened(id = 7)
            assertTrue(viewModel.state.value.canSave)

            viewModel.perform(ReleaseEditorAction.SetDraft(false))

            assertFalse(viewModel.state.value.canSave)
        }

    @Test
    fun tellsRefusal() =
        runTest {
            val viewModel = opened()
            viewModel.perform(ReleaseTagAction.PickTag(TagChoice("used")))

            viewModel.perform(ReleaseEditorAction.Save("used", ""))
            advanceUntilIdle()

            assertEquals("tag_name: already_exists", viewModel.state.value.progress.error)
            assertNull(viewModel.state.value.saved)
            assertTrue(viewModel.state.value.canSave)
        }

    private suspend fun TestScope.opened(id: Long? = null): ReleaseEditorViewModel {
        val (gitHub) =
            fakeRestGitHub { request, body ->
                val path =
                    request.url.encodedPath
                        .substringAfter("/repos/toga4/octavo", "graphql")
                        .removePrefix("/")
                when {
                    path == "graphql" -> respond(query(body))
                    path.isEmpty() -> respond("""{"default_branch": "main"}""")
                    path == "releases/latest" -> respond("""{"id": 7}""")
                    request.method == HttpMethod.Get -> respond(stored)
                    else -> change(request.method, path, body)
                }
            }
        val viewModel =
            ReleaseEditorViewModel(
                ReleaseSubject(REPOSITORY, id),
                ReleaseEditorApi(gitHub),
                ReleaseChangesApi(gitHub),
                PeopleApi(gitHub),
                drafts,
            )
        viewModel.perform(ReleaseEditorAction.Load)
        advanceUntilIdle()
        return viewModel
    }

    private fun MockRequestHandleScope.change(
        method: HttpMethod,
        path: String,
        body: String,
    ) = Json.parseToJsonElement(body).jsonObject.let { json ->
        sent += "${method.value} $path" to json.mapValues { it.value.jsonPrimitive.content }
        when {
            path.endsWith("generate-notes") -> {
                respond("""{"name": "v0.3", "body": "## What's Changed"}""")
            }

            json["tag_name"]?.jsonPrimitive?.content == "used" -> {
                respond(
                    """{"message": "Validation Failed", "errors": [{"field": "tag_name", "code": "already_exists"}]}""",
                    HttpStatusCode.UnprocessableEntity,
                )
            }

            else -> {
                respond("{}")
            }
        }
    }

    private fun query(body: String): String {
        val variables = Json.parseToJsonElement(body).jsonObject.getValue("variables") as JsonObject
        val repository =
            when {
                "refs/tags/" in body && "word" in variables -> {
                    """{"refs": ${nodes("""{"name": "v0.3.0-beta"}""")}}"""
                }

                "tag" in variables -> {
                    """{"ref": null}"""
                }

                else -> {
                    """{"releases": {"nodes": [
                    {"tagName": "v0.3.0-beta", "isDraft": false, "isPrerelease": true},
                    {"tagName": "v0.2.0", "isDraft": false, "isPrerelease": false}]}}"""
                }
            }
        return """{"data": {"repository": $repository}}"""
    }

    private fun release(
        tag: String,
        isDraft: Boolean,
        body: String,
        target: String = "main",
        isPrerelease: Boolean = false,
    ) = """{"id": 7, "tag_name": "$tag", "target_commitish": "$target", "name": "$tag", "body": "$body",
      "draft": $isDraft, "prerelease": $isPrerelease}"""

    private companion object {
        val REPOSITORY = RepositoryRef("toga4", "octavo")
    }
}
