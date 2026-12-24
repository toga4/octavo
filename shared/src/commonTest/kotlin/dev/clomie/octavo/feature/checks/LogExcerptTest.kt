package dev.clomie.octavo.feature.checks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 実際の失敗のログを短く切り詰めて、原因の行を選べることを確かめる */
class LogExcerptTest {
    @Test
    fun readsFailedTestOfGradle() {
        val log =
            log(
                "##[group]Run ./gradlew verify",
                "./gradlew --console=plain verify",
                "##[endgroup]",
                "> Task :shared:jvmTest",
                "",
                "PullsViewModelTest[jvm] > keepsListsWhenReloadingFails[jvm] FAILED",
                "    kotlinx.coroutines.test.UncompletedCoroutinesError at TestBuilders.kt:353",
                "",
                "223 tests completed, 1 failed",
                "",
                "> Task :shared:jvmTest FAILED",
                "FAILURE: Build failed with an exception.",
                "* What went wrong:",
                "Execution failed for task ':shared:jvmTest'.",
                "> There were failing tests. See the report at: file:///home/runner/work/octavo/octavo/shared/build/reports/tests/jvmTest/index.html",
                "BUILD FAILED in 10m 2s",
                "##[error]Process completed with exit code 1.",
                "##[group]Run actions/upload-artifact@v7.0.2",
            )

        assertEquals(
            listOf(
                "PullsViewModelTest[jvm] > keepsListsWhenReloadingFails[jvm] FAILED",
                "kotlinx.coroutines.test.UncompletedCoroutinesError at TestBuilders.kt:353",
                "223 tests completed, 1 failed",
                "> Task :shared:jvmTest FAILED",
            ),
            excerptOfLog(log),
        )
    }

    @Test
    fun putsLinesWithLocationBeforeSummaries() {
        val errors =
            (1..8).map {
                "e: file:///home/runner/work/octavo/octavo/shared/src/A.kt:$it:13 Unresolved reference 'x$it'."
            }
        val log =
            log(
                listOf("##[group]Run ./gradlew build", "##[endgroup]") + errors +
                    listOf("1 error", "BUILD FAILED in 4m 5s", "##[error]Process completed with exit code 1."),
            )

        // 場所のある行が先に枠を使い、集計の行は残らない
        assertEquals(errors.take(6), excerptOfLog(log))
    }

    @Test
    fun readsLintErrorWithFile() {
        val log =
            log(
                "##[group]Run ./gradlew verify",
                "##[endgroup]",
                "> Task :androidApp:lintRelease FAILED",
                "/home/runner/work/octavo/octavo/androidApp/src/main/AndroidManifest.xml:5: Error: The attribute android:allowBackup is deprecated from Android 12 [DataExtractionRules]",
                "      android:allowBackup=\"false\"",
                "                           ~~~~~",
                "1 error",
                "##[error]Process completed with exit code 1.",
            )

        assertEquals(
            listOf(
                "> Task :androidApp:lintRelease FAILED",
                "/home/runner/work/octavo/octavo/androidApp/src/main/AndroidManifest.xml:5: Error: The attribute android:allowBackup is deprecated from Android 12 [DataExtractionRules]",
                "1 error",
            ),
            excerptOfLog(log),
        )
    }

    @Test
    fun keepsBuildToolFinalLinesOnlyWhenNothingElseIsFound() {
        val log =
            log(
                "##[group]Run ./gradlew build",
                "##[endgroup]",
                "FAILURE: Build failed with an exception.",
                "BUILD FAILED in 4m 5s",
                "##[error]Process completed with exit code 1.",
            )

        assertEquals(listOf("FAILURE: Build failed with an exception.", "BUILD FAILED in 4m 5s"), excerptOfLog(log))
    }

    @Test
    fun readsProblemMatcherLines() {
        val log =
            log(
                "##[group]run golangci-lint",
                "Running [/home/runner/golangci-lint run  --verbose] in [/home/runner/work/prometheus/prometheus] ...",
                "##[error]model/textparse/nhcbparse_test.go:1684:7: unused-receiver: method receiver 's' is not referenced (revive)",
                "func (s *stubParser) Help() ([]byte, []byte) { return nil, nil }",
                "      ^",
                "##[error]model/textparse/nhcbparse_test.go:1688:7: unused-receiver: method receiver 's' is not referenced (revive)",
                "level=info msg=\"Execution took 6m1.6291571s\"",
                "##[error]issues found",
                "Ran golangci-lint in 361864ms",
            )

        assertEquals(
            listOf(
                "model/textparse/nhcbparse_test.go:1684:7: unused-receiver: method receiver 's' is not referenced (revive)",
                "model/textparse/nhcbparse_test.go:1688:7: unused-receiver: method receiver 's' is not referenced (revive)",
                "issues found",
            ),
            excerptOfLog(log),
        )
    }

    @Test
    fun addsMessageBeforeLocationOnlyError() {
        val log =
            log(
                "##[group]Run cargo clippy",
                "##[endgroup]",
                "error: match expression looks like `matches!` macro",
                "##[error]   --> crates/rust-analyzer/tests/slow-tests/support.rs:423:56",
                "    |",
                "423 |           self.wait_for_message_cond(1, &|msg: &Message| match msg {",
                "##[error]Process completed with exit code 101.",
            )

        assertEquals(
            listOf(
                "error: match expression looks like `matches!` macro",
                "--> crates/rust-analyzer/tests/slow-tests/support.rs:423:56",
            ),
            excerptOfLog(log),
        )
    }

