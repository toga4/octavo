package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemListing
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.QueryResult
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class RepositoryIssuesScreens {
    @Test
    fun loaded() = render("repository-issues", state)

    @Test
    fun light() = render("repository-issues-light", state, darkTheme = false)

    /** 閉じた Issue は、完了したものと、やめたものを見分けられる */
    @Test
    fun closed() = render("repository-issues-closed", closed)

    /** 書いている間は、一覧を隠す */
    @Test
    fun writing() = render("repository-issues-new", state, isWriting = true)

    /** 書式のボタンから、囲みの種類を選ぶ */
    @Test
    fun choosingAlert() = render("repository-issues-new-alert", state, isWriting = true) { tap("Alert") }

    /** 書式のボタンから、コードブロックの言語を選ぶ */
    @Test
    fun choosingLanguage() = render("repository-issues-new-language", state, isWriting = true) { tap("Code block") }

    /** 書式のボタンの列を、終わりまで送る */
    @Test
    fun lastFormats() =
        render("repository-issues-new-formats", state, isWriting = true) { drag(CODE_BLOCK_X, 0f, FORMATS_Y) }

    private fun render(
        name: String,
        state: RepositoryIssuesUiState,
        darkTheme: Boolean = true,
        isWriting: Boolean = false,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        RepositoryIssuesScreen(
            state,
            NewIssueUiState(
                IssueDraft(OCTAVO, "横送りで、選んだ行の色が遅れる", BUG.name),
                canChangeRepository = false,
                templates = listOf(BUG, WISH, IssueTemplate.Blank),
            ),
            isWriting,
            onPerform = {},
            onRefresh = {},
            onPerformNewIssue = {},
            onWrite = {},
            onOpen = {},
            now = now,
        )
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val me = Actor("toga4", avatarUrl = null, isPerson = true)
    private val bug = Label("1", "不具合", LabelColor.parse("d73a4a"))
    private val wish = Label("2", "要望", LabelColor.parse("a2eeef"))

    private val state =
        RepositoryIssuesUiState(
            ItemListing(
                found =
                    QueryResult(
                        PagedList(
                            listOf(
                                item(77, "検索の結果を、開いたファイルごとにまとめる", 3.hours, listOf(wish), listOf(me), 2),
                                item(60, "横送りで、選んだ行の色が遅れる", 1.days, listOf(bug), comments = 6),
                                item(51, "差分の行番号を、押しやすい大きさにする", 7.days),
                            ),
                            nextPage = null,
                        ),
                    ),
            ),
            statuses = mapOf("77" to IssueStatus("4", "In progress", IssueStatus.Stage.Started)),
        )

    private val closed =
        RepositoryIssuesUiState(
            ItemListing(
                ItemFilter(ItemState.Closed),
                QueryResult(
                    PagedList(
                        listOf(
                            item(50, "ログの行を折り返す", 8.days, listOf(wish), reason = "COMPLETED"),
                            item(48, "通知を足す", 9.days, listOf(wish), reason = "NOT_PLANNED"),
                            item(47, "選んだ行の色が 1 行遅れる", 9.days, listOf(bug), reason = "DUPLICATE"),
                        ),
                        nextPage = null,
                    ),
                ),
            ),
        )

    private fun item(
        number: Int,
        title: String,
        age: Duration,
        labels: List<Label> = emptyList(),
        assignees: List<Actor> = emptyList(),
        comments: Int = 0,
        reason: String? = null,
    ) = IssueItem(
        id = "$number",
        ref = IssueRef("toga4", "octavo", number),
        owner = me,
        title = title,
        author = hana,
        status = IssueStatus.of(if (reason == null) "OPEN" else "CLOSED", reason),
        assignees = assignees,
        subIssues = SubIssueCount(0, 0),
        pulls = emptyList(),
        comments = comments,
        updatedAt = now - age,
        labels = labels,
    )

    private companion object {
        const val CODE_BLOCK_X = 258f
        const val FORMATS_Y = 883f
    }
}
