package dev.clomie.octavo

import androidx.navigation3.runtime.NavKey
import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.feature.pull.PullTab
import dev.clomie.octavo.feature.pull.PullView
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.run.RunPage
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigatorTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val pull = PullRequestRef("toga4", "octavo", 42)
    private val issue = Route.Issue(IssueRef("toga4", "octavo", 1))
    private val backStack = mutableListOf<NavKey>()
    private val navigator = Navigator(backStack, onOpenInBrowser = {})

    @Test
    fun opensRepositoryOverItem() {
        navigator.open(issue)

        navigator.openOrReturn(Route.Repository(octavo, tab = RepositoryTab.Issues))

        assertEquals(listOf<NavKey>(issue, Route.Repository(octavo, tab = RepositoryTab.Issues)), backStack)
    }

    /** 消した Issue の画面は残さない。移した Issue は、前の場所の代わりに開く */
    @Test
    fun leavesRemovedIssue() {
        val moved = Route.Issue(IssueRef("toga4", "sample-api", 3))
        navigator.open(Route.Repository(octavo))
        navigator.open(issue)

        navigator.leave(moved.ref)
        assertEquals(listOf<NavKey>(Route.Repository(octavo), moved), backStack)

        navigator.leave(destination = null)
        assertEquals(listOf<NavKey>(Route.Repository(octavo)), backStack)
    }

    /** 画面の状態は [Route] ごとに持つ。同じ言葉で探し直した画面と、下の画面で書き替えた言葉を共有しないようにする */
    @Test
    fun separatesRepeatedSearch() {
        val search = Route.Search(octavo, words = "width")

        navigator.open(search)
        navigator.open(issue)
        // ボタンを素早く 2 回押しても、続けて重ねない
        repeat(2) { navigator.open(search) }

        assertEquals(listOf<NavKey>(search, issue, search.copy(depth = 1)), backStack)
    }

    @Test
    fun opensLinkedList() {
        navigator.open(GitHubLink.Listing(octavo, GitHubLink.Listing.Kind.Issues))
        navigator.open(GitHubLink.Listing(octavo, GitHubLink.Listing.Kind.Pulls))

        val tabs = listOf(RepositoryTab.Issues, RepositoryTab.Pulls)
        assertEquals(tabs.map<RepositoryTab, NavKey> { Route.Repository(octavo, tab = it) }, backStack)
    }

    /** 同じリポジトリの一覧を見ていても、別の条件で絞った一覧は、上に重ねる */
    @Test
    fun opensLinkedRuns() {
        val ci = RunQuery("ci.yaml", branch = "main")
        navigator.open(GitHubLink.Runs(octavo))
        repeat(2) { navigator.open(GitHubLink.Runs(octavo, ci)) }

        val actions = Route.Repository(octavo, tab = RepositoryTab.Actions)
        assertEquals(listOf<NavKey>(actions, actions.copy(runs = ci)), backStack)
    }

    /** リポジトリの画面から開いた画面では、同じ画面を重ねずに、見ていたタブへ戻る */
    @Test
    fun returnsToRepository() {
        val releases = Route.Repository(octavo, tab = RepositoryTab.Releases)
        navigator.open(releases)
        navigator.open(issue)

        navigator.openOrReturn(Route.Repository(octavo, tab = RepositoryTab.Issues))

        assertEquals(listOf<NavKey>(releases), backStack)
    }

    /** ファイルの URL がフォルダーを指していたら、ファイルの画面を残さずに、リポジトリの画面で開く */
    @Test
    fun replacesFileWithFolder() {
        val folder = CodePlace(octavo, "main", "docs")
        navigator.open(issue)
        navigator.open(GitHubLink.File(folder))

        navigator.replaceWithFolder(folder)

        assertEquals(listOf<NavKey>(issue, Route.Repository(octavo, folder)), backStack)
    }

    /** 実行の画面から PR のコミットを開いても、戻ると実行の画面が出る */
    @Test
    fun opensCommitOfRun() {
        val run = Route.Run(RunRef(octavo, 5000))
        navigator.open(run)

        navigator.open(RunPage.Commit(octavo, "abc1234"))

        assertEquals(listOf<NavKey>(run, Route.RepositoryCommit(octavo, "abc1234")), backStack)
    }

    /** 同じ人のページの中で自分の名前を押しても、同じ画面を重ねない */
    @Test
    fun opensProfileOnce() {
        repeat(2) { navigator.open(GitHubLink.Profile("hana-k")) }

        assertEquals(listOf<NavKey>(Route.Profile("hana-k")), backStack)
    }

    @Test
    fun opensRepositoryLink() {
        navigator.open(GitHubLink.Repository(octavo))

        assertEquals(listOf<NavKey>(Route.Repository(octavo, tab = RepositoryTab.Overview)), backStack)
    }

    /** 根のフォルダーのリンクは、概要ではなくコードを開く */
    @Test
    fun opensRootFolder() {
        navigator.open(GitHubLink.Folder(CodePlace(octavo)))

        assertEquals(listOf<NavKey>(Route.Repository(octavo, tab = RepositoryTab.Code)), backStack)
    }

    /** Checks から原因の行へ移り、その差分から Checks を開き直しても、同じ画面を重ねない */
    @Test
    fun returnsToChecksOfCommit() {
        val checks = Route.CommitChecks(octavo, "abc1234")
        val commit = Route.RepositoryCommit(octavo, "abc1234")
        navigator.open(commit)
        navigator.openOrReturn(checks)
        navigator.open(commit.copy(target = DiffPosition("a.kt", line = 3)))

        navigator.openOrReturn(checks)

        assertEquals(listOf<NavKey>(commit, checks), backStack)
    }

    /** URL から artifact を開いても、戻ると、添えた先の Issue か PR が出る */
    @Test
    fun opensArtifactOverItem() {
        listOf(issue.ref to issue, pull to Route.Pull(pull)).forEach { (item, below) ->
            val ref = ItemArtifactRef(item, 2)
            backStack.clear()
            repeat(2) { navigator.open(GitHubLink.ItemArtifact(ref)) }

            assertEquals(listOf<NavKey>(below, Route.ItemArtifact(ref)), backStack)
        }
    }

    /** タブを指すリンクは、別のタブに移った後でもう一度押しても、そのタブを見せる */
    @Test
    fun showsLinkedTabAgain() {
        mapOf(
            GitHubLink.Artifacts(pull) to PullView(PullTab.Overview),
            GitHubLink.Diff(pull) to PullView(PullTab.Diff),
            GitHubLink.Commits(pull) to PullView(PullTab.Diff, DiffPlace(showsCommits = true)),
            GitHubLink.Commit(pull, "abc1234") to PullView(PullTab.Diff, DiffPlace(commit = "abc1234")),
        ).forEach { (link, view) ->
            backStack.clear()
            repeat(2) { navigator.open(link) }

            assertEquals(listOf<NavKey>(Route.Pull(pull, view)), backStack)
            assertEquals(view, navigator.requestedView)
            navigator.viewShown()
        }
    }

    /** URL から CI の結果を開いても、戻るとコミットの差分が出る */
    @Test
    fun opensChecksOverCommit() {
        navigator.open(GitHubLink.CommitChecks(octavo, "abc1234"))

        assertEquals(
            listOf<NavKey>(Route.RepositoryCommit(octavo, "abc1234"), Route.CommitChecks(octavo, "abc1234")),
            backStack,
        )
    }

    /** 見ている PR へのリンクは、画面を重ねずに、その画面のタブを替える */
    @Test
    fun switchesTabOfShownPull() {
        navigator.open(GitHubLink.Pull(pull))
        assertEquals(null, navigator.requestedView)

        navigator.open(GitHubLink.Commit(pull, "abc1234"))

        assertEquals(listOf<NavKey>(Route.Pull(pull)), backStack)
        assertEquals(PullView(PullTab.Diff, DiffPlace(commit = "abc1234")), navigator.requestedView)
        navigator.viewShown()
        assertEquals(null, navigator.requestedView)
    }

    /** 見ている Issue のコメントへのリンクは、画面を重ねずに見せる。離れた後で同じリンクを押しても、もう一度見せる */
    @Test
    fun showsAnchorInShownIssue() {
        val anchor = ItemAnchor("issuecomment-1")
        val link = GitHubLink.Issue(issue.ref, anchor)
        navigator.open(issue)
        repeat(2) {
            navigator.open(link)

            assertEquals(listOf<NavKey>(issue), backStack)
            assertEquals(anchor, navigator.requestedAnchor)
            navigator.anchorShown()
        }

        navigator.back()
        repeat(2) { navigator.open(link) }

        assertEquals(listOf<NavKey>(issue.copy(anchor = anchor)), backStack)
        assertEquals(anchor, navigator.requestedAnchor)
    }

    /** 会話と出来事は、アクティビティのタブに並んでいる */
    @Test
    fun opensAnchorInActivity() {
        val view = PullView(PullTab.Activity, anchor = ItemAnchor("pullrequestreview-1"))
        navigator.open(GitHubLink.Pull(pull, view.anchor))

        assertEquals(listOf<NavKey>(Route.Pull(pull, view)), backStack)
    }

    /** Checks から差分の行を開くと、Checks の上に重ね、戻ると Checks が出る */
    @Test
    fun opensDiffOverChecks() {
        val place = DiffPlace(DiffPosition("a.kt", line = 3))
        navigator.open(GitHubLink.Pull(pull))
        navigator.open(GitHubLink.Checks(pull))

        navigator.open(Route.Pull(pull, place))

        assertEquals(listOf<NavKey>(Route.Pull(pull), Route.Checks(pull), Route.Pull(pull, place)), backStack)
        assertEquals(null, navigator.requestedView)
    }

    /** URL から Checks を開いても、戻ると PR が出る。見ている PR の Checks なら、見ていたタブに戻る */
    @Test
    fun opensChecksOverPull() {
        repeat(2) { navigator.open(GitHubLink.Checks(pull)) }

        assertEquals(listOf<NavKey>(Route.Pull(pull), Route.Checks(pull)), backStack)
        navigator.back()
        navigator.open(GitHubLink.Checks(pull))
        assertEquals(listOf<NavKey>(Route.Pull(pull), Route.Checks(pull)), backStack)
        assertEquals(null, navigator.requestedView)
    }

    /** push を知らせるメールから開いても、戻ると PR が出る */
    @Test
    fun opensPushOverPull() {
        repeat(2) { navigator.open(GitHubLink.Push(pull, "0123abc", "abc1234")) }

        val push = Route.Comparison(octavo, "0123abc", "abc1234", isDirect = true, pull)
        assertEquals(listOf<NavKey>(Route.Pull(pull), push), backStack)
    }

    /** 見ている PR へのリンクを押しても、見ていたタブのままにする */
    @Test
    fun keepsTabOfShownPull() {
        repeat(2) { navigator.open(GitHubLink.Pull(pull)) }

        assertEquals(listOf<NavKey>(Route.Pull(pull)), backStack)
        assertEquals(null, navigator.requestedView)
    }

    /** 差分の中を指すリンクを、離れた後でもう一度押しても、その場所を見せる */
    @Test
    fun showsAnchorInDiff() {
        val link = GitHubLink.Diff(pull, DiffAnchor("0123abc"))
        val view = PullView(PullTab.Diff, DiffPlace(anchor = link.anchor))
        repeat(2) { navigator.open(link) }

        assertEquals(listOf<NavKey>(Route.Pull(pull, view)), backStack)
        assertEquals(view, navigator.requestedView)
    }

    @Test
    fun opensComparisonLink() {
        navigator.open(GitHubLink.Comparison(octavo, "v1", "v2"))

        assertEquals(listOf<NavKey>(Route.Comparison(octavo, "v1", "v2")), backStack)
    }
}
