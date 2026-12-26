package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.actions.Gate
import dev.clomie.octavo.core.actions.RunEvent
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class RunsScreens {
    @Test
    fun loaded() = render("runs", state)

    @Test
    fun light() = render("runs-light", state, darkTheme = false)

    @Test
    fun choosingWorkflow() = render("runs-workflows", state) { press(x = 60f, y = 21f) }

    @Test
    fun choosingState() = render("runs-states", state) { press(x = 150f, y = 21f) }

    @Test
    fun choosingBranch() = render("runs-branches", state) { press(x = 220f, y = 21f) }

    @Test
    fun filtered() =
        render(
            "runs-filtered",
            state.copy(
                filter = RunFilter(CI, RunState.Failed, NameChoice("wrap-long-lines")),
                runs =
                    PagedList(
                        state.runs!!
                            .items
                            .filter { it.state == RunState.Failed }
                            .take(1),
                        nextPage = null,
                    ),
            ),
        )

    @Test
    fun empty() =
        render(
            "runs-empty",
            RunsUiState(RunFilter(event = RunEvent.Schedule), PagedList(emptyList(), nextPage = null)),
        )

    private fun render(
        name: String,
        state: RunsUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        RunsScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onOpen = {},
            onDispatch = {},
            clock =
                object : Clock {
                    override fun now() = NOW
                },
        )
    }

    private val state: RunsUiState
        get() {
            val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
            val bot = Actor("dependabot[bot]", avatarUrl = null, isPerson = false)
            val runs =
                listOf(
                    run(208, "検索の結果を、開いたファイルごとにまとめる", RunState.Running, 3.minutes, null),
                    run(41, "v0.1.203 を公開する", RunState.Waiting, 6.minutes, 64, "main", workflow = "Release"),
                    run(207, "長い行の見せ方を選べるようにする", RunState.Failed, 22.minutes, 291, "wrap-long-lines"),
                    run(206, "Merge pull request #41 from toga4/pr-links", RunState.Passed, 1.hours, 446, "main"),
                    run(88, "依存の脆弱性を調べる", RunState.Passed, 2.hours, 48, "main", bot, "schedule", "Audit"),
                    run(205, "長い行の見せ方を選べるようにする", RunState.Cancelled, 2.hours, 93, "wrap-long-lines"),
                    run(204, "GitHub の PR のリンクから差分を開く", RunState.Passed, 3.hours, 422, "pr-links", hana),
                    run(203, "順番を待っている", RunState.Queued, 1.days, null, "main", event = "merge_group"),
                    run(
                        40,
                        "v0.1.202 を公開する",
                        RunState.Passed,
                        1.days,
                        340,
                        "main",
                        event = "workflow_dispatch",
                        workflow = "Release",
                    ),
                    run(
                        18,
                        "Bump the actions group across 1 directory with 12 updates and a very long title",
                        RunState.Skipped,
                        2.days,
                        3,
                        "dependabot/github_actions/actions-0123456789abcdef",
                        bot,
                        "pull_request_target",
                        "Screens and more",
                    ),
                )
            return RunsUiState(
                runs = PagedList(runs, nextPage = 2),
                gates = mapOf(41L to listOf(Gate(1, "production", listOf("toga4"), canReview = true, opensAt = null))),
                workflows =
                    Choices(
                        listOf(
                            CI,
                            Workflow(2, "Release", "release.yaml", isActive = true),
                            Workflow(3, "Screens", "screens.yaml", isActive = true),
                            Workflow(4, "Audit", "audit.yaml", isActive = true),
                            Workflow(5, "Nightly", "nightly.yaml", isActive = false),
                        ),
                        isSearching = false,
                    ),
                branches =
                    Choices(
                        listOf("search-groups", "main", "wrap-long-lines", "pr-links").map(::NameChoice),
                        isSearching = false,
                    ),
            )
        }

    private fun run(
        number: Int,
        title: String,
        state: RunState,
        age: Duration,
        seconds: Int?,
        branch: String = "search-groups",
        actor: Actor = Actor("toga4", avatarUrl = null, isPerson = true),
        event: String = "pull_request",
        workflow: String = "CI",
    ) = RunItem(
        ref = RunRef(RepositoryRef("toga4", "octavo"), number.toLong()),
        workflow = workflow,
        number = number,
        title = title,
        state = state,
        event = event,
        branch = branch,
        actor = actor,
        startedAt = NOW - age,
        stoppedAt = seconds?.let { NOW - age + it.seconds },
    )

    private companion object {
        val NOW = Instant.parse("2026-01-10T00:00:00Z")
        val CI = Workflow(1, "CI", "ci.yaml", isActive = true)
    }
}
