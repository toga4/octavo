package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemListing
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.QueryResult
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.query.QueryScope
import dev.clomie.octavo.core.query.QueryTarget
import dev.clomie.octavo.core.query.RemoteValues
import dev.clomie.octavo.core.query.Suggestion
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class RepositoryPullsScreens {
    @Test
    fun loaded() = render("repository-pulls", state)

    @Test
    fun light() = render("repository-pulls-light", state, darkTheme = false)

    @Test
    fun choosingState() = render("repository-pulls-states", state) { tap("Open", isFirst = true) }

    @Test
    fun choosingOrder() = render("repository-pulls-orders", state) { tap("Sort") }

    @Test
    fun choosingLabels() = render("repository-pulls-labels", filtered) { tap("不具合 +1") }

    /** マージした PR と、閉じただけの PR */
    @Test
    fun filtered() = render("repository-pulls-filtered", filtered)

    /** 言葉の欄に、このリポジトリのラベルを選んで書く */
    @Test
    fun writingLabel() {
        val values = mapOf(RemoteValues.Labels to listOf(bug, deps, look).map { Suggestion(it.name, tag = it) })
        val scope = QueryScope(QueryTarget.Pulls, RepositoryRef("toga4", "octavo"))
        render("repository-pulls-writing", state.copy(listing = state.listing.copy(scope = scope, values = values))) {
            tap("Filter by words")
            type("行 is:open label:")
        }
    }

    @Test
    fun empty() =
        render(
            "repository-pulls-empty",
            RepositoryPullsUiState(ItemListing(found = QueryResult(PagedList(emptyList(), nextPage = null)))),
        )

    private fun render(
        name: String,
        state: RepositoryPullsUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        RepositoryPullsScreen(state, onPerform = {}, onRefresh = {}, onOpen = {}, onCreate = {}, now = now)
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val bot = Actor("dependabot", avatarUrl = null, isPerson = false)
    private val bug = label("不具合", "d73a4a", "思ったとおりに動かない")
    private val look = label("見た目", "a2eeef")
    private val deps = label("dependencies", "0366d6", "依存の版を上げる")

    private val state =
        RepositoryPullsUiState(
            ItemListing(
                found =
                    QueryResult(
                        PagedList(
                            listOf(
                                item(42, "長い行を折り返す", 8.minutes, PullState.Draft, labels = listOf(look), threads = 5),
                                item(41, "GitHub の PR のリンクから差分を開く", 1.hours),
                                item(40, "ログインの期限が切れたら、もう一度コードを出す", 2.hours, labels = listOf(bug, look)),
                                item(
                                    39,
                                    "Bump the actions group with 3 updates",
                                    1.days,
                                    author = bot,
                                    labels = listOf(deps),
                                ),
                                item(
                                    37,
                                    "設定画面の入力欄に、保存前の確認を足し、閉じるときにも書きかけの内容を残す",
                                    3.days,
                                    labels =
                                        listOf(
                                            bug,
                                            look,
                                            deps,
                                            label("レビューの後で直す", "fbca04"),
                                            label("要望", "0e8a16"),
                                        ),
                                    threads = 12,
                                ),
                            ),
                            nextPage = 2,
                        ),
                    ),
                labels = Choices(listOf(bug, deps, look), isSearching = false),
            ),
            statuses =
                mapOf(
                    "42" to status(866, 88, failed = listOf("lint", "test")),
                    "41" to status(128, 9),
                    "40" to status(74, 12, failed = listOf("a very long check name that does not fit in the line")),
                    "39" to status(3, 3),
                ),
        )

    private val filtered =
        RepositoryPullsUiState(
            ItemListing(
                ItemFilter(ItemState.All, words = "Settings", author = ActorChoice(hana), labels = listOf(bug, look)),
                QueryResult(
                    PagedList(
                        listOf(
                            item(36, "設定の画面を足す", 4.days, PullState.Merged, labels = listOf(bug, look)),
                            item(35, "設定を端末に残す", 5.days, PullState.Closed, labels = listOf(bug, look)),
                        ),
                        nextPage = null,
                    ),
                ),
                labels = Choices(listOf(bug, deps, look), isSearching = false),
            ),
        )

    private fun label(
        name: String,
        color: String,
        description: String? = null,
    ) = Label(name, name, LabelColor.parse(color), description)

    private fun item(
        number: Int,
        title: String,
        age: Duration,
        state: PullState = PullState.Open,
        author: Actor = hana,
        labels: List<Label> = emptyList(),
        threads: Int = 0,
    ) = PullItem(
        id = "$number",
        ref = PullRequestRef("toga4", "octavo", number),
        owner = Actor("toga4", avatarUrl = null, isPerson = true),
        title = title,
        state = state,
        author = author,
        reviewers = emptyList(),
        unresolvedThreads = PartialCount(threads),
        updatedAt = now - age,
        labels = labels,
    )

    private fun status(
        additions: Int,
        deletions: Int,
        failed: List<String> = emptyList(),
    ) = PullStatus(additions, deletions, CheckSummary(failed, running = 0, passed = 9))
}
