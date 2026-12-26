package dev.clomie.octavo.feature.commits

import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class CommitsScreens {
    private val pull = PullRequestRef("toga4", "octavo", 42)
    private val now = Instant.parse("2026-01-10T00:00:00Z")

    @Test
    fun loaded() = render("commits", CommitsUiState(pull, commits))

    @Test
    fun light() = render("commits-light", CommitsUiState(pull, commits), darkTheme = false)

    @Test
    fun failed() = render("commits-failed", CommitsUiState(pull, progress = Progress(error = "通信に失敗した")))

    private fun render(
        name: String,
        state: CommitsUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        CommitsScreen(state, onRefresh = {}, onBack = {}, onOpenCommit = {}, now = now)
    }

    private val commits =
        listOf(
            commit("7be20d1", "行の色とタップの処理を Modifier.diffRow に切り出す", 8.minutes, 24, 9),
            commit("c93f5a8", "長い行の見せ方を設定で選べるようにする", 1.hours, 822, 76),
            commit("5d1e0aa", "Merge branch 'main' into line-display", 2.hours, 0, 0),
            commit(
                "1d0e6b4",
                "1 行に収まらないほど長い題名と、長い名前の作者と、大きな変更を並べたときの見え方を確かめる",
                300.days,
                12866,
                7088,
                author = "an-author-with-a-very-long-name",
            ),
        )

    private fun commit(
        sha: String,
        title: String,
        age: Duration,
        additions: Int,
        deletions: Int,
        author: String = "toga4",
    ) = Commit(sha, title, Actor(author, avatarUrl = null, isPerson = true), now - age, additions, deletions)
}
