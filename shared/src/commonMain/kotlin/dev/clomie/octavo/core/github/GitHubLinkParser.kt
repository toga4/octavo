package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.diff.DiffAnchor

/** [url] の開き先。アプリに対応する画面が無ければ null */
internal fun parseGitHubLink(url: String): GitHubLink? = Parsers.firstNotNullOfOrNull { parse -> parse(url) }

/** この順に試し、初めに読めたものを使う */
private val Parsers: List<(String) -> GitHubLink?> =
    listOf(
        ::parsePull,
        ::parseIssue,
        ::parseItemArtifact,
        ::parseDiscussion,
        ::parseCommit,
        ::parseComparison,
        ::parseNewPull,
        ::parseRun,
        ::parseRuns,
        ::parseListing,
        ::parseBranches,
        ::parseRelease,
        ::parseNewRelease,
        ::parseCode,
        ::parseHistory,
        ::parseProject,
        ::parsePackage,
        ::parseProfile,
    )

private fun parsePull(url: String): GitHubLink? {
    val (owner, repo, number, page) = PullUrl.matchEntire(url)?.destructured ?: return null
    // Int に収まらない番号の PR・Issue・Discussion は無い
    val ref = PullRequestRef(owner, repo, number.toIntOrNull() ?: return null)
    val anchor = ItemAnchor.of(url)
    val place = DiffAnchor.of(url)
    return when (page.lowercase()) {
        "" -> {
            GitHubLink.Pull(ref, anchor)
        }

        "/checks" -> {
            GitHubLink.Checks(ref)
        }

        "/artifacts" -> {
            GitHubLink.Artifacts(ref)
        }

        "/commits" -> {
            GitHubLink.Commits(ref)
        }

        // 差分の URL が会話を指していれば、会話を並べる画面で見せる
        "/files", "/changes" -> {
            if (anchor == null) GitHubLink.Diff(ref, place) else GitHubLink.Pull(ref, anchor)
        }

        else -> {
            val commits = page.substringAfterLast('/').split("..")
            if (commits.size == 1) return GitHubLink.Commit(ref, commits.single(), place)
            GitHubLink.Push(ref, commits.first(), commits.last(), place)
        }
    }
}

private fun parseIssue(url: String): GitHubLink? {
    val (owner, repo, number) = IssueUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.Issue(IssueRef(owner, repo, number.toIntOrNull() ?: return null), ItemAnchor.of(url))
}

private fun parseItemArtifact(url: String): GitHubLink? {
    val (owner, repo, kind, item, artifact) = ItemArtifactUrl.matchEntire(url)?.destructured ?: return null
    val number = item.toIntOrNull() ?: return null
    val ref = if (kind.lowercase() == "pull") PullRequestRef(owner, repo, number) else IssueRef(owner, repo, number)
    return GitHubLink.ItemArtifact(ItemArtifactRef(ref, artifact.toIntOrNull() ?: return null))
}

private fun parseDiscussion(url: String): GitHubLink? {
    val (owner, repo, number) = DiscussionUrl.matchEntire(url)?.destructured ?: return null
    val ref = DiscussionRef(owner, repo, number.toIntOrNull() ?: return null)
    // Discussion には、番号で引ける出来事が無い
    return GitHubLink.Discussion(ref, ItemAnchor.of(url)?.takeIf { it.event == null })
}

private fun parseCommit(url: String): GitHubLink? {
    val (owner, repo, sha, page) = CommitUrl.matchEntire(url)?.destructured ?: return null
    val repository = RepositoryRef(owner, repo)
    if (page.isNotEmpty()) return GitHubLink.CommitChecks(repository, sha)
    return GitHubLink.RepositoryCommit(repository, sha, DiffAnchor.of(url))
}

private fun parseRun(url: String): GitHubLink? {
    val (owner, repo, id, attempt, job) = RunUrl.matchEntire(url)?.destructured ?: return null
    val run = RunRef(RepositoryRef(owner, repo), id.toLongOrNull() ?: return null)
    if (job.isNotEmpty()) return GitHubLink.Job(JobRef(run, job.toLongOrNull() ?: return null))
    return GitHubLink.Run(run, attempt.toIntOrNull())
}

private fun parseListing(url: String): GitHubLink? {
    val (owner, repo, path) = ListingUrl.matchEntire(url)?.destructured ?: return null
    val kind =
        GitHubLink.Listing.Kind.entries
            .first { it.path == path.lowercase() }
    return GitHubLink.Listing(RepositoryRef(owner, repo), kind)
}

/** 並べるものを書かない URL では、GitHub の Web は、分けた一覧をまとめて見せる */
private fun parseBranches(url: String): GitHubLink? {
    val (owner, repo, path) = BranchesUrl.matchEntire(url)?.destructured ?: return null
    val view = BranchView.entries.firstOrNull { it.path == path.lowercase() } ?: BranchView.All
    return GitHubLink.Branches(RepositoryRef(owner, repo), view)
}

private fun parseRelease(url: String): GitHubLink? {
    val (owner, repo, tag) = ReleaseUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.Release(ReleaseRef(RepositoryRef(owner, repo), tag.decodeUrl() ?: return null))
}

private fun parseNewRelease(url: String): GitHubLink? {
    val (owner, repo, query) = NewReleaseUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.NewRelease(
        RepositoryRef(owner, repo),
        tag = query.queryValue("tag"),
        target = query.queryValue("target"),
        title = query.queryValue("title"),
        body = query.queryValue("body"),
    )
}

private val PullUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/pull/(\d+)""" +
            """(/(?:files|changes)(?:/[0-9a-f]{7,40}\.\.[0-9a-f]{7,40})?|/checks|/artifacts""" +
            """|/commits(?:/[0-9a-f]{7,40})?)?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )
private val IssueUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/issues/(\d+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )
private val ItemArtifactUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/(pull|issues)/(\d+)/artifacts/(\d+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** organization の画面にある Discussion の URL は、リポジトリの名前を含まないため、受け取らない */
private val DiscussionUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(?!orgs/)([\w-]+)/([\w.-]+)/discussions/(\d+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** ブランチの名前でも開ける URL だが、名前と番号を見分けられるように、番号だけを受け取る */
private val CommitUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/commit/([0-9a-f]{7,40})(/checks)?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 絞る条件の付いた一覧は、同じ条件で開けないため、含めない。organization の画面にある Discussion の一覧も受け取らない */
private val ListingUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(?!(?:orgs|users)/)([\w-]+)/([\w.-]+)/""" +
            """(issues|pulls|releases|discussions|projects)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

private val BranchesUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/branches(?:/(all|yours|active|stale))?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** タグの名前は `/` を含むことがある */
private val ReleaseUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/releases/tag/([^?#]+?)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )
private val NewReleaseUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/releases/new/?(?:\?([^#]*))?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )
private val RunUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/actions/runs/(\d+)""" +
            """(?:/attempts/(\d+))?(?:/job/(\d+))?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )
