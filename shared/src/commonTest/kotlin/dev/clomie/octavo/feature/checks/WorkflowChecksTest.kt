package dev.clomie.octavo.feature.checks

import dev.clomie.octavo.core.checks.CauseApi
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.checks.PullSubject
import dev.clomie.octavo.core.checks.appCheck
import dev.clomie.octavo.core.checks.checksResponse
import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.core.checks.statusContext
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WorkflowChecksTest {
    /** 対処の要るワークフローを先に並べる。GitHub Actions ではないものは、1 つにまとめる */
    @Test
    fun groupsByWorkflow() =
        runTest {
            val gitHub =
                fakeGitHub {
                    checksResponse(
                        job("skip", "SKIPPED", workflow = "Nightly"),
                        job("docs", workflow = "Docs"),
                        job("api", workflow = "API"),
                        job("build", conclusion = null, workflow = "Preview"),
                        job("lint", "FAILURE"),
                        job("format"),
                        job("release", "SKIPPED"),
                        appCheck("scan", "SUCCESS"),
                        statusContext("deploy", "SUCCESS"),
                    )
                }

            val groups = ChecksApi(gitHub, CauseApi(gitHub)).load(PullSubject).checks.byWorkflow()

            assertEquals(listOf("CI", "Preview", "API", "Docs", null, "Nightly"), groups.map { it.name })
            assertEquals(listOf("lint"), groups.first().failed.map { it.name })
            assertEquals(listOf("format", "release"), groups.first().finished.map { it.name })
            assertEquals(listOf("deploy", "scan"), groups.single { it.name == null }.passed.map { it.name })
        }
}
