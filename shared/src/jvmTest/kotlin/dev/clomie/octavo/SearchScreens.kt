package dev.clomie.octavo

import androidx.compose.runtime.Composable
import dev.clomie.octavo.core.code.CodeHit
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.find.occurrencesOf
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.FoundList
import dev.clomie.octavo.core.listing.FoundUiState
import dev.clomie.octavo.core.listing.ItemScope
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.QueryResult
import dev.clomie.octavo.core.query.RemoteValues
import dev.clomie.octavo.core.query.Suggestion
import dev.clomie.octavo.feature.history.FoundCommit
import dev.clomie.octavo.feature.history.FoundCommitRow
import dev.clomie.octavo.feature.people.PersonItem
import dev.clomie.octavo.feature.people.PersonRow
import dev.clomie.octavo.feature.pulls.PullItem
import dev.clomie.octavo.feature.pulls.PullRow
import dev.clomie.octavo.feature.pulls.PullStatus
import dev.clomie.octavo.feature.search.FoundFile
import dev.clomie.octavo.feature.search.FoundFileRow
import dev.clomie.octavo.feature.search.SearchKind
import dev.clomie.octavo.feature.search.SearchScreen
import dev.clomie.octavo.feature.search.SearchUiState
import dev.clomie.octavo.feature.search.Snippet
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class SearchScreens {
    private val now = Instant.parse("2026-01-10T12:00:00Z")
    private val repository = RepositoryRef("toga4", "octavo")
    private val recent = listOf("is:open label:bug", "行番号", "長い行を折り返すか横に送るかを、画面ごとに選べるようにする author:hana-k")
    private val pulls =
        FoundUiState<PullItem, PullStatus>(
            QueryResult(
                PagedList(
                    listOf(
                        item(repository, 42, "長い行の見せ方を選べるようにする", 3.hours, listOf(label("enhancement", "a2eeef"))),
                        item(
                            RepositoryRef("a-very-long-organization", "a-very-long-repository-name"),
                            1234,
                            "行番号の幅をそろえる",
                            2.days,
                        ),
                        item(RepositoryRef("nagi", "web"), 80, "行番号を押すと、行を選ぶ", 9.days, state = PullState.Merged),
                    ),
                    nextPage = null,
                ),
            ),
            details = mapOf("42" to PullStatus(866, 88, CheckSummary(listOf("lint"), running = 0, passed = 9))),
        )

    @Test
    fun recent() = render("search-recent", SearchUiState(recent = recent))

    @Test
    fun recentInRepository() = render("search-recent-repository", SearchUiState(repository, recent = recent))

    /** 書いている言葉に合う条件を並べる。書き終えた条件は、言葉と違う色で見せる */
    @Test
    fun names() =
        render("search-names", SearchUiState(recent = recent), interact = { type("行番号 is:open author:hana-k re") })

    @Test
    fun labels() {
        val labels = listOf("不具合" to "d73a4a", "good first issue" to "7057ff", "enhancement" to "a2eeef")
        val values =
            mapOf(RemoteValues.Labels to labels.map { (name, color) -> Suggestion(name, tag = label(name, color)) })
        val state = SearchUiState(repository, recent = recent, values = values)
        render("search-labels", state, SearchKind.Issues, darkTheme = false, interact = { type("label:") })
    }

    @Test
    fun authors() {
        val people =
            listOf("hana-k", "ren-m", "a-very-long-login-name").map { Actor(it, avatarUrl = null, isPerson = true) }
        val values = mapOf(RemoteValues.People to people.map { Suggestion(it.name, actor = it) })
        render("search-authors", SearchUiState(repository, values = values), interact = { type("行番号 author:") })
    }

    @Test
    fun unsupported() =
        render("search-unsupported", SearchUiState(words = "行番号 label:bug"), SearchKind.Code) {
            Code(files.take(1), isOwn = false)
        }

    @Test
    fun pulls() = render("search-pulls", SearchUiState(words = "行番号")) { Pulls(pulls, ItemScope.GitHub) }

    @Test
    fun pullsInRepository() =
        render("search-pulls-repository", SearchUiState(repository, words = "行番号"), darkTheme = false) {
            val own =
                pulls.found.list
                    ?.items
                    .orEmpty()
                    .take(1)
            Pulls(pulls.copy(found = QueryResult(PagedList(own, nextPage = null))), ItemScope.Repository)
        }

    @Test
    fun people() =
        render("search-people", SearchUiState(words = "kinoha"), SearchKind.People) {
            val items =
                listOf(
                    PersonItem(Actor("tanuki", avatarUrl = null, isPerson = true), "たぬき", "木の葉を集める", isFollowed = true),
                    PersonItem(
                        Actor("kinoha", avatarUrl = null, isPerson = false),
                        "木の葉",
                        "葉の図鑑を作る",
                        isFollowed = false,
                    ),
                )
            FoundList(
                FoundUiState<PersonItem, Nothing>(QueryResult(PagedList(items, nextPage = null))),
                idOf = { it.actor.name },
                noun = "people",
                Glyph.People,
                onPerform = {},
            ) { person, _ -> PersonRow(person) }
        }

    @Test
    fun code() =
        render("search-code", SearchUiState(words = "lineNumber"), SearchKind.Code) { Code(files, isOwn = false) }

    @Test
    fun codeInRepository() =
        render(
            "search-code-repository",
            SearchUiState(repository, words = "lineNumber"),
            SearchKind.Code,
            darkTheme = false,
        ) { Code(files.take(2), isOwn = true) }

    @Test
    fun commits() =
        render("search-commits", SearchUiState(words = "行番号"), SearchKind.Commits) {
            val long = RepositoryRef("a-very-long-organization", "a-very-long-repository-name")
            FoundList(
                FoundUiState(
                    QueryResult(
                        PagedList(
                            listOf(
                                commit(repository, "行番号の幅を、桁の数に合わせて決める", 3.hours, "hana-k", size = 24),
                                commit(long, "行番号を押すと、行を選べるようにする", 2.days, "a-very-long-login-name", size = 1204),
                            ),
                            nextPage = null,
                        ),
                    ),
                    details = mapOf("24" to CheckSummary(listOf("lint"), running = 0, passed = 9)),
                ),
                idOf = { it.id },
                noun = "commits",
                Glyph.Commit,
                onPerform = {},
            ) { found, checks -> FoundCommitRow(found, checks, hidesRepository = false, now, onClick = {}) }
        }

    private fun commit(
        repository: RepositoryRef,
        title: String,
        age: Duration,
        author: String,
        size: Int,
    ) = FoundCommit(
        "$size",
        repository,
        Commit("0a1b2c3d4e5f", title, Actor(author, avatarUrl = null, isPerson = true), now - age, size, size / 2),
    )

    @Composable
    private fun Code(
        files: List<FoundFile>,
        isOwn: Boolean,
    ) = FoundList(
        FoundUiState<FoundFile, Nothing>(QueryResult(PagedList(files, nextPage = null))),
        idOf = { "${it.repository}/${it.path}" },
        noun = "files",
        Glyph.File,
        onPerform = {},
    ) { file, _ -> FoundFileRow(file, hidesRepository = isOwn, onOpen = {}) }

    private val files =
        listOf(
            FoundFile(
                repository,
                "shared/src/commonMain/kotlin/dev/clomie/octavo/core/code/NumberedLine.kt",
                "c0ffee",
                listOf(
                    snippet(
                        "NumberedLine.kt",
                        "    /** 行番号の幅 */\n    val lineNumber = number.toString()\n    Text(lineNumber, style = style)",
                        "lineNumber",
                    ),
                    snippet(
                        "NumberedLine.kt",
                        "        verticalAlignment = Alignment.CenterVertically,\n" +
                            "        modifier = Modifier.semantics { contentDescription = lineNumber.trim() }" +
                            ".padding(horizontal = 8.dp),\n" +
                            "    ) {",
                        "lineNumber",
                    ),
                ),
            ),
            FoundFile(repository, "docs/lineNumber.md", "c0ffee", emptyList()),
            FoundFile(
                RepositoryRef("a-very-long-organization", "a-very-long-repository-name"),
                "main.go",
                "c0ffee",
                listOf(
                    snippet(
                        "main.go",
                        "func width(lineNumber int) int {\n\treturn len(strconv.Itoa(lineNumber))\n}",
                        "lineNumber",
                    ),
                ),
            ),
        )

    private fun snippet(
        path: String,
        fragment: String,
        found: String,
    ): Snippet {
        val lines = SourceLine.readAll(path, fragment.split('\n'))
        val start = fragment.indexOf(found)
        return Snippet(
            CodeHit(fragment, start, start + found.length),
            lines,
            lines.map { it.text.occurrencesOf(found) },
        )
    }

    @Test
    fun nothing() =
        render("search-nothing", SearchUiState(words = "行番号")) {
            Pulls(FoundUiState(QueryResult(PagedList(emptyList(), nextPage = null))), ItemScope.GitHub)
        }

    @Composable
    private fun Pulls(
        state: FoundUiState<PullItem, PullStatus>,
        scope: ItemScope,
    ) = FoundList(state, idOf = { it.id }, noun = "pull requests", Glyph.Open, onPerform = {}) { item, status ->
        PullRow(item, status, showAuthor = true, noteCount = 0, now, onClick = {}, scope)
    }

    private fun render(
        name: String,
        state: SearchUiState,
        kind: SearchKind = SearchKind.Pulls,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
        content: @Composable () -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        SearchScreen(state, kind, onPerform = {}, onBack = {}) { _, _ -> content() }
    }

    private fun label(
        name: String,
        color: String,
    ) = Label(name, name, LabelColor.parse(color))

    private fun item(
        repository: RepositoryRef,
        number: Int,
        title: String,
        age: Duration,
        labels: List<Label> = emptyList(),
        state: PullState = PullState.Open,
    ) = PullItem(
        id = "$number",
        ref = PullRequestRef(repository.owner, repository.name, number),
        owner = Actor(repository.owner, avatarUrl = null, isPerson = true),
        title = title,
        state = state,
        author = Actor("hana-k", avatarUrl = null, isPerson = true),
        reviewers = emptyList(),
        unresolvedThreads = PartialCount(0),
        updatedAt = now - age,
        labels = labels,
    )
}
