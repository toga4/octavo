package dev.clomie.octavo.feature.checks

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.checks.Cause
import dev.clomie.octavo.core.checks.CausePlace
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.Checks
import dev.clomie.octavo.core.checks.ChecksSubject
import dev.clomie.octavo.core.checks.HeldRuns
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.HeldRun
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class ChecksScreens {
    @Test
    fun failed() = render("checks-failed", failedState())

    @Test
    fun failedWhileSameRunIsRunning() = render("checks-failed-same-run", failedState(runningRun = RUN))

    @Test
    fun failedOpened() = render("checks-failed-opened", failedState(), initialOpen = setOf(WORKFLOW, SUPERSEDED))

    /** 失敗したジョブだけか、すべてのジョブかを選んで再実行する */
    @Test
    fun rerunMenu() = render("checks-rerun", failedState(), interact = { tap("Re-run jobs") })

    /** PR に含まれないコミットの結果。PR の番号の代わりに、コミットの番号だけを見せる */
    @Test
    fun ofCommit() = render("checks-commit", failedState().copy(subject = ChecksSubject.Commit(ref.repository, SHA)))

    /** 自分の PR に書いたコメントがあれば、一緒にコピーするかを選べる */
    @Test
    fun failedWithNotes() = render("checks-notes", failedState().copy(isMine = true, notes = notes))

    @Test
    fun failedWithNotesLight() =
        render("checks-notes-light", failedState().copy(isMine = true, notes = notes), darkTheme = false)

    @Test
    fun lightOpened() =
        render("checks-light-opened", failedState(), darkTheme = false, initialOpen = setOf(WORKFLOW, SUPERSEDED))

    /** 前の年に動かした結果 */
    @Test
    fun allPassed() =
        render(
            "checks-passed",
            state(Checks(SHA, emptyList(), emptyList(), passes(9, required = 3), skips(2), emptyList(), emptyList())),
            initialOpen = setOf(WORKFLOW),
            now = NOW + 400.days,
        )

    @Test
    fun running() =
        render(
            "checks-running",
            state(
                Checks(
                    SHA,
                    emptyList(),
                    listOf(running("build (android)", 130), running("screenshot", 55), queued("release")),
                    passes(4),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                ),
                previousDurations =
                    mapOf(
                        (WORKFLOW to "build (android)") to 220.seconds,
                        (WORKFLOW to "screenshot") to 80.seconds,
                    ),
            ),
        )

    /** 失敗したワークフローを先に並べ、成功したものは 1 行にまとめる */
    @Test
    fun severalWorkflows() = render("checks-workflows", severalState)

    @Test
    fun severalWorkflowsLight() =
        render("checks-workflows-light", severalState, darkTheme = false, initialOpen = setOf("Docs", ""))

    private val severalState: ChecksUiState
        get() {
            val state = failedState()
            val checks = state.checks!!
            return state.copy(
                checks =
                    checks.copy(
                        failed = checks.failed.map { if (it.name == "smoke") it.copy(workflow = "Preview") else it },
                        running = checks.running.map { it.copy(workflow = "Preview") },
                        passed =
                            checks.passed +
                                passes(3).map { it.copy(id = "docs/${it.id}", workflow = "Docs") } +
                                passes(1).map {
                                    it.copy(id = "long", workflow = "A workflow with a very long name to be cut off")
                                } +
                                passes(2).map { it.copy(id = "app/${it.id}", workflow = null) },
                        skipped =
                            checks.skipped +
                                skips(1).map { it.copy(id = "nightly", workflow = "Nightly") },
                    ),
            )
        }

    /** 取り消したチェックは、失敗と分け、見出しを開かなくても見せる */
    @Test
    fun cancelled() = render("checks-cancelled", cancelledState)

    @Test
    fun cancelledLight() = render("checks-cancelled-light", cancelledState, darkTheme = false)

    private val cancelledState: ChecksUiState
        get() {
            val cancelled =
                listOf(
                    failure("build (android)", 21, isRequired = true, seconds = 41),
                    failure("smoke", 22, seconds = 12),
                ).map { it.copy(result = CheckNode.Result.Cancelled) }
            val stopped = Cause(listOf("The runner has received a shutdown signal"), place = null)
            return state(
                Checks(SHA, emptyList(), emptyList(), passes(6), skips(1), cancelled, emptyList()),
                causes = mapOf(cancelled[0].id to CauseState.Found(stopped), cancelled[1].id to CauseState.Missing),
            )
        }

    /** fork からの PR では、承認するまで、チェックが 1 つも無い */
    @Test
    fun held() = render("checks-held", heldState(canApprove = true))

    @Test
    fun heldLight() = render("checks-held-light", heldState(canApprove = true), darkTheme = false)

    /** 承認を待っている間も、ほかのチェックの失敗をコピーできる */
    @Test
    fun heldWithFailures() = render("checks-held-failed", failedState().copy(held = heldState(canApprove = true).held))

    /** 承認できない人には、待っていることだけを見せる */
    @Test
    fun heldForOthers() = render("checks-held-others", heldState(canApprove = false))

    private fun heldState(canApprove: Boolean) =
        state(Checks(SHA, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())).copy(
            held =
                HeldRuns(
                    listOf(HeldRun(1, "CI"), HeldRun(2, "A workflow with a very long name to be cut off")),
                    canApprove,
                ),
        )

    @Test
    fun empty() =
        render(
            "checks-empty",
            state(Checks(null, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())),
        )

    @Test
    fun loading() =
        render("checks-loading", ChecksUiState(ChecksSubject.Pull(ref), progress = Progress(isLoading = true)))

    @Test
    fun causesInEveryState() {
        val checks =
            Checks(
                SHA,
                listOf(
                    failure("loading", 1),
                    failure("retry", 2),
                    failure("missing", 3),
                    failure("unlinked", 4).copy(source = CheckSource.CheckRun(4)),
                    failure("long", 5),
                ),
                emptyList(),
                passes(2),
                emptyList(),
                emptyList(),
                emptyList(),
            )
        render(
            "checks-causes",
            state(
                checks,
                causes =
                    mapOf(
                        "CI/loading/1" to CauseState.Loading,
                        "CI/retry/2" to CauseState.Retry,
                        "CI/missing/3" to CauseState.Missing,
                        "CI/unlinked/4" to
                            CauseState.Found(
                                Cause(listOf("リンク切れ"), place = CausePlace("docs/Other.md", 3, position = null)),
                            ),
                        "CI/long/5" to CauseState.Found(longCause),
                    ),
                selected = setOf("CI/long/5"),
            ),
        )
    }

    @Test
    fun failedWithError() =
        render(
            "checks-error",
            failedState().copy(
                progress =
                    dev.clomie.octavo.core.task
                        .Progress(error = "Can't reach GitHub"),
            ),
        )

    private fun render(
        name: String,
        state: ChecksUiState,
        darkTheme: Boolean = true,
        initialOpen: Set<String> = emptySet(),
        now: Instant = NOW,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        ChecksScreen(
            state = state,
            onPerform = {},
            onRefresh = {},
            onBack = {},
            onOpenDiff = {},
            onOpenLog = {},
            onCopy = {},
            initialOpen = initialOpen,
            clock =
                object : Clock {
                    override fun now() = now
                },
        )
    }

    private fun failedState(runningRun: Long = OTHER_RUN): ChecksUiState {
        val lint = failure("lint", 11, isRequired = true, seconds = 72)
        val test = failure("test (android)", 12, isRequired = true, seconds = 168)
        val smoke = failure("smoke", 13, seconds = 95)
        val checks =
            Checks(
                sha = SHA,
                failed = listOf(lint, test, smoke),
                running =
                    listOf(
                        running("build (android)", 130, isRequired = true, runId = runningRun),
                        running("screenshot", 55, runId = runningRun),
                    ),
                passed = passes(9, required = 2),
                skipped = skips(3),
                cancelled = emptyList(),
                superseded =
                    listOf(
                        superseded("test (android)", CheckNode.Result.Failed, 3.hours),
                        superseded("format", CheckNode.Result.Failed, 3.hours),
                    ),
            )
        return state(
            checks,
            causes =
                mapOf(
                    lint.id to CauseState.Found(lintCause),
                    test.id to CauseState.Found(testCause),
                    smoke.id to CauseState.Missing,
                ),
            selected = setOf(lint.id, test.id),
            previousDurations =
                mapOf(
                    (WORKFLOW to "build (android)") to 220.seconds,
                    (WORKFLOW to "screenshot") to 80.seconds,
                ),
        )
    }

    private val notes =
        (1..4).map { Note(it, ref, "a.kt", DiffSide.After, it, it, listOf("val a = 1"), "直して") }

    private val lintCause =
        Cause(
            listOf(
                "ui/diff/DiffLine.kt",
                "26:9 error: hanging を宣言した行と使う行が離れています。使う直前で宣言してください",
                "32:21 error: 1 行は 100 文字以内にしてください",
            ),
            place = CausePlace("ui/diff/DiffLine.kt", 26, DiffPosition("ui/diff/DiffLine.kt", line = 26)),
        )

    private val testCause =
        Cause(
            listOf(
                "DiffListTest > 閉じたグループを開くと、元の行がすべて戻る FAILED",
                "expected: 24 but was: 21",
                "at DiffListTest.kt:41",
                "86 tests completed, 1 failed",
            ),
            place = CausePlace("shared/src/DiffListTest.kt", 41, DiffPosition("shared/src/DiffListTest.kt", line = 41)),
        )

    private val longCause =
        Cause(
            listOf(
                "e: file:///home/runner/work/octavo/octavo/shared/src/androidHostTest/kotlin/dev/clomie/octavo/AppTest.kt:36:13 Unresolved reference 'waitUntilExactlyOneExists'.",
                "e: file:///home/runner/work/octavo/octavo/shared/src/androidHostTest/kotlin/dev/clomie/octavo/AppTest.kt:49:13 Unresolved reference 'waitUntilExactlyOneExists'.",
                "> Task :shared:compileAndroidHostTest FAILED",
                "Lint found 1 error. First failure:",
                "/home/runner/work/octavo/octavo/androidApp/src/main/AndroidManifest.xml:5: Error: The attribute android:allowBackup is deprecated from Android 12",
                "1 error",
            ),
            more = 14,
            place =
                CausePlace(
                    "shared/src/androidHostTest/kotlin/dev/clomie/octavo/AppTest.kt",
                    36,
                    DiffPosition("shared/src/androidHostTest/kotlin/dev/clomie/octavo/AppTest.kt", line = 36),
                ),
        )

    private fun state(
        checks: Checks,
        causes: Map<String, CauseState> = emptyMap(),
        selected: Set<String> = emptySet(),
        previousDurations: Map<Pair<String?, String>, Duration> = emptyMap(),
    ) = ChecksUiState(
        ChecksSubject.Pull(ref),
        checks,
        causes = causes,
        previousDurations = previousDurations,
        selected = selected,
    )

    private fun check(
        name: String,
        id: Long,
        result: CheckNode.Result,
        isRequired: Boolean = false,
        started: Instant? = NOW - 8.minutes,
        seconds: Long? = null,
        runId: Long = RUN,
    ) = Check(
        id = "$WORKFLOW/$name/$id",
        name = name,
        workflow = WORKFLOW,
        result = result,
        isRequired = isRequired,
        startedAt = started,
        completedAt = if (seconds == null || started == null) null else started + seconds.seconds,
        source = CheckSource.ActionsJob(id, runId),
        url = "https://github.com/toga4/octavo/actions/runs/5000/job/$id",
        description = null,
    )

    private fun failure(
        name: String,
        id: Long,
        isRequired: Boolean = false,
        seconds: Long = 60,
    ) = check(name, id, CheckNode.Result.Failed, isRequired, seconds = seconds)

    private fun running(
        name: String,
        elapsedSeconds: Long,
        isRequired: Boolean = false,
        runId: Long = OTHER_RUN,
    ) = check(
        name,
        name.hashCode().toLong(),
        CheckNode.Result.Running,
        isRequired,
        started = NOW - elapsedSeconds.seconds,
        runId = runId,
    )

    private fun queued(name: String) = check(name, name.hashCode().toLong(), CheckNode.Result.Running, started = null)

    private fun passes(
        count: Int,
        required: Int = 0,
    ) = (1..count).map {
        check("job $it", 100L + it, CheckNode.Result.Passed, isRequired = it <= required, seconds = 20L + it * 9)
    }

    private fun skips(count: Int) =
        (1..count).map { check("optional $it", 200L + it, CheckNode.Result.Skipped, seconds = 0) }

    private fun superseded(
        name: String,
        result: CheckNode.Result,
        age: Duration,
    ) = check(name, name.hashCode().toLong() + 1, result, started = NOW - age, seconds = 60)

    private companion object {
        val ref = PullRequestRef("toga4", "octavo", 42)
        val NOW: Instant = Instant.parse("2026-01-10T00:00:00Z")
        const val SHA = "7be20d1c0ffee"
        const val WORKFLOW = "CI"
        const val RUN = 5000L

        /** 失敗したジョブとは別のワークフローの実行 */
        const val OTHER_RUN = 6000L
    }
}
