package dev.clomie.octavo.feature.release

import dev.clomie.octavo.FakeDownloadService
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.download.FileDownloader
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.release.ASSETS
import dev.clomie.octavo.core.release.ReleaseApi
import dev.clomie.octavo.core.release.ReleaseChangesApi
import dev.clomie.octavo.core.release.releaseResponse
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReleaseViewModelTest : ViewModelTest() {
    private val asked = mutableListOf<String>()

    /** 正式な版は、間にある試しの版ではなく、前の正式な版と比べる */
    @Test
    fun comparesWithPreviousRelease() =
        runTest {
            val changes = shown("v0.2.0").changes

            assertEquals("v0.1.202", changes?.previous)
            assertEquals(14, changes?.commits)
            assertTrue(asked.any { "refs/tags/v0.1.202" in it && "refs/tags/v0.2.0" in it })
        }

    @Test
    fun comparesPrereleaseWithAnyRelease() =
        runTest { assertEquals("v0.2.0-beta.1", shown("v0.2.0-beta.2").changes?.previous) }

    /** 初めの版と、新しいものから数えて遠い版には、比べる相手が無い */
    @Test
    fun worksWithoutPreviousRelease() =
        runTest {
            assertNull(shown("v0.1.202").changes)
            val old = shown("v0.0.1")
            assertNull(old.changes)
            assertEquals(false, old.awaitsRows)
            assertNull(old.progress.error)
        }

    /** 変更点の上に入る行を、後から足さない */
    @Test
    fun awaitsChanges() = runTest { assertTrue(viewModel("v0.2.0").state.value.awaitsRows) }

    @Test
    fun reactsAtOnce() =
        runTest {
            val viewModel = viewModel("v0.2.0")
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            viewModel.perform(ReleaseAction.SetReaction(ReactionKind.Hooray, isOn = true))

            val reaction =
                viewModel.state.value.release!!
                    .reactions.items
                    .single()
            assertEquals(4 to true, reaction.count to reaction.isMine)
            advanceUntilIdle()
            assertTrue(asked.any { "addReaction" in it && "RE_1" in it })
        }

    private suspend fun TestScope.shown(tag: String): ReleaseUiState {
        val viewModel = viewModel(tag)
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel.state.value
    }

    private suspend fun TestScope.viewModel(tag: String): ReleaseViewModel {
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                asked += body
                respond(
                    when {
                        request.url.encodedPath != "/graphql" -> ASSETS
                        "addReaction" in body -> """{"data": {"addReaction": {"clientMutationId": null}}}"""
                        "compare(" in body -> """{"data": {"repository": {"ref": {"compare": {"aheadBy": 14}}}}}"""
                        "descriptionHTML" in body -> releaseResponse(tag)
                        else -> RECENT
                    },
                )
            }
        return ReleaseViewModel(
            ReleaseRef(RepositoryRef("toga4", "octavo"), tag),
            ReleaseApi(gitHub),
            ReleaseChangesApi(gitHub),
            FileDownloader(gitHub, FakeDownloadService(), this),
        )
    }

    private companion object {
        const val RECENT =
            """{"data": {"repository": {"releases": {"nodes": [
            {"tagName": "v0.3.0", "isDraft": true, "isPrerelease": false},
            {"tagName": "v0.2.0", "isDraft": false, "isPrerelease": false},
            {"tagName": "v0.2.0-beta.2", "isDraft": false, "isPrerelease": true},
            {"tagName": "v0.2.0-beta.1", "isDraft": false, "isPrerelease": true},
            {"tagName": "v0.1.202", "isDraft": false, "isPrerelease": false}]}}}}"""
    }
}
