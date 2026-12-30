package dev.clomie.octavo.core.actions

import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ActionsApiTest {
    @Test
    fun sendsEveryOperation() =
        runTest {
            val sent = mutableListOf<Pair<String, String>>()
            val gitHub =
                fakeRestGitHub { request, body ->
                    assertEquals(HttpMethod.Post, request.method)
                    sent += request.url.encodedPath to body
                    respond("{}", HttpStatusCode.Created)
                }.first
            val api = ActionsApi(gitHub)
            val run = RunRef(RepositoryRef("toga4", "octavo"), 22)

            api.rerun(run)
            api.rerunFailedJobs(run, withDebugLog = true)
            api.rerunJob(JobRef(run, 11))
            api.cancel(run)
            api.forceCancel(run)
            api.approve(run)

            assertEquals(
                listOf(
                    "/repos/toga4/octavo/actions/runs/22/rerun" to "{}",
                    "/repos/toga4/octavo/actions/runs/22/rerun-failed-jobs" to """{"enable_debug_logging":true}""",
                    "/repos/toga4/octavo/actions/jobs/11/rerun" to "{}",
                    "/repos/toga4/octavo/actions/runs/22/cancel" to "{}",
                    "/repos/toga4/octavo/actions/runs/22/force-cancel" to "{}",
                    "/repos/toga4/octavo/actions/runs/22/approve" to "{}",
                ),
                sent,
            )
        }
}
