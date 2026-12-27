package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.RepositoryScope
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import dev.clomie.octavo.stage
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class PullsScreens {
    @Test
    fun dark() = render("pulls-dark", darkTheme = true)

    @Test
    fun light() = render("pulls-light", darkTheme = false)

    @Test
    fun requested() = render("pulls-requested", darkTheme = true, initialTab = PullsTab.Requested)

    private val home = HomeActions(onSearch = {}, onOpenSettings = {})

    /** 指でスライドしている途中。下線が、2 つのタブの間にある */
    @Test
    fun swiping() =
        stage(
            content = { PullsScreen(state.copy(notes = notes), {}, {}, {}, home, now = now) },
        ) {
            advance(100)
            drag(fromX = 330f, toX = 206f, y = 366f)
            save("pulls-swiping")
        }

    @Test
    fun error() = render("pulls-error", darkTheme = true, state.copy(progress = Progress(error = "Can't reach GitHub")))

    /** 開いている PR が 1 つも無い */
    @Test
    fun empty() = render("pulls-empty", darkTheme = true, PullsUiState(PullLists(emptyList(), emptyList())))

    /** 絞った一覧。札で、選んだものを 1 つずつ外せる */
    @Test
    fun filtered() = render("pulls-filtered", darkTheme = true, filtered)

    @Test
    fun filterMenu() =
        renderScreen(
            "pulls-filter-menu",
            interact = {
                press(FILTER_X, FILTER_Y)
            },
        ) { PullsScreen(filtered, {}, {}, {}, home, now = now) }

    private fun render(
        name: String,
        darkTheme: Boolean,
        state: PullsUiState = this.state,
        initialTab: PullsTab = PullsTab.Mine,
    ) = renderScreen(name, darkTheme) {
        PullsScreen(
            state.copy(notes = notes),
            onRefresh = {},
            onChangeFilter = {},
            onOpenPull = {},
            home = home,
            initialTab = initialTab,
            now = now,
        )
    }

    private val notes =
        listOf("名前を短くして", "ここはまとめて").fold(Notes()) { notes, text ->
            val anchor = NoteAnchor(DiffSide.After, 1, 1, listOf("a"))
            notes.add(PullRequestRef("toga4", "octavo", 42), "head", "a.kt", anchor, text)
        }
    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val bot = Actor("review-bot", avatarUrl = null, isPerson = false)

    private val state =
        PullsUiState(
            lists =
                PullLists(
                    mine =
                        listOf(
                            item(42, "長い行の見せ方を選べるようにする", 8.minutes, isDraft = true, threads = 5),
                            item(41, "GitHub の PR のリンクから差分を開く", 1.hours, isDraft = true),
                            item(40, "ログインの期限が切れたら、もう一度コードを出す", 2.hours, isDraft = true, threads = 1),
                            item(
                                38,
                                "検索の並び順を、更新が新しい順に変える",
                                1.days,
                                reviewers = listOf(Reviewer(hana, lastReview = null)),
                            ),
                            item(
                                37,
                                "設定画面の入力欄に、保存前の確認を足し、閉じるときにも書きかけの内容を残す",
                                3.days,
                                reviewers =
                                    listOf(
                                        Reviewer(hana, Reviewer.State.Approved),
                                        Reviewer(bot, Reviewer.State.ChangesRequested),
                                    ),
                                threads = 12,
                            ),
                            item(30, "読み込み中の PR", 14.days),
                        ),
                    requested = listOf(item(12, "期限切れのセッションを毎朝まとめて消す", 25.minutes)),
                ),
            statuses =
                mapOf(
                    "42" to status(866, 88, failed = listOf("lint", "test")),
                    "41" to status(128, 9, failed = listOf("a very long check name that does not fit in the line")),
                    "40" to status(74, 12, running = 2),
                    "38" to status(64, 21, passed = 9),
                    "37" to status(12345, 4678, passed = 9),
                ),
        )

    private val filtered =
        state.copy(
            lists =
                state.lists?.let {
                    it.copy(
                        mine =
                            it.mine +
                                item(318, "検索の並び順を、更新が新しい順に変える", 1.days, "nagi/api") +
                                item(77, "設定画面の入力欄に、保存前の確認を足す", 2.days, "nagi/web"),
                    )
                },
            filter = RepositoryFilter(listOf(RepositoryScope("nagi", "api"), RepositoryScope("toga4"))),
        )

    private companion object {
        const val FILTER_X = 307f
        const val FILTER_Y = 21f
    }

    private fun item(
        number: Int,
        title: String,
        age: Duration,
        repo: String = "toga4/octavo",
        isDraft: Boolean = false,
        reviewers: List<Reviewer> = emptyList(),
        threads: Int = 0,
    ) = PullItem(
        id = "$number",
        ref = PullRequestRef(repo.substringBefore('/'), repo.substringAfter('/'), number),
        owner = Actor(repo.substringBefore('/'), avatarUrl = null, isPerson = repo.startsWith("toga4")),
        title = title,
        state = if (isDraft) PullState.Draft else PullState.Open,
        author = hana,
        reviewers = reviewers,
        unresolvedThreads = PartialCount(threads, hasMore = threads > 10),
        updatedAt = now - age,
    )

    private fun status(
        additions: Int,
        deletions: Int,
        failed: List<String> = emptyList(),
        running: Int = 0,
        passed: Int = 0,
    ) = PullStatus(additions, deletions, CheckSummary(failed, running, passed))
}
