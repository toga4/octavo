package dev.clomie.octavo.core.github

/** [url] の開き先。アプリに対応する画面が無ければ null */
internal fun parseGitHubLink(url: String): GitHubLink? =
    parsePull(url) ?: parseIssue(url) ?: parseDiscussion(url) ?: parseCommit(url) ?: parseComparison(url)
        ?: parseRun(url)
        ?: parseRuns(url) ?: parseListing(url) ?: parseRelease(url) ?: parseCode(url) ?: parseHistory(url)
        ?: parseProject(url) ?: parseProfile(url)

private fun parsePull(url: String): GitHubLink? {
    val (owner, repo, number, page) = PullUrl.matchEntire(url)?.destructured ?: return null
    // Int に収まらない番号の PR・Issue・Discussion は無い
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

private fun parseDiscussion(url: String): GitHubLink? {
    val (owner, repo, number) = DiscussionUrl.matchEntire(url)?.destructured ?: return null
    return GitHubLink.Discussion(DiscussionRef(owner, repo, number.toIntOrNull() ?: return null))
}

private fun parseCommit(url: String): GitHubLink? {
    val (owner, repo, sha, page) = CommitUrl.matchEntire(url)?.destructured ?: return null
    val repository = RepositoryRef(owner, repo)
    if (page.isNotEmpty()) return GitHubLink.CommitChecks(repository, sha)
    return GitHubLink.RepositoryCommit(repository, sha)
}

private fun parseComparison(url: String): GitHubLink? {
    val (owner, repo, before, dots, after) = ComparisonUrl.matchEntire(url)?.destructured ?: return null
    if (NewPullQuery.containsMatchIn(url) || after.endsWith(".diff") || after.endsWith(".patch")) return null
    return GitHubLink.Comparison(
        RepositoryRef(owner, repo),
        before.decodeUrl() ?: return null,
        after.decodeUrl() ?: return null,
        isDirect = dots == "..",
    )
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
    return GitHubLink.Release(ReleaseRef(RepositoryRef(owner, repo), tag.decodeUrl() ?: return null))
}

private fun parseProject(url: String): GitHubLink? {
    val (kind, owner, number, view) = ProjectUrl.matchEntire(url)?.destructured ?: return null
    val ref = ProjectRef(owner, isOrganization = kind.lowercase() == "orgs", number.toIntOrNull() ?: return null)
    return GitHubLink.Project(ref, view.toIntOrNull())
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

/**
 * 利用者と organization の名前に使えない、GitHub の画面の名前。
 *
 * GitHub は一覧を公開していないため、足りないことがある。利用者の画面は、見つからない名前をブラウザで開けるようにする。
 */
internal val ReservedNames =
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

/** ブランチとタグの名前は `/` を含むことがあるが、`..` は含まない。片方の名前だけの URL は、PR を作る画面を開く */
private val ComparisonUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/([\w.-]+)/compare/([^?#]+?)(\.{2,3})([^?#]+?)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 比較の URL に付けると、PR を作る画面が開く */
private val NewPullQuery = Regex("""\?(?:[^#]*&)?(?:expand|quick_pull)=1""")

/** 絞る条件の付いた一覧は、同じ条件で開けないため、含めない。organization の画面にある Discussion の一覧も受け取らない */
private val ListingUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(?!(?:orgs|users)/)([\w-]+)/([\w.-]+)/""" +
            """(issues|pulls|releases|discussions|projects)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 絞る条件の付いた一覧と、アプリに無いタブは、含めない */
private val ProfileUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/?(?:\?tab=(repositories|projects|stars|followers|following))?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )
private val OrganizationUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(?:orgs|users(?=/[\w-]+/projects))/([\w-]+)/""" +
            """(repositories|people|projects)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 項目を選んだ URL も、Project を開く */
private val ProjectUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(orgs|users)/([\w-]+)/projects/(\d+)(?:/views/(\d+))?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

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
