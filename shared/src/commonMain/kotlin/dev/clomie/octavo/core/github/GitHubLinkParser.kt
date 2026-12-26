package dev.clomie.octavo.core.github

import io.ktor.http.decodeURLPart

/** [url] の開き先。アプリに対応する画面が無ければ null */
internal fun parseGitHubLink(url: String): GitHubLink? =
    parsePull(url) ?: parseIssue(url) ?: parseCommit(url) ?: parseRun(url) ?: parseListing(url)
        ?: parseRelease(url) ?: parseCode(url) ?: parseProfile(url)

private fun parsePull(url: String): GitHubLink? {
    val (owner, repo, number, page) = PullUrl.matchEntire(url)?.destructured ?: return null
    // Int に収まらない番号の PR と Issue は無い
    val ref = PullRequestRef(owner, repo, number.toIntOrNull() ?: return null)
    return when (page) {
        "" -> GitHubLink.Pull(ref)
        "/checks" -> GitHubLink.Checks(ref)
        "/commits" -> GitHubLink.Commits(ref)
        "/files", "/changes" -> GitHubLink.Diff(ref)
        else -> GitHubLink.Commit(ref, page.removePrefix("/commits/"))
    }
}

private fun parseIssue(url: String): GitHubLink? {
    val (owner, repo, number) = IssueUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.Issue(IssueRef(owner, repo, number.toIntOrNull() ?: return null))
}

private fun parseCommit(url: String): GitHubLink? {
    val (owner, repo, sha) = CommitUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.RepositoryCommit(RepositoryRef(owner, repo), sha)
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

private fun parseRelease(url: String): GitHubLink? {
    val (owner, repo, tag) = ReleaseUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.Release(ReleaseRef(RepositoryRef(owner, repo), tag.decodeURLPart()))
}

/**
 * ファイルとフォルダーの URL は、ブランチの名前とパスの境目が分からない。
 * ここでは最初の `/` で分け、読むときに確かめる。
 */
private fun parseCode(url: String): GitHubLink? {
    RepositoryUrl.matchEntire(url)?.let { match ->
        val (owner, repo) = match.destructured
        if (owner.lowercase() in ReservedNames) return null
        return GitHubLink.Folder(CodePlace(RepositoryRef(owner, repo.removeSuffix(".git"))))
    }
    val (owner, repo, kind, rest, fragment) = CodeUrl.matchEntire(url)?.destructured ?: return null
    val decoded = rest.decodeURLPart()
    val place =
        CodePlace(
            RepositoryRef(owner, repo),
            revision = decoded.substringBefore('/').takeIf { it != "HEAD" },
            path = decoded.substringAfter('/', ""),
        )
    return if (kind.lowercase() == "tree") GitHubLink.Folder(place) else GitHubLink.File(place, linesOf(fragment))
}

private fun parseProfile(url: String): GitHubLink? {
    val match = OrganizationUrl.matchEntire(url) ?: ProfileUrl.matchEntire(url) ?: return null
    val (login, path) = match.destructured
    if (login.lowercase() in ReservedNames) return null
    val group = PeopleGroup.entries.firstOrNull { it.path == path.lowercase() }
    if (group != null) return GitHubLink.People(login, group)
    return GitHubLink.Profile(
        login,
        GitHubLink.Profile.Page.entries
            .first { it.path == path.lowercase() },
    )
}

private fun linesOf(fragment: String): LineRange? {
    val (first, last) = Lines.matchEntire(fragment)?.destructured ?: return null
    val start = first.toIntOrNull()?.takeIf { it > 0 } ?: return null
    val end = last.toIntOrNull()?.takeIf { it > 0 } ?: start
    return LineRange(minOf(start, end), maxOf(start, end))
}

/**
 * 利用者と organization の名前に使えない、GitHub の画面の名前。
 *
 * GitHub は一覧を公開していないため、足りないことがある。利用者の画面は、見つからない名前をブラウザで開けるようにする。
 */
private val ReservedNames =
    setOf("about", "account", "advisories", "apps", "codespaces", "collections", "contact", "copilot") +
        setOf("customer-stories", "dashboard", "discussions", "edu", "enterprise", "enterprises", "events") +
        setOf("explore", "features", "gist", "home", "issues", "join", "login", "logout", "marketplace") +
        setOf("mobile", "models", "new", "newsroom", "notifications", "open-source", "organizations", "orgs") +
        setOf("premium-support", "pricing", "projects", "pulls", "readme", "repos", "resources", "search") +
        setOf("security", "sessions", "settings", "signup", "site", "solutions", "sponsors", "stars") +
        setOf("team", "topics", "trending", "trust-center", "users", "watching", "why-github")

private val PullUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/pull/(\d+)""" +
            """(/files|/changes|/checks|/commits(?:/[0-9a-f]{7,40})?)?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )
private val IssueUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/issues/(\d+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** ブランチの名前でも開ける URL だが、名前と番号を見分けられるように、番号だけを受け取る */
private val CommitUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/commit/([0-9a-f]{7,40})/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 絞る条件の付いた一覧は、同じ条件で開けないため、含めない */
private val ListingUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/(issues|pulls|actions|releases)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

private val RepositoryUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 絞る条件の付いた一覧と、アプリに無いタブは、含めない */
private val ProfileUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/?(?:\?tab=(repositories|stars|followers|following))?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )
private val OrganizationUrl =
    Regex(
        """https?://(?:www\.)?github\.com/orgs/([\w-]+)/(repositories|people)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )
private val CodeUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/(blob|tree)/([^?#]+?)/?(?:\?[^#]*)?(?:#(.*))?""",
        RegexOption.IGNORE_CASE,
    )

/** 行の中の位置 (`C5`) は読み飛ばす */
private val Lines = Regex("""L(\d+)(?:C\d+)?(?:-L(\d+)(?:C\d+)?)?""")

/** タグの名前は `/` を含むことがある */
private val ReleaseUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/releases/tag/([^?#]+?)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )
private val RunUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/actions/runs/(\d+)""" +
            """(?:/attempts/(\d+))?(?:/job/(\d+))?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )
