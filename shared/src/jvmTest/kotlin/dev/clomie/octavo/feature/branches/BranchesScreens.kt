package dev.clomie.octavo.feature.branches

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.BranchView
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class BranchesScreens {
    @Test
    fun branches() = render("branches", state)

    @Test
    fun light() = render("branches-light", state, isDark = false)

    @Test
    fun menu() =
        render("branches-menu", state) {
            tap("Branch menu for claude/line-number-width")
        }

    @Test
    fun deleting() =
        render("branches-deleting", state) {
            tap("Branch menu for claude/line-number-width")
            tap("Delete branch")
        }

    @Test
    fun cut() =
        render(
            "branches-cut",
            state.copy(list = state.list?.copy(isCut = true, canWrite = false), details = emptyMap()),
        )

    @Test
    fun empty() = render("branches-empty", state.copy(view = BranchView.Stale, words = "wrap"))

    @Test
    fun creating() = render("branches-new", state.copy(draft = NewBranch("main")))

    @Test
    fun failed() =
        render(
            "branches-new-failed",
            state.copy(
                draft = NewBranch("main"),
                progress = Progress(error = "A ref named \"refs/heads/docs\" already exists in the repository."),
            ),
        )

    private fun render(
        name: String,
        state: BranchesUiState,
        isDark: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme = isDark, interact) {
        BranchesScreen(state, REPOSITORY, {}, {}, {}, {}, {}, {}, {}, {}, now = NOW)
    }

    private val branches =
        listOf(
            branch("main", 20.minutes, "toga4", isDefault = true),
            branch("claude/line-number-width", 40.minutes, "toga4"),
            branch("claude/keep-scroll-position-when-switching-tabs", 5.hours, "toga4"),
            branch("wrap-lines", 2.days, "hana-k"),
            branch("line-display", 3.days, "toga4"),
            branch("dependabot/gradle/ktor-3.4.1", 9.days, "dependabot"),
            branch("try-canvas", 130.days, "hana-k"),
        )

    private val state =
        BranchesUiState(
            BranchView.All,
            BranchList("R_1", "main", "toga4", canWrite = true, branches),
            details =
                mapOf(
                    "claude/line-number-width" to BranchDetail(1, 0),
                    "claude/keep-scroll-position-when-switching-tabs" to
                        BranchDetail(3, 4, pull(45, PullState.Draft)),
                    "wrap-lines" to BranchDetail(5, 21, pull(41, PullState.Merged), isMerged = true),
                    "line-display" to BranchDetail(12, 21, pull(42, PullState.Open)),
                    "dependabot/gradle/ktor-3.4.1" to BranchDetail(1, 60, pull(37, PullState.Closed)),
                    "try-canvas" to BranchDetail(0, 1_204),
                ),
        )

    private fun branch(
        name: String,
        age: Duration,
        author: String,
        isDefault: Boolean = false,
    ) = Branch(name, name, Actor(author, avatarUrl = null, isPerson = true), NOW - age, isDefault)

    private fun pull(
        number: Int,
        state: PullState,
    ) = BranchPull(PullRequestRef(REPOSITORY.owner, REPOSITORY.name, number), state)

    private companion object {
        val REPOSITORY = RepositoryRef("toga4", "octavo")
        val NOW = Instant.parse("2026-12-30T00:00:00Z")
    }
}
