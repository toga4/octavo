package dev.clomie.octavo.feature.run

import androidx.compose.runtime.Composable
import dev.clomie.octavo.core.actions.Gate
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.Step
import dev.clomie.octavo.core.checks.Cause
import dev.clomie.octavo.core.checks.CausePlace
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class RunScreens {
    @Test
    fun failed() = render("run-failed", failedState)

    @Test
    fun failedLight() = render("run-failed-light", failedState, darkTheme = false)

    /** 何回目の実行かの札と、並んだボタンの位置は、再実行のメニューを開いても変わらない */
    @Test
    fun rerunMenu() = renderScreen("run-rerun", interact = { tap("Re-run jobs") }) { Screen(failedState) }

    @Test
    fun running() = render("run-running", runningState)

    private val runningState =
        RunUiState(
            REF,
            run =
                run(
                    RunState.Running,
                    listOf(
                        job("format", 0, 21),
                        job("lint", 0, 70),
                        job("test (android)", 10, null, currentStep = "Run ./gradlew connectedCheck"),
                        job("test (common)", 10, 99),
                        job("build", 10, null, currentStep = "Assemble APK"),
                    ),
                    startedAt = NOW - 192.seconds,
                ),
            pull = PULL.copy(state = PullState.Draft),
        )

    @Test
    fun graph() = render("run-graph", failedState.copy(plan = PLAN, showsGraph = true))

    @Test
    fun graphLight() = render("run-graph-light", failedState.copy(plan = PLAN, showsGraph = true), darkTheme = false)

    /** 一覧にも、流れ図へ切り替えるボタンを出す */
    @Test
    fun listWithPlan() = render("run-list-plan", failedState.copy(plan = PLAN))

    /** 前のジョブを待っている release は、GitHub がまだ返さない */
    @Test
    fun graphRunning() = render("run-graph-running", runningState.copy(plan = PLAN, showsGraph = true))

    @Test
    fun graphOfManyJobs() = render("run-graph-many", manyState)

    @Test
    fun graphFullScreen() =
        renderScreen("run-graph-full", interact = { tap("Full screen") }) { Screen(manyState.copy(pull = PULL)) }

    /** ジョブと依存が多くても、線をたどれる */
    @Test
    fun graphOfTangledJobs() = render("run-graph-tangled", tangledState, darkTheme = false)

    @Test
    fun graphPicked() =
        renderScreen("run-graph-picked", interact = {
            tap("Full screen")
            down(x = 160f, y = 440f)
            advance(1000)
        }) { Screen(tangledState) }

    private val tangledState: RunUiState
        get() {
            val names = TANGLED_JOBS.lines().map { it.substringBefore(':') }
            return RunUiState(
                REF,
                run = run(RunState.Passed, names.map { job(it, 0, 30 + it.length) }),
                plan = TANGLED_PLAN,
                showsGraph = true,
            )
        }

    /** 長い行列と、列を飛ばす依存 */
    private val manyState: RunUiState
        get() {
            val names = listOf("ubuntu", "macos", "windows")
            val tests =
                names.flatMapIndexed { index, os ->
                    (1..5).map {
                        val state = if (index == 1 && it > 3) RunState.Failed else RunState.Passed
                        job("test ($os, $it/5)", 40, 120 + it, state)
                    }
                }
            return RunUiState(
                REF,
                run =
                    run(
                        RunState.Failed,
                        listOf(job("plan", 0, 12), job("lint", 0, 40)) + tests +
                            listOf("format", "types", "docs").map { job("check / $it", 14, 60) } +
                            job("a-job-with-a-very-long-name-that-does-not-fit", 14, 80) +
                            job("package", 130, 190, RunState.Skipped) +
                            job("all required jobs", 191, 192, RunState.Failed),
                    ),
                plan = MANY_PLAN,
                showsGraph = true,
            )
        }

    @Test
    fun waiting() =
        render("run-waiting", waitingState(Gate(1, "production", listOf("toga4"), canReview = true, opensAt = null)))

    /** 承認できるものが 2 つ以上あれば、選んで承認する */
    @Test
    fun waitingForSeveral() =
        render(
            "run-waiting-several",
            waitingState(
                Gate(1, "production", listOf("toga4"), canReview = true, opensAt = null),
                Gate(2, "staging", listOf("toga4"), canReview = true, opensAt = null),
                Gate(3, "an-environment-with-a-very-long-name", listOf("hana-k", "release-team"), false, null),
                Gate(4, "canary", emptyList(), canReview = false, opensAt = NOW + 12.minutes),
            ),
            darkTheme = false,
        )

    @Test
    fun waitingForOther() =
        render(
            "run-waiting-other",
            waitingState(Gate(1, "production", listOf("hana-k"), canReview = false, opensAt = null)),
        )

    /** fork からの PR の実行は、承認するまで、ジョブが無い */
    @Test
    fun held() = render("run-held", heldState(canApprove = true))

    @Test
    fun heldForOthers() = render("run-held-others", heldState(canApprove = false), darkTheme = false)

    private fun heldState(canApprove: Boolean) =
        RunUiState(
            REF,
            run =
                run(RunState.Waiting, emptyList()).copy(
                    actor = Actor("hana-k", avatarUrl = null, isPerson = true),
                    isHeld = true,
                ),
            pull = PULL.copy(canApprove = canApprove),
        )

    private fun waitingState(vararg gates: Gate) =
        RunUiState(
            REF,
            run =
                run(
                    RunState.Waiting,
                    listOf(job("build", 0, 46), job("sign", 46, 64), job("publish", null, null, RunState.Waiting)),
                    startedAt = NOW - 6.minutes,
                ).copy(workflow = "Release", number = 41, title = "v0.1.203 を公開する", branch = "main"),
            artifacts =
                listOf(
                    Artifact(1, "octavo-0.1.203.apk", 11_600_000, NOW + 14.days, isExpired = false),
                    Artifact(2, "screens", 22_400_000, NOW + 20.hours, isExpired = false),
                    Artifact(3, "test-reports-of-a-very-long-matrix-name-ubuntu-latest", 18_000, NOW, isExpired = true),
                    Artifact(4, "coverage-of-a-very-long-matrix-name-ubuntu-latest", 18_000, NOW + 400.days, false),
                ),
            downloads = mapOf("artifact:1" to DownloadState.Running(7_100_000, 11_600_000)),
            gates = gates.asList(),
        )

    @Test
    fun passed() =
        render(
            "run-passed",
            RunUiState(
                REF,
                run =
                    run(
                        RunState.Passed,
                        listOf(
                            job("build (ubuntu-latest, 21, release, with-a-very-long-matrix-name)", 0, 95),
                            job("lint", 0, 70),
                            job("cancelled", 30, 31, RunState.Cancelled),
                            job("release", 95, 95, RunState.Skipped),
                        ),
                    ),
            ),
        )

    /** PR とジョブの依存を、まだ読んでいない */
    @Test
    fun awaitingRows() = render("run-awaiting", failedState.copy(pull = null, awaitsRows = true))

    /** 一覧から開いて、まだ読み終えていない */
    @Test
    fun opening() =
        render("run-opening", RunUiState(REF, progress = Progress(isLoading = true), knownTitle = "差分の行を折り返す"))

    private fun render(
        name: String,
        state: RunUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) { Screen(state) }

    @Composable
    private fun Screen(state: RunUiState) =
        RunScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onBack = {},
            onOpen = {},
            onShare = {},
            onCopy = {},
            clock =
                object : Clock {
                    override fun now() = NOW
                },
        )

    private val failedState: RunUiState
        get() {
            val lint = job("lint", 0, 72, RunState.Failed)
            val test = job("test (android)", 26, 194, RunState.Failed)
            return RunUiState(
                REF,
                run =
                    run(
                        RunState.Failed,
                        listOf(
                            job("format", 0, 22),
                            lint,
                            test,
                            job("test (common)", 26, 117),
                            job("build", 22, 291),
                            job("release", 291, 291, RunState.Skipped),
                        ),
                        attempts = 2,
                    ),
                pull = PULL,
                notices =
                    listOf(
                        RunNotice(
                            "Node.js 20 のアクションは、もうすぐ動かなくなる。actions/cache@v4 を新しくする",
                            listOf("build", "test (android)", "test (common)"),
                        ),
                    ),
                causes =
                    mapOf(
                        "${lint.ref.id}" to CauseState.Found(lintCause),
                        "${test.ref.id}" to CauseState.Found(testCause),
                    ),
                selected = setOf(lint.ref.id),
            )
        }

    private val lintCause =
        Cause(
            listOf(
                "ui/diff/DiffLine.kt",
                "26:9 error: hanging を宣言した行と使う行が離れています",
                "32:21 error: 1 行は 100 文字以内にしてください",
            ),
            place = CausePlace("ui/diff/DiffLine.kt", 26, DiffPosition("ui/diff/DiffLine.kt", line = 26)),
        )

    private val testCause =
        Cause(
            listOf("DiffListTest > 閉じたグループを開くと、元の行がすべて戻る FAILED", "expected: 24 but was: 21"),
            place = CausePlace("shared/src/DiffListTest.kt", 41, DiffPosition("shared/src/DiffListTest.kt", line = 41)),
        )

    private fun run(
        state: RunState,
        jobs: List<Job>,
        startedAt: Instant = START,
        attempts: Int = 1,
    ) = Run(
        ref = REF,
        workflow = "CI",
        number = 207,
        attempt = attempts,
        lastAttempt = attempts,
        title = "長い行の見せ方を選べるようにする",
        state = state,
        actor = Actor("toga4", avatarUrl = null, isPerson = true),
        sha = "7be20d1c0ffee",
        branch = "wrap-long-lines",
        startedAt = startedAt,
        // ジョブの時刻は、実行の始まりからの秒で書く
        jobs =
            jobs.map { job ->
                val shift = startedAt - START
                job.copy(startedAt = job.startedAt?.plus(shift), completedAt = job.completedAt?.plus(shift))
            },
    )

    private fun job(
        name: String,
        start: Int?,
        end: Int?,
        state: RunState = if (end == null) RunState.Running else RunState.Passed,
        currentStep: String? = null,
    ) = Job(
        ref = JobRef(REF, name.hashCode().toLong()),
        nodeId = name,
        name = name,
        workflow = "CI",
        attempt = 1,
        state = state,
        startedAt = start?.let { START + it.seconds },
        completedAt = end?.let { START + it.seconds },
        steps =
            listOfNotNull(currentStep).map { Step(1, it, RunState.Running, startedAt = START, completedAt = null) },
    )

    private companion object {
        val NOW = Instant.parse("2026-01-10T00:00:00Z")
        val START = NOW - 22.minutes
        val REF = RunRef(RepositoryRef("toga4", "octavo"), 5000)
        val PLAN =
            readJobPlan(
                """
                jobs:
                  format: {}
                  lint: {}
                  test:
                    needs: format
                    strategy: { matrix: { target: [android, common] } }
                  build:
                    needs: format
                  release:
                    needs: [lint, test, build]
                """.trimIndent(),
            )
        val MANY_PLAN =
            readJobPlan(
                """
                jobs:
                  plan: {}
                  lint: {}
                  test:
                    needs: plan
                    strategy: { matrix: { os: [ubuntu, macos, windows], group: [1, 2, 3, 4, 5] } }
                  check:
                    needs: plan
                    uses: ./.github/workflows/check.yaml
                  a-job-with-a-very-long-name-that-does-not-fit:
                    needs: plan
                  package:
                    needs: [test, check]
                  gate:
                    name: all required jobs
                    needs: [plan, lint, test, check, a-job-with-a-very-long-name-that-does-not-fit, package]
                """.trimIndent(),
            )

        /** 名前と、終わるのを待つジョブ */
        val TANGLED_JOBS =
            """
            db-core:
            db-shop:
            db-stock:
            db-mail:
            db-search:
            db-media:
            notify-start:
            infra-apply:
            route-images:
            report-core: db-core
            move-tasks: db-core, db-shop, db-stock, db-mail, db-search, db-media
            deploy-shop: db-core, infra-apply, db-shop
            deploy-stock: db-core, infra-apply, db-stock
            deploy-mail: db-core, infra-apply, db-mail
            deploy-search: db-core, infra-apply, db-search
            deploy-media: db-core, infra-apply, db-media
            deploy-core: db-core, infra-apply
            prepare-api: db-core, infra-apply
            report-shop: db-shop, infra-apply
            report-mail: db-mail, infra-apply
            report-search: db-search, infra-apply
            warm-up: infra-apply
            route-shop: deploy-shop, deploy-core, prepare-api
            route-stock: deploy-stock, deploy-core, prepare-api
            route-mail: deploy-mail, deploy-core, prepare-api
            route-search: deploy-search, deploy-core, prepare-api
            route-media: deploy-media, deploy-core, prepare-api
            route-api: deploy-core, prepare-api
            cool-down: warm-up, db-core
            share-report: report-core, report-shop, report-mail, report-search, db-core
            cleanup: route-shop, route-stock, route-mail, route-search, route-media, route-api
            route-web: route-api
            promote-web: route-api
            """.trimIndent()
        val TANGLED_PLAN =
            readJobPlan(
                TANGLED_JOBS.lines().joinToString("\n", prefix = "jobs:\n") {
                    val (name, needs) = it.split(":")
                    "  $name: { needs: [${needs.trim()}] }"
                },
            )
        val PULL =
            RunPull(
                PullRequestRef("toga4", "octavo", 42),
                "長い行の見せ方を選べるようにする",
                PullState.Open,
                isLatest = true,
            )
    }
}
