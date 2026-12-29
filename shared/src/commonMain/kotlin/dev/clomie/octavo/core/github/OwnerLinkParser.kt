package dev.clomie.octavo.core.github

// 利用者か organization が持つものの URL

internal fun parseProject(url: String): GitHubLink? {
    val (kind, owner, number, view) = ProjectUrl.matchEntire(url)?.destructured ?: return null
    val ref = ProjectRef(owner, isOrganization = kind.lowercase() == "orgs", number.toIntOrNull() ?: return null)
    return GitHubLink.Project(ref, view.toIntOrNull())
}

internal fun parsePackage(url: String): GitHubLink? {
    val match = PackageUrl.matchEntire(url)
    val (kind, owner, path, name) = (match ?: RepositoryPackageUrl.matchEntire(url))?.destructured ?: return null
    val type = PackageType.entries.find { it.path == path.lowercase() } ?: return null
    val isOrganization = if (match == null) null else kind.lowercase() == "orgs"
    return GitHubLink.Package(PackageRef(owner, isOrganization, type, name.decodeUrl() ?: return null))
}

internal fun parseProfile(url: String): GitHubLink? {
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
 * GitHub は一覧を公開していないため、足りないことがある。利用者とリポジトリの画面は、見つからない名前をブラウザで開けるようにする。
 */
internal val ReservedNames =
    setOf("about", "accelerator", "account", "account_verifications", "advisories", "apps", "blog") +
        setOf("business", "codespaces", "collections", "contact", "contributing", "copilot", "customer") +
        setOf("customer-stories", "customer-terms", "customers", "dashboard", "developer", "discover") +
        setOf("discussions", "edu", "education", "enterprise", "enterprises", "events", "explore") +
        setOf("features", "feed", "frequently-asked-questions", "get_started", "gist", "gists") +
        setOf("git-guides", "github-copilot", "guides", "help", "home", "issues", "join", "launch") +
        setOf("learn", "login", "logos", "logout", "mac", "maintenance", "marketplace", "mcp", "mirrors") +
        setOf("mobile", "models", "new", "newsletter", "newsroom", "nonprofit", "notifications") +
        setOf("open-source", "organizations", "orgs", "pages", "partners", "password_reset", "personal") +
        setOf("plans", "platform", "premium-support", "press", "pricing", "projects", "pulls", "readme") +
        setOf("redeem", "repos", "repositories", "resources", "search", "security", "services", "session") +
        setOf("sessions", "settings", "showcases", "signup", "site", "site-policy", "sitemap") +
        setOf("social-impact", "solutions", "spark", "sponsors", "stars", "status", "styleguide") +
        setOf("support", "team", "ten", "terms", "timeline", "topic", "topics", "tos", "training") +
        setOf("trending", "trust-center", "users", "watching", "why-github", "wiki", "windows") +
        setOf("works-with", "writing")

/** 絞る条件の付いた一覧と、アプリに無いタブは、含めない */
private val ProfileUrl =
    Regex(
        """https?://(?:www\.)?github\.com/([\w-]+)/?""" +
            """(?:\?tab=(repositories|projects|packages|stars|followers|following))?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )
private val OrganizationUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(?:orgs|users(?=/[\w-]+/projects))/([\w-]+)/""" +
            """(repositories|people|projects|packages)/?(?:#.*)?""",
        RegexOption.IGNORE_CASE,
    )

/** 項目を選んだ URL も、Project を開く */
private val ProjectUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(orgs|users)/([\w-]+)/projects/(\d+)(?:/views/(\d+))?/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/**
 * container の名前の `/` は、`%2F` と書いてある。
 *
 * `/packages/番号` の URL は、API で読むための名前が分からないため、含めない。
 */
private val PackageUrl =
    Regex(
        """https?://(?:www\.)?github\.com/(orgs|users)/([\w-]+)/packages/([a-z]+)/package/([^/?#]+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )

/** リポジトリの画面から開く、同じ Package の URL。[PackageUrl] と同じ順に読めるように、初めの組は空にする */
private val RepositoryPackageUrl =
    Regex(
        """https?://(?:www\.)?github\.com()/([\w-]+)/[\w.-]+/pkgs/([a-z]+)/([^/?#]+)/?(?:[?#].*)?""",
        RegexOption.IGNORE_CASE,
    )
