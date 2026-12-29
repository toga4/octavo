package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.actions.RunEvent
import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.diff.DiffAnchor
import dev.clomie.octavo.core.diff.DiffSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GitHubLinkTest {
    private val pull = GitHubLink.Pull(PullRequestRef("toga4", "octavo.app", 42))

    @Test
    fun findsPull() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42",
            "http://www.github.com/toga4/octavo.app/pull/42/",
            "https://GitHub.com/toga4/octavo.app/pull/42?notification_referrer_id=1",
            "https://github.com/toga4/octavo.app/pull/42#top",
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

    /** 通知メールは、`#` の前に、GitHub が使う値を付ける */
    @Test
    fun findsAnchorInPull() {
        val mail = "?email_source=notifications&email_token=A&notification_id=%2Fpull%2F42%23event-1"
        listOf(
            "/pull/42#issuecomment-5000000001" to "issuecomment-5000000001",
            "/pull/42$mail#event-50000000002" to "event-50000000002",
            "/pull/42$mail#pullrequestreview-5000000003。" to "pullrequestreview-5000000003",
            "/pull/42#discussion_r12." to "discussion_r12",
            "/pull/42/files#r12" to "discussion_r12",
            "/pull/42/changes#discussion_r12" to "discussion_r12",
            "/pull/42#ref-pullrequest-5000000004" to "ref-pullrequest-5000000004",
            "/pull/42#ref-commit-0123abc" to "ref-commit-0123abc",
            "/pull/42#commits-pushed-0123abc" to "commits-pushed-0123abc",
        ).forEach { (path, name) ->
            val link = GitHubLink.find("https://github.com/toga4/octavo.app$path")
            assertEquals(pull.copy(anchor = ItemAnchor(name)), link, path)
        }
    }

    @Test
    fun findsAnchorInIssueAndDiscussion() {
        assertEquals(
            GitHubLink.Issue(IssueRef("toga4", "octavo.app", 7), ItemAnchor("issuecomment-1")),
            GitHubLink.find("https://github.com/toga4/octavo.app/issues/7?email_source=notifications#issuecomment-1"),
        )
        assertEquals(
            GitHubLink.Discussion(DiscussionRef("toga4", "octavo.app", 7), ItemAnchor("discussioncomment-12")),
            GitHubLink.find("https://github.com/toga4/octavo.app/discussions/7#discussioncomment-12"),
        )
    }

    @Test
    fun findsDiff() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42/files",
            "https://github.com/toga4/octavo.app/pull/42/changes#diff-0123abc",
            "https://github.com/toga4/octavo.app/pull/42/files/?w=1",
            "https://github.com/toga4/octavo.app/pull/42/Files",
        ).forEach { assertEquals(GitHubLink.Diff(pull.ref), GitHubLink.find(it), it) }
    }

    /** 差分の中のファイルは、パスの SHA-256 で指す */
    @Test
    fun findsAnchorInDiff() {
        val file = DiffAnchor("b335630551682c19a781afebcf4d07bf978fb1f8ac04c6bf87428ed5106870f5")
        val line = DiffAnchor.Line(DiffSide.After, 12)
        val name = "#diff-${file.pathHash}"
        mapOf(
            "/pull/42/files$name" to GitHubLink.Diff(pull.ref, file),
            "/pull/42/changes?w=1${name}R12" to GitHubLink.Diff(pull.ref, file.copy(first = line, last = line)),
            "/pull/42/commits/abc1234${name}L8-R12" to
                GitHubLink.Commit(
                    pull.ref,
                    "abc1234",
                    file.copy(first = DiffAnchor.Line(DiffSide.Before, 8), last = line),
                ),
            "/commit/abc1234$name" to GitHubLink.RepositoryCommit(pull.ref.repository, "abc1234", file),
            "/compare/v1...v2$name" to GitHubLink.Comparison(pull.ref.repository, "v1", "v2", anchor = file),
        ).forEach { (path, link) ->
            assertEquals(link, GitHubLink.find("https://github.com/toga4/octavo.app$path"), path)
        }
        assertTrue(file.isOf("README.md"))
        assertFalse(file.isOf("docs/README.md"))
    }

    /** push を知らせるメールのリンク */
    @Test
    fun findsPush() {
        listOf("files", "changes").forEach {
            assertEquals(
                GitHubLink.Push(pull.ref, "0123abc", "abc1234"),
                GitHubLink.find("https://github.com/toga4/octavo.app/pull/42/$it/0123abc..abc1234?email_token=A"),
                it,
            )
        }
    }

    @Test
    fun findsChecks() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42/checks",
            "https://github.com/toga4/octavo.app/pull/42/checks?check_run_id=159649110240",
            "https://github.com/toga4/octavo.app/pull/42/Checks",
        ).forEach { assertEquals(GitHubLink.Checks(pull.ref), GitHubLink.find(it), it) }
    }

    @Test
    fun findsCommits() {
        listOf(
            "https://github.com/toga4/octavo.app/pull/42/commits",
            "https://github.com/toga4/octavo.app/pull/42/commits/",
            "https://github.com/toga4/octavo.app/pull/42/Commits",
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

    @Test
    fun findsNewPull() {
        val octavo = RepositoryRef("toga4", "octavo.app")
        listOf(
            "compare" to GitHubLink.NewPull(octavo),
            "compare/topic" to GitHubLink.NewPull(octavo, head = "topic"),
            "pull/new/fix/line" to GitHubLink.NewPull(octavo, head = "fix/line"),
            "compare/main...topic?expand=1" to GitHubLink.NewPull(octavo, "main", "topic"),
            "compare/release/1.0...toga4:fix/line?w=1&quick_pull=1#x" to
                GitHubLink.NewPull(octavo, "release/1.0", "fix/line"),
            "compare/main...topic?quick_pull=1&title=%E8%A1%8C+1&body=a%26b%0Ac&labels=" to
                GitHubLink.NewPull(octavo, "main", "topic", title = "行 1", body = "a&b\nc"),
        ).forEach { (path, link) ->
            assertEquals(link, GitHubLink.find("https://github.com/toga4/octavo.app/$path"), path)
        }
    }

    /** fork のブランチからの PR は、アプリで作れない。`.diff` と `.patch` は文を開く */
    @Test
    fun leavesOtherComparisonsToBrowser() {
        listOf("main...hana-k:topic?expand=1", "hana-k:topic", "v1..v2?expand=1", "v1...v2.diff", "v1...v2.patch")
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
    fun findsDiscussion() {
        listOf(
            "https://github.com/toga4/octavo.app/discussions/7",
            "https://github.com/toga4/octavo.app/discussions/7/",
            "https://github.com/toga4/octavo.app/discussions/7#discussion-12",
            "https://github.com/toga4/octavo.app/discussions/7?sort=new",
        ).forEach {
            assertEquals(GitHubLink.Discussion(DiscussionRef("toga4", "octavo.app", 7)), GitHubLink.find(it), it)
        }
        // organization の画面の URL からは、リポジトリの名前が分からない
        listOf("https://github.com/orgs/toga4/discussions/7", "https://github.com/orgs/toga4/discussions").forEach {
            assertEquals(GitHubLink.Unsupported(it), GitHubLink.find(it), it)
        }
    }

    @Test
    fun findsIssue() {
        listOf(
            "https://github.com/toga4/octavo.app/issues/7",
            "https://github.com/toga4/octavo.app/issues/7/",
            "https://github.com/toga4/octavo.app/issues/7#issue-1",
            "一覧を足す https://github.com/toga4/octavo.app/issues/7?notification_referrer_id=1",
        ).forEach { assertEquals(GitHubLink.Issue(IssueRef("toga4", "octavo.app", 7)), GitHubLink.find(it), it) }
    }

    /** 共有のボタンで送った URL を押すと、同じ artifact を開く */
    @Test
    fun findsItemArtifact() {
        listOf(IssueRef("toga4", "octavo.app", 7), pull.ref).forEach { item ->
            val ref = ItemArtifactRef(item, 2)
            listOf(ref.url, "${ref.url}/", "${ref.url}?a=1#top", ref.url.replace("artifacts", "Artifacts")).forEach {
                assertEquals(GitHubLink.ItemArtifact(ref), GitHubLink.find(it), it)
            }
        }
        assertEquals(
            GitHubLink.ItemArtifact(ItemArtifactRef(pull.ref, 2)),
            GitHubLink.find("https://github.com/toga4/octavo.app/pull/42/artifacts/2"),
        )
    }

    @Test
    fun findsArtifactsOfPull() {
        listOf("artifacts", "artifacts/", "artifacts?a=1", "Artifacts").forEach {
            val url = "https://github.com/toga4/octavo.app/pull/42/$it"
            assertEquals(GitHubLink.Artifacts(pull.ref), GitHubLink.find(url), it)
        }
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
    fun findsNewRelease() {
        val repository = RepositoryRef("toga4", "octavo")
        val root = "https://github.com/toga4/octavo/releases/new"
        assertEquals(GitHubLink.NewRelease(repository), GitHubLink.find(root))
        assertEquals(
            GitHubLink.NewRelease(repository, "v0.2.0", "topic", "行を読みやすくする", "本文"),
            GitHubLink.find(
                "$root?tag=v0.2.0&target=topic&title=%E8%A1%8C%E3%82%92%E8%AA%AD%E3%81%BF%E3%82%84%E3%81%99%E3%81%8F" +
                    "%E3%81%99%E3%82%8B&body=%E6%9C%AC%E6%96%87",
            ),
        )
    }

    @Test
    fun findsBranches() {
        val repository = RepositoryRef("toga4", "octavo")
        val root = "https://github.com/toga4/octavo/branches"
        assertEquals(GitHubLink.Branches(repository, BranchView.All), GitHubLink.find(root))
        assertEquals(GitHubLink.Branches(repository, BranchView.All), GitHubLink.find("$root?query=wrap"))
        for (view in BranchView.entries) {
            assertEquals(GitHubLink.Branches(repository, view), GitHubLink.find(view.urlIn(repository)))
        }
    }

    @Test
    fun findsListings() {
        val repository = RepositoryRef("toga4", "octavo.app")
        val root = "https://github.com/toga4/octavo.app"

        mapOf(
            "issues" to GitHubLink.Listing.Kind.Issues,
            "pulls" to GitHubLink.Listing.Kind.Pulls,
            "releases" to GitHubLink.Listing.Kind.Releases,
            "discussions" to GitHubLink.Listing.Kind.Discussions,
            "projects" to GitHubLink.Listing.Kind.Projects,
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
    fun findsRuns() {
        val ci = RunQuery("ci.yaml")
        mapOf(
            "actions" to RunQuery(),
            "actions/" to RunQuery(),
            "actions#content" to RunQuery(),
            "actions?query=" to RunQuery(),
            "actions/workflows/ci.yaml" to ci,
            "actions/workflows/ci.yaml/?query=#top" to ci,
            "actions/workflows/%E5%85%AC%E9%96%8B.yml" to RunQuery("公開.yml"),
            "actions/workflows/ci.yaml?query=branch%3Arelease" to ci.copy(branch = "release"),
            "actions/workflows/ci.yaml?query=branch:release/1.0" to ci.copy(branch = "release/1.0"),
            "actions?query=is%3Afailure" to RunQuery(state = RunState.Failed),
            "actions?query=event%3Aworkflow_dispatch++" to RunQuery(event = RunEvent.Manual),
            "actions?query=actor%3Adependabot%5Bbot%5D" to RunQuery(actor = "dependabot[bot]"),
            "actions?query=is%3Asuccess+branch%3A%22feature%2Fa%2Bb%22%20event%3Apush+actor%3Ahana-k" to
                RunQuery(null, RunState.Passed, "feature/a+b", RunEvent.Push, "hana-k"),
        ).forEach { (path, query) ->
            val link = GitHubLink.Runs(RepositoryRef("toga4", "octavo.app"), query)
            assertEquals(link, GitHubLink.find("https://github.com/toga4/octavo.app/$path"), path)
        }
    }

    /** アプリの絞り込みで表せない条件を落として開くと、違うものを見せてしまう */
    @Test
    fun leavesOtherRunsToBrowser() {
        listOf(
            "actions?query=workflow%3ACI",
            "actions?query=is%3Acompleted",
            "actions?query=is%3Asuccess+is%3Afailure",
            "actions?query=is%3Asuccess+-branch%3Amain",
            "actions?query=event%3Adeployment",
            "actions?query=branch%3A",
            "actions?query=branch%3Arelease%2F*",
            "actions?query=branch%3A%22main",
            "actions?query=actor%3A%40me",
            "actions?query=branch",
            "actions?query=deploy+branch%3Amain",
            "actions?query=branch%3Amain&page=2",
            "actions?page=2",
            "actions/new",
            "actions/caches",
            "actions/workflows/ci.yaml/badge.svg",
            "actions/workflows/ci.yaml/badge.svg?branch=main",
            "actions/workflows/dependabot/dependabot-updates",
        ).map { "https://github.com/toga4/octavo/$it" }
            .forEach { assertEquals(GitHubLink.Unsupported(it), GitHubLink.of(it), it) }
    }

    /** 本文には、途中で切れた URL も書ける */
    @Test
    fun leavesBrokenUrlsToBrowser() {
        listOf("actions?query=branch%main", "releases/tag/100%", "compare/a%...b", "blob/main/%zz", "commits/main/%")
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
            "https://github.com/education",
            "https://github.com/password_reset/0123abc",
            "https://github.com/toga4?tab=sponsoring",
            "https://github.com/toga4?tab=repositories&q=octavo",
            "https://github.com/orgs/nagi/teams",
            "https://github.com/dependabot%5Bbot%5D",
            // 利用者の名前に見えても、リポジトリではない
            "https://github.com/login/device",
            "https://github.com/settings/profile",
            "https://github.com/github-copilot/signup",
            "https://github.com/orgs/octavo",
            "https://github.com/apps/dependabot",
            "https://github.com/advisories/GHSA-0000-0000-0000",
            "https://github.com/toga4/octavo/labels",
            // 条件の付いた一覧
            "https://github.com/toga4/octavo/releases?page=2",
            "https://github.com/toga4/octavo/releases/latest",
            "https://github.com/toga4/octavo/releases/download/v0.1.202/octavo-0.1.202.apk",
            "https://github.com/toga4/octavo/pull/42/commits/main",
            "https://github.com/toga4/octavo/commit/main",
            "https://github.com/toga4/octavo/commits/main?author=toga4",
            "https://github.com/toga4/octavo/commit/abc1234.patch",
            "https://github.com/toga4/octavo/pull/42/files/abc1234",
            "https://github.com/toga4/octavo/pull/99999999999",
            "https://github.com/toga4/octavo/pull/42/artifacts/99999999999",
            "https://github.com/toga4/octavo/pull/42/artifacts/new",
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
    fun findsProject() {
        val project = ProjectRef("nagi", isOrganization = true, 4)
        listOf("", "/", "?pane=issue&itemId=7").forEach {
            assertEquals(GitHubLink.Project(project), GitHubLink.of("https://github.com/orgs/nagi/projects/4$it"), it)
        }
        assertEquals(
            GitHubLink.Project(project.copy(isOrganization = false), view = 2),
            GitHubLink.of("https://github.com/users/nagi/projects/4/views/2"),
        )
        listOf("https://github.com/users/nagi/repositories", "https://github.com/orgs/nagi/projects/4/settings")
            .forEach {
                assertEquals(GitHubLink.Unsupported(it), GitHubLink.find(it), it)
            }
    }

    @Test
    fun findsPackage() {
        val container = PackageRef("nagi", isOrganization = true, PackageType.Container, "octavo/ci")
        mapOf(
            "orgs/nagi/packages/container/package/octavo%2Fci" to container,
            "users/nagi/packages/container/package/octavo%2Fci?tag=v1" to container.copy(isOrganization = false),
            // リポジトリの中の URL からは、持ち主が organization かが分からない
            "nagi/octavo/pkgs/container/octavo%2Fci" to container.copy(isOrganization = null),
            "orgs/nagi/packages/npm/package/wrap" to container.copy(type = PackageType.Npm, name = "wrap"),
        ).forEach { (path, ref) ->
            assertEquals(GitHubLink.Package(ref), GitHubLink.of("https://github.com/$path"), path)
        }
        // 番号だけの URL からは、API で読む名前が分からない
        listOf("nagi/octavo/packages/1425164", "orgs/nagi/packages/unknown/package/wrap").forEach {
            val url = "https://github.com/$it"
            assertEquals(GitHubLink.Unsupported(url), GitHubLink.of(url), it)
        }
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
            "https://github.com/hana-k?tab=projects" to GitHubLink.Profile.Page.Projects,
            "https://github.com/hana-k?tab=packages" to GitHubLink.Profile.Page.Packages,
            "https://github.com/orgs/hana-k/packages" to GitHubLink.Profile.Page.Packages,
            "https://github.com/orgs/hana-k/projects" to GitHubLink.Profile.Page.Projects,
            "https://github.com/users/hana-k/projects" to GitHubLink.Profile.Page.Projects,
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

    /** 文書の中の見出しを指す URL。README の見出しは、リポジトリの URL でも指せる */
    @Test
    fun findsHeading() {
        val repository = RepositoryRef("toga4", "octavo.app")
        val file = CodePlace(repository, "main", "docs/guide.md")
        for (heading in listOf("使い方", "%E4%BD%BF%E3%81%84%E6%96%B9")) {
            val document = "${file.url()}#$heading"
            assertEquals(GitHubLink.File(file, heading = "使い方"), GitHubLink.of(document), document)
            val readme = "https://github.com/toga4/octavo.app?tab=readme-ov-file#$heading"
            assertEquals(GitHubLink.Repository(repository, "使い方"), GitHubLink.of(readme), readme)
        }
        assertEquals(GitHubLink.File(file, heading = "使い方"), GitHubLink.of(file.headingUrl("使い方")))
        assertEquals(GitHubLink.Repository(repository), GitHubLink.of("https://github.com/toga4/octavo.app#"))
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
        ).forEach { (link, lines) -> assertEquals(GitHubLink.File(file, lines), GitHubLink.of(link), link) }
        assertEquals(url, file.url())
        assertEquals("$url#L10-L20", file.url(LineRange(10, 20)))
        val blame = file.blameUrl(LineRange(10))
        assertEquals(GitHubLink.File(file, LineRange(10), isBlame = true), GitHubLink.of(blame), blame)
    }

    @Test
    fun findsRepository() =
        mapOf(
            "https://github.com/toga4/octavo.app" to null,
            "https://github.com/toga4/octavo.app/#readme" to "readme",
            "https://github.com/toga4/octavo.app.git" to null,
        ).forEach { (link, heading) ->
            assertEquals(
                GitHubLink.Repository(RepositoryRef("toga4", "octavo.app"), heading),
                GitHubLink.of(link),
                link,
            )
        }

    /** `HEAD` は、既定のブランチを指す */
    @Test
    fun findsFolder() {
        val octavo = RepositoryRef("toga4", "octavo.app")
        mapOf(
            "https://github.com/toga4/octavo.app/tree/HEAD" to CodePlace(octavo),
            "https://github.com/toga4/octavo.app/tree/main" to CodePlace(octavo, "main"),
            "https://github.com/toga4/octavo.app/tree/feature/x/src/" to CodePlace(octavo, "feature", "x/src"),
            "https://github.com/toga4/octavo.app/tree/HEAD/src" to CodePlace(octavo, path = "src"),
        ).forEach { (link, place) -> assertEquals(GitHubLink.Folder(place), GitHubLink.of(link), link) }
    }
}
