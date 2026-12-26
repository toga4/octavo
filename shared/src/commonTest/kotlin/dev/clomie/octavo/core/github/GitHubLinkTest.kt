package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GitHubLinkTest {
    private val pull = GitHubLink.Pull(PullRequestRef("toga4", "octavo.app", 42))

    @Test
    fun findsPull() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42",
            "http://www.github.com/toga4/octavo.app/pull/42/",
            "https://GitHub.com/toga4/octavo.app/pull/42?notification_referrer_id=1",
            "https://github.com/toga4/octavo.app/pull/42#issuecomment-1",
            "差分を読みやすくする https://github.com/toga4/octavo.app/pull/42 を見て",
            "[#42](https://github.com/toga4/octavo.app/pull/42)。",
            "See https://github.com/toga4/octavo.app/pull/42.",
            "https://github.com/toga4/octavo.app/pull/42, please!",
            "見た? https://github.com/toga4/octavo.app/pull/42?!",
            "https://example.com/ https://github.com/toga4/octavo.app/pull/42",
        ).forEach { assertEquals(pull, GitHubLink.find(it), it) }
    }

    /** 本文のリンクは、括弧などを含んでも途中で切らない */
    @Test
    fun opensWholeUrl() {
        assertEquals(pull, GitHubLink.of("https://github.com/toga4/octavo.app/pull/42"))
        assertEquals(
            GitHubLink.Unsupported("https://ja.wikipedia.org/wiki/Octavo_(book)"),
            GitHubLink.of("https://ja.wikipedia.org/wiki/Octavo_(book)"),
        )
    }

    @Test
    fun findsDiff() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42/files",
            "https://github.com/toga4/octavo.app/pull/42/changes#diff-0123abc",
            "https://github.com/toga4/octavo.app/pull/42/files/?w=1",
        ).forEach { assertEquals(GitHubLink.Diff(pull.ref), GitHubLink.find(it), it) }
    }

    @Test
    fun findsChecks() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42/checks",
            "https://github.com/toga4/octavo.app/pull/42/checks?check_run_id=159649110240",
        ).forEach { assertEquals(GitHubLink.Checks(pull.ref), GitHubLink.find(it), it) }
    }

    @Test
    fun findsCommits() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42/commits",
            "https://github.com/toga4/octavo.app/pull/42/commits/",
        ).forEach { assertEquals(GitHubLink.Commits(pull.ref), GitHubLink.find(it), it) }
        listOf(
            "https://github.com/toga4/octavo.app/pull/42/commits/abc1234",
            "https://github.com/toga4/octavo.app/pull/42/commits/abc1234?w=1#diff-0123abc",
        ).forEach { assertEquals(GitHubLink.Commit(pull.ref, "abc1234"), GitHubLink.find(it), it) }
    }

    @Test
    fun findsRepositoryCommit() {
        listOf(
            "https://github.com/toga4/octavo.app/commit/abc1234",
            "https://github.com/toga4/octavo.app/commit/abc1234/",
            "https://github.com/toga4/octavo.app/commit/abc1234?w=1#diff-0123abc",
        ).forEach { assertEquals(GitHubLink.RepositoryCommit(pull.ref.repository, "abc1234"), GitHubLink.find(it), it) }
    }

    @Test
    fun findsChecksOfCommit() {
        listOf(
            "https://github.com/toga4/octavo.app/commit/abc1234/checks",
            "https://github.com/toga4/octavo.app/commit/abc1234/checks/",
            "https://github.com/toga4/octavo.app/commit/abc1234/checks?check_suite_id=1",
        ).forEach { assertEquals(GitHubLink.CommitChecks(pull.ref.repository, "abc1234"), GitHubLink.find(it), it) }
    }

    @Test
    fun findsComparison() {
        val octavo = pull.ref.repository
        listOf(
            "main...topic" to GitHubLink.Comparison(octavo, "main", "topic"),
            "v1.0...v1.1/" to GitHubLink.Comparison(octavo, "v1.0", "v1.1"),
            "release/1.0...hana-k:fix/line?w=1#diff-0123abc" to
                GitHubLink.Comparison(octavo, "release/1.0", "hana-k:fix/line"),
            "9ab44e1..7be20d1" to GitHubLink.Comparison(octavo, "9ab44e1", "7be20d1", isDirect = true),
            "main...%E8%A1%8C" to GitHubLink.Comparison(octavo, "main", "行"),
        ).forEach { (path, link) ->
            assertEquals(link, GitHubLink.find("https://github.com/toga4/octavo.app/compare/$path"), path)
        }
    }

    /** 1 つの名前だけの URL と `expand` の付いた URL は PR を作る画面を、`.diff` と `.patch` は文を開く */
    @Test
    fun leavesOtherComparisonsToBrowser() {
        listOf("topic", "main...topic?expand=1", "main...topic?w=1&quick_pull=1", "v1...v2.diff", "v1...v2.patch")
            .map { "https://github.com/toga4/octavo/compare/$it" }
            .forEach { assertEquals(GitHubLink.Unsupported(it), GitHubLink.of(it)) }
    }

    @Test
    fun findsHistory() {
        val octavo = CodePlace(RepositoryRef("toga4", "octavo"))
        listOf(
            "https://github.com/toga4/octavo/commits" to octavo,
            "https://github.com/toga4/octavo/commits/" to octavo,
            "https://github.com/toga4/octavo/commits/HEAD/src" to octavo.at("src"),
            "https://github.com/toga4/octavo/commits/main/" to octavo.copy(revision = "main"),
            "https://github.com/toga4/octavo/commits/v1/docs/%E8%A8%AD%E8%A8%88.md" to
                CodePlace(octavo.repository, "v1", "docs/設計.md"),
        ).forEach { (url, place) -> assertEquals(GitHubLink.History(place), GitHubLink.find(url), url) }
    }

    @Test
    fun findsIssue() {
        listOf(
            "https://github.com/toga4/octavo.app/issues/7",
            "https://github.com/toga4/octavo.app/issues/7/",
            "https://github.com/toga4/octavo.app/issues/7#issuecomment-1",
            "一覧を足す https://github.com/toga4/octavo.app/issues/7?notification_referrer_id=1",
        ).forEach { assertEquals(GitHubLink.Issue(IssueRef("toga4", "octavo.app", 7)), GitHubLink.find(it), it) }
    }

    @Test
    fun findsRunAndJob() {
        val run = RunRef(RepositoryRef("toga4", "octavo.app"), 51814407204)
        listOf(
            "https://github.com/toga4/octavo.app/actions/runs/51814407204",
            "https://github.com/toga4/octavo.app/actions/runs/51814407204/?pr=42",
        ).forEach { assertEquals(GitHubLink.Run(run), GitHubLink.find(it), it) }
        assertEquals(
            GitHubLink.Run(run, attempt = 2),
            GitHubLink.find("https://github.com/toga4/octavo.app/actions/runs/51814407204/attempts/2"),
        )
        listOf(
            "https://github.com/toga4/octavo.app/actions/runs/51814407204/job/160186606964",
            "https://github.com/toga4/octavo.app/actions/runs/51814407204/job/160186606964?pr=42#step:9:120",
        ).forEach { assertEquals(GitHubLink.Job(JobRef(run, 160186606964)), GitHubLink.find(it), it) }
    }

    @Test
    fun findsListings() {
        val repository = RepositoryRef("toga4", "octavo.app")
        val root = "https://github.com/toga4/octavo.app"

        mapOf(
            "issues" to GitHubLink.Listing.Kind.Issues,
            "pulls" to GitHubLink.Listing.Kind.Pulls,
            "actions" to GitHubLink.Listing.Kind.Actions,
            "releases" to GitHubLink.Listing.Kind.Releases,
        ).forEach { (path, kind) ->
            listOf("", "/", "#content").forEach { rest ->
                assertEquals(GitHubLink.Listing(repository, kind), GitHubLink.find("$root/$path$rest"), "$path$rest")
            }
        }
        // 絞る条件や、別の内容の付いた URL は、違うものを見せないように、ブラウザで開く
        listOf("issues?q=is%3Aclosed", "issues/new", "issues/created_by/hana-k", "pulls/hana-k").forEach {
            assertEquals(GitHubLink.Unsupported("$root/$it"), GitHubLink.find("$root/$it"), it)
        }
    }

    /** 本文には、途中で切れた URL も書ける */
    @Test
    fun leavesBrokenUrlsToBrowser() {
        listOf("releases/tag/100%", "compare/a%...b", "blob/main/%zz", "commits/main/%")
            .map { "https://github.com/toga4/octavo/$it" }
            .forEach { assertEquals(GitHubLink.Unsupported(it), GitHubLink.of(it), it) }
    }

    @Test
    fun findsReleases() {
        val repository = RepositoryRef("toga4", "octavo.app")
        mapOf(
            "https://github.com/toga4/octavo.app/releases/tag/v0.1.202" to "v0.1.202",
            // タグの名前は、`/` や `+` を含むことがある
            "https://github.com/toga4/octavo.app/releases/tag/ui/v1.0%2Bbuild" to "ui/v1.0+build",
            "https://github.com/toga4/octavo.app/releases/tag/%E7%89%88-1#files" to "版-1",
        ).forEach { (url, tag) ->
            assertEquals(GitHubLink.Release(ReleaseRef(repository, tag)), GitHubLink.find(url), url)
        }
        val ref = ReleaseRef(repository, "ui/版 1#a?b")
        assertEquals(GitHubLink.Release(ref), GitHubLink.find(ref.url))
    }

    @Test
    fun leavesOtherPagesToBrowser() {
        listOf(
            // 利用者のページと URL の形が同じ、案内のページ
            "https://github.com/pricing",
            "https://github.com/toga4?tab=packages",
            "https://github.com/toga4?tab=repositories&q=octavo",
            "https://github.com/orgs/nagi/teams",
            "https://github.com/dependabot%5Bbot%5D",
            // 利用者の名前に見えても、リポジトリではない
            "https://github.com/login/device",
            "https://github.com/settings/profile",
            "https://github.com/orgs/octavo",
            "https://github.com/apps/dependabot",
            "https://github.com/advisories/GHSA-0000-0000-0000",
            "https://github.com/toga4/octavo/labels",
            // 条件の付いた一覧と、ワークフローごとの一覧
            "https://github.com/toga4/octavo/actions?query=is%3Afailure",
            "https://github.com/toga4/octavo/actions/workflows/ci.yaml",
            "https://github.com/toga4/octavo/releases?page=2",
            "https://github.com/toga4/octavo/releases/latest",
            "https://github.com/toga4/octavo/releases/download/v0.1.202/octavo-0.1.202.apk",
            "https://github.com/toga4/octavo/pull/42/commits/main",
            "https://github.com/toga4/octavo/commit/main",
            "https://github.com/toga4/octavo/commits/main?author=toga4",
            "https://github.com/toga4/octavo/commit/abc1234.patch",
            "https://github.com/toga4/octavo/pull/42/files/abc1234..def5678",
            "https://github.com/toga4/octavo/pull/99999999999",
            "https://github.com/toga4/octavo/milestones",
            "https://github.com/toga4/octavo/actions/runs/51814407204/workflow",
            "https://github.com/toga4/octavo/actions/runs/99999999999999999999",
            "https://github.com/toga4/octavo/issues/new",
            "https://github.com/toga4/octavo/issues/99999999999",
            "https://github.com.example.com/toga4/octavo/pull/42",
            "https://example.com/?u=github.com/toga4/octavo/pull/42",
        ).forEach { assertEquals(GitHubLink.Unsupported(it), GitHubLink.find(it), it) }
    }

    @Test
    fun findsProfile() {
        listOf("https://github.com/hana-k", "https://www.github.com/hana-k/", "https://github.com/hana-k#top").forEach {
            assertEquals(GitHubLink.Profile("hana-k"), GitHubLink.of(it), it)
        }
        mapOf(
            "https://github.com/hana-k?tab=repositories" to GitHubLink.Profile.Page.Repositories,
            "https://github.com/hana-k/?tab=stars" to GitHubLink.Profile.Page.Stars,
            "https://github.com/orgs/hana-k/repositories" to GitHubLink.Profile.Page.Repositories,
        ).forEach { (link, page) -> assertEquals(GitHubLink.Profile("hana-k", page), GitHubLink.of(link), link) }
    }

    /** アプリが人の数から開く URL を、アプリの中で開ける */
    @Test
    fun findsPeople() {
        for (group in PeopleGroup.entries) {
            assertEquals(GitHubLink.People("hana-k", group), GitHubLink.of(group.urlOf("hana-k")))
        }
    }

    @Test
    fun ignoresTextWithoutUrl() {
        assertNull(GitHubLink.find("toga4/octavo#42"))
    }

    @Test
    fun findsFile() {
        val file = CodePlace(RepositoryRef("toga4", "octavo.app"), "main", "src/日本語 a.kt")
        val url = "https://github.com/toga4/octavo.app/blob/main/src/%E6%97%A5%E6%9C%AC%E8%AA%9E%20a.kt"
        mapOf(
            url to null,
            "$url?plain=1#L10" to LineRange(10),
            "$url#L10-L20" to LineRange(10, 20),
            "$url#L20C3-L10C5" to LineRange(10, 20),
            "$url#top" to null,
        ).forEach { (link, lines) -> assertEquals(GitHubLink.File(file, lines), GitHubLink.of(link), link) }
        assertEquals(url, file.url())
        assertEquals("$url#L10-L20", file.url(LineRange(10, 20)))
        val blame = file.blameUrl(LineRange(10))
        assertEquals(GitHubLink.File(file, LineRange(10), isBlame = true), GitHubLink.of(blame), blame)
    }

    /** `HEAD` は、既定のブランチを指す */
    @Test
    fun findsFolder() {
        val octavo = RepositoryRef("toga4", "octavo.app")
        mapOf(
            "https://github.com/toga4/octavo.app" to CodePlace(octavo),
            "https://github.com/toga4/octavo.app/#readme" to CodePlace(octavo),
            "https://github.com/toga4/octavo.app.git" to CodePlace(octavo),
            "https://github.com/toga4/octavo.app/tree/main" to CodePlace(octavo, "main"),
            "https://github.com/toga4/octavo.app/tree/feature/x/src/" to CodePlace(octavo, "feature", "x/src"),
            "https://github.com/toga4/octavo.app/tree/HEAD/src" to CodePlace(octavo, path = "src"),
        ).forEach { (link, place) -> assertEquals(GitHubLink.Folder(place), GitHubLink.of(link), link) }
    }
}
