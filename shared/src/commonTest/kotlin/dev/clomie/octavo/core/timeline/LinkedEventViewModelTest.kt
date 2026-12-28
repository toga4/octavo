package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LinkedEventViewModelTest : ViewModelTest() {
    /** GitHub に無い番号も、探し続けないように、見つからなかったことを残す */
    @Test
    fun findsEvents() =
        runTest {
            val (gitHub, _) =
                fakeRestGitHub { request, _ ->
                    if (request.url.encodedPath == "/repos/toga4/octavo/issues/events/40941943882") {
                        respond("""{"node_id": "locked"}""")
                    } else {
                        status(HttpStatusCode.NotFound, "Not Found")
                    }
                }
            val viewModel = LinkedEventViewModel(IssueRef("toga4", "octavo", 12), TimelineApi(gitHub))

            viewModel.find(40941943882)
            viewModel.find(9)

            assertEquals(mapOf(40941943882 to "locked", 9L to null), viewModel.ids.first { it.size == 2 })
        }
}
