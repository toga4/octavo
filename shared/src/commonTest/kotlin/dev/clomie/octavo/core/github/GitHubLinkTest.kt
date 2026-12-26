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
            "https://github.com/login/device",
            "https://github.com/toga4/octavo",
            "https://github.com/toga4/octavo/labels",
            // 条件の付いた一覧と、ワークフローごとの一覧
            "https://github.com/toga4/octavo/actions?query=is%3Afailure",
            "https://github.com/toga4/octavo/actions/workflows/ci.yaml",
            "https://github.com/toga4/octavo/releases?page=2",
            "https://github.com/toga4/octavo/releases/latest",
            "https://github.com/toga4/octavo/releases/download/v0.1.202/octavo-0.1.202.apk",
            "https://github.com/toga4/octavo/pull/42/commits/main",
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
    fun ignoresTextWithoutUrl() {
        assertNull(GitHubLink.find("toga4/octavo#42"))
    }
}
