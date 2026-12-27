package dev.clomie.octavo.feature.issues

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.SectionBar
import dev.clomie.octavo.core.design.SectionItem
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class IssuesScreens {
    @Test
    fun assigned() = render("issues-assigned")

    @Test
    fun light() = render("issues-light", darkTheme = false)

    @Test
    fun created() = render("issues-created", initialTab = IssuesTab.Created)

    @Test
    fun new() = renderNew("issues-new", newIssue)

    @Test
    fun newLight() = renderNew("issues-new-light", newIssue, darkTheme = false)

    /** 欄を元の大きさに戻すと、上に一覧が見える */
    @Test
    fun newBesideList() =
        renderNew(
            "issues-new-list",
            newIssue.copy(progress = Progress(error = "Resource not accessible by integration")),
        ) { press(SHRINK_X, HEADER_Y + ERROR_HEIGHT) }

    @Test
    fun choosingRepository() = renderNew("issues-new-repositories", newIssue) { press(REPOSITORY_X, HEADER_Y) }

    /** 初めて作るときは、リポジトリを選んでいない */
    @Test
    fun firstIssue() = renderNew("issues-new-first", NewIssueUiState())

    private fun renderNew(
        name: String,
        newIssue: NewIssueUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) { Screen(newIssue, isWriting = true) }

    private val newIssue =
        NewIssueUiState(
            IssueDraft(
                RepositoryRef("toga4", "octavo"),
                "横送りで、選んだ行の色が遅れる",
                "不具合",
                mapOf("不具合" to "## 起きたこと\n\n差分を横に送ると、選んだ行の色が 1 行遅れる。\n\n## 直したい動き\n\n"),
            ),
            templates =
                listOf(IssueTemplate("不具合"), IssueTemplate("要望"), IssueTemplate("ドキュメントの誤り"), IssueTemplate.Blank),
            repositoryChoices =
                Choices(
                    listOf("toga4/octavo", "nagi/web", "nagi/api", "toga4/dotfiles").map {
                        val (owner, repo) = it.split('/')
                        RepositoryChoice(RepositoryRef(owner, repo))
                    },
                    isSearching = false,
                ),
        )

    /** デザインと見比べられるように、下のタブも付けて描く */
    private fun render(
        name: String,
        darkTheme: Boolean = true,
        initialTab: IssuesTab = IssuesTab.Assigned,
    ) = renderScreen(name, darkTheme) {
        Column {
            Screen(NewIssueUiState(), isWriting = false, Modifier.weight(1f), initialTab)
            SectionBar(
                listOf(SectionItem(0, "PR", Glyph.Open), SectionItem(1, "Issue", Glyph.Issue)),
                selected = 1,
                onSelect = {},
            )
        }
    }

    @Composable
    private fun Screen(
        newIssue: NewIssueUiState,
        isWriting: Boolean,
        modifier: Modifier = Modifier,
        initialTab: IssuesTab = IssuesTab.Assigned,
    ) = IssuesScreen(
        state,
        newIssue,
        isWriting,
        onRefresh = {},
        onChangeFilter = {},
        onPerformNewIssue = {},
        onWrite = {},
        onOpenIssue = {},
        home = HomeActions(onSearch = {}, onOpenSettings = {}),
        modifier,
        initialTab,
        now,
    )

    private companion object {
        /** 入力欄の見出しの、リポジトリのボタンと、欄を元の大きさに戻すボタンの位置 */
        const val REPOSITORY_X = 60f
        const val SHRINK_X = 354f
        const val HEADER_Y = 19f

        /** 失敗の理由を見せる行の高さ */
        const val ERROR_HEIGHT = 37f
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val me = Actor("toga4", avatarUrl = null, isPerson = true)

    private val state =
        IssuesUiState(
            lists =
                IssueLists(
                    assigned =
                        listOf(
                            item(77, "検索の結果を、開いたファイルごとにまとめる", 3.hours, listOf(me), SubIssueCount(1, 3), listOf(42), 2),
                            item(325, "取り込みに失敗した行を、画面からやり直せるようにする", 1.days, listOf(me, hana), comments = 6),
                            item(51, "差分の行番号を、押しやすい大きさにする", 7.days, listOf(me)),
                            item(
                                9,
                                "担当者・sub-issue・PR・コメントがすべて多く、題名も長くて 1 行に収まらない Issue を並べたときの見え方を確かめる",
                                300.days,
                                List(5) { hana },
                                SubIssueCount(12, 100),
                                listOf(1042, 1043, 1044),
                                1234,
                            ),
                        ),
                    created = listOf(item(60, "状態をまだ読んでいない Issue", 2.days)),
                ),
            statuses =
                mapOf(
                    "77" to IssueStatus("4", "In progress", IssueStatus.Stage.Started),
                    "325" to IssueStatus("5", "In review", IssueStatus.Stage.Finishing),
                    "51" to IssueStatus("1", "Draft", IssueStatus.Stage.Draft),
                    "9" to IssueStatus("3", "Todo", IssueStatus.Stage.Planned),
                ),
        )

    private fun item(
        number: Int,
        title: String,
        age: Duration,
        assignees: List<Actor> = emptyList(),
        subIssues: SubIssueCount = SubIssueCount(0, 0),
        pulls: List<Int> = emptyList(),
        comments: Int = 0,
    ) = IssueItem(
        id = "$number",
        ref = IssueRef("toga4", "octavo", number),
        owner = me,
        title = title,
        author = me,
        status = IssueStatus.of("OPEN", reason = null),
        assignees = assignees,
        subIssues = subIssues,
        pulls = pulls,
        comments = comments,
        updatedAt = now - age,
    )
}