    @Test
    fun readsRunnerShutdown() {
        val log =
            log(
                "##[group]Run ./gradlew verify",
                "##[endgroup]",
                "> Task :shared:jvmTest",
                "##[error]The runner has received a shutdown signal. This can happen when the runner service is stopped.",
                "##[error]The operation was canceled.",
                "Cleaning up orphan processes",
            )

        assertEquals(
            listOf("The runner has received a shutdown signal. This can happen when the runner service is stopped."),
            excerptOfLog(log),
        )
    }

    @Test
    fun readsGoTestFailure() {
        val log =
            log(
                "##[group]Run make test",
                "##[endgroup]",
                "=== RUN   TestRemoteWrite_PerQueueMetricsAfterRelabeling",
                "    reload_test.go:206: time=2026-12-24T05:03:32.862Z level=INFO source=main.go:881 msg=\"Leaving GOMAXPROCS=4\"",
                "--- FAIL: TestRemoteWrite_PerQueueMetricsAfterRelabeling (1.05s)",
                "    reload_test.go:206: time=2026-12-24T05:03:33.025Z level=ERROR source=head.go:887 msg=\"Replaying\"",
                "        \tError:      \tshould never be reached because the remote write relabeling shouldn't yield anything",
                "ok  \tgithub.com/prometheus/prometheus/web\t(cached)",
                "FAIL",
                "FAIL\tgithub.com/prometheus/prometheus/cmd/prometheus\t57.680s",
                "##[error]Process completed with exit code 1.",
            )

        assertEquals(
            listOf(
                "--- FAIL: TestRemoteWrite_PerQueueMetricsAfterRelabeling (1.05s)",
                "Error:       should never be reached because the remote write relabeling shouldn't yield anything",
                "FAIL",
                "FAIL github.com/prometheus/prometheus/cmd/prometheus 57.680s",
            ),
            excerptOfLog(log),
        )
    }

    @Test
    fun readsTestRunnerOutputWithColors() {
        val esc = "\u001B"
        val log =
            log(
                "##[group]Run cargo nextest run",
                "##[endgroup]",
                "$esc[31;1m        FAIL$esc[0m [   0.334s] (  73/2111) $esc[35;1mtokio$esc[0m $esc[36mfs::read_dir::tests$esc[0m::poll_after_join_error",
                "$esc[33;1mwarning$esc[0m: 2035/2111 tests were not run due to $esc[33;1mtest failure$esc[0m",
                "$esc[31;1merror$esc[0m: test run failed",
                "##[error]Process completed with exit code 100.",
            )

        assertEquals(
            listOf(
                "FAIL [   0.334s] (  73/2111) tokio fs::read_dir::tests::poll_after_join_error",
                "error: test run failed",
            ),
            excerptOfLog(log),
        )
    }

    @Test
    fun readsPythonTypeCheck() {
        val log =
            log(
                "##[group]Run tox run -e typing",
                "##[endgroup]",
                "typing: commands[0]> mypy",
                "src/flask/app.py:206: error: Incompatible types in assignment (expression has",
                "type \"Mapping[str, Any]\", base class \"App\" defined the type as \"dict[str, Any]\")",
                "Found 1 error in 1 file (checked 27 source files)",
                "  typing: FAIL code 1 (2.57=setup[1.39]+cmd[1.18] seconds)",
                "##[error]Process completed with exit code 1.",
            )

        assertEquals(
            listOf(
                "src/flask/app.py:206: error: Incompatible types in assignment (expression has",
                "Found 1 error in 1 file (checked 27 source files)",
                "typing: FAIL code 1 (2.57=setup[1.39]+cmd[1.18] seconds)",
            ),
            excerptOfLog(log),
        )
    }

    @Test
    fun ignoresCommandThatMentionsError() {
        val log =
            log(
                "##[group]Run if [ ! -f \"\$artifact\" ]; then",
                "    echo \"::error::Missing expected artifact file\"",
                "##[endgroup]",
                "##[error]Artifact directory does not exist",
                "##[error]Process completed with exit code 1.",
            )

        assertEquals(listOf("Artifact directory does not exist"), excerptOfLog(log))
    }

    @Test
    fun fallsBackToLastLinesOfStep() {
        val log =
            log(
                "##[group]Run ./check.sh",
                "env:",
                "  JAVA_HOME: /usr/lib/jvm",
                "##[endgroup]",
                "checking 1",
                "checking 2",
                "all done, but not fine",
                "##[error]Process completed with exit code 3.",
            )

        assertEquals(listOf("checking 1", "checking 2", "all done, but not fine"), excerptOfLog(log))
    }

    @Test
    fun returnsNothingWhenStepPrintedNothing() {
        val log =
            log(
                "##[group]Run ./check.sh",
                "env:",
                "  JAVA_HOME: /usr/lib/jvm",
                "##[endgroup]",
                "##[error]Process completed with exit code 3.",
            )

        assertEquals(emptyList(), excerptOfLog(log))
    }

    @Test
    fun readsLogThatStartsInTheMiddle() {
        val log = "tial line of a step\n" + log("##[error]Timeout waiting for emulator to boot.")

        assertEquals(listOf("Timeout waiting for emulator to boot."), excerptOfLog(log))
    }

    @Test
    fun cleansLine() {
        assertEquals(
            "error: a b",
            cleanLogLine("\uFEFF2026-12-24T19:01:53.7579657Z \u001B[31;1merror\u001B[0m:\ta b  "),
        )
    }

    @Test
    fun shortensLongLine() {
        val excerpt = excerptOfLog(log("##[error]" + "x".repeat(1000)))

        assertTrue(excerpt.single().length <= 240)
    }

    private fun log(vararg lines: String) = log(lines.toList())

    private fun log(lines: List<String>) = lines.joinToString("\n") { "2026-12-24T19:01:53.7579657Z $it" }
}
