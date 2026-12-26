package dev.clomie.octavo.core.github

import io.ktor.http.decodeURLPart

/** アプリに渡された URL の開き先 */
sealed interface GitHubLink {
    data class Pull(
        val ref: PullRequestRef,
    ) : GitHubLink

    /** PR の概要から開く、同じ PR の画面 */
    sealed interface InPull : GitHubLink

    /** PR の変更の全体。いくつかのコミットをまとめた差分は、対応する画面が無い */
    data class Diff(
        val ref: PullRequestRef,
    ) : InPull

    /** PR の CI の結果 */
    data class Checks(
        val ref: PullRequestRef,
    ) : InPull

    /** PR のコミットの一覧 */
    data class Commits(
        val ref: PullRequestRef,
    ) : InPull

    /** PR の 1 つのコミットの差分 */
    data class Commit(
        val ref: PullRequestRef,
        val sha: String,
    ) : InPull

    data class Issue(
        val ref: IssueRef,
    ) : GitHubLink

    /** リポジトリの中の一覧 */
    data class Listing(
        val repository: RepositoryRef,
        val kind: Kind,
    ) : GitHubLink {
        enum class Kind(
            /** URL の中の名前 */
            internal val path: String,
        ) {
            Issues("issues"),
            Pulls("pulls"),
            Actions("actions"),
            Releases("releases"),
        }
    }

    /** リポジトリの中のファイル */
    data class File(
        val place: CodePlace,
        /** URL が指す行 */
        val lines: LineRange? = null,
    ) : GitHubLink

    /** リポジトリか、その中のフォルダー */
    data class Folder(
        val place: CodePlace,
    ) : GitHubLink

    data class Release(
        val ref: ReleaseRef,
    ) : GitHubLink

    /** GitHub Actions の 1 回の実行 */
    data class Run(
        val ref: RunRef,
        /** URL が指す回。null なら最後の回 */
        val attempt: Int? = null,
    ) : GitHubLink

    /** 実行の中の 1 つのジョブ */
    data class Job(
        val ref: JobRef,
    ) : GitHubLink

    /** 利用者か organization のページ。URL だけでは、どちらか分からない */
    data class Profile(
        val login: String,
        val page: Page = Page.Overview,
    ) : GitHubLink {
        enum class Page(
            /** URL の中の名前 */
            internal val path: String,
        ) {
            Overview(""),
            Repositories("repositories"),
            Stars("stars"),
        }
    }

    /** フォロワーなど、利用者か organization につながる人の一覧 */
    data class People(
        val login: String,
        val group: PeopleGroup,
    ) : GitHubLink

    /** アプリに対応する画面が無い URL */
    data class Unsupported(
        val url: String,
    ) : GitHubLink

    companion object {
        /** [url] の開き先を返す */
        fun of(url: String): GitHubLink = parse(url) ?: Unsupported(url)

        /**
         * [text] が含む URL の開き先を返す。URL が無ければ null を返す。
         *
         * 共有メニューから渡される文は、URL の前後に題名などを含むことがある。
         */
        fun find(text: String): GitHubLink? {
            val urls = Url.findAll(text).map { it.value.trimEnd { char -> char in PUNCTUATION } }.toList()
            return urls.firstNotNullOfOrNull(::parse) ?: urls.firstOrNull()?.let(::Unsupported)
        }

        private fun parse(url: String): GitHubLink? =
            parsePull(url) ?: parseIssue(url) ?: parseRun(url) ?: parseListing(url) ?: parseRelease(url)
                ?: parseCode(url) ?: parseProfile(url)

        private fun parsePull(url: String): GitHubLink? {
            val (owner, repo, number, page) = PullUrl.matchEntire(url)?.destructured ?: return null
            // Int に収まらない番号の PR と Issue は無い
            val ref = PullRequestRef(owner, repo, number.toIntOrNull() ?: return null)
            return when (page) {
                "" -> Pull(ref)
                "/checks" -> Checks(ref)
                "/commits" -> Commits(ref)
                "/files", "/changes" -> Diff(ref)
                else -> Commit(ref, page.removePrefix("/commits/"))
            }
        }

        private fun parseIssue(url: String): GitHubLink? {
            val (owner, repo, number) = IssueUrl.matchEntire(url)?.destructured ?: return null
            return Issue(IssueRef(owner, repo, number.toIntOrNull() ?: return null))
        }

        private fun parseRun(url: String): GitHubLink? {
            val (owner, repo, id, attempt, job) = RunUrl.matchEntire(url)?.destructured ?: return null
            val run = RunRef(RepositoryRef(owner, repo), id.toLongOrNull() ?: return null)
            if (job.isNotEmpty()) return Job(JobRef(run, job.toLongOrNull() ?: return null))
            return Run(run, attempt.toIntOrNull())
        }

        private fun parseListing(url: String): GitHubLink? {
            val (owner, repo, path) = ListingUrl.matchEntire(url)?.destructured ?: return null
            val kind = Listing.Kind.entries.first { it.path == path.lowercase() }
            return Listing(RepositoryRef(owner, repo), kind)
        }

        private fun parseRelease(url: String): GitHubLink? {
            val (owner, repo, tag) = ReleaseUrl.matchEntire(url)?.destructured ?: return null
            return Release(ReleaseRef(RepositoryRef(owner, repo), tag.decodeURLPart()))
        }

        /**
         * ファイルとフォルダーの URL は、ブランチの名前とパスの境目が分からない。
         * ここでは最初の `/` で分け、読むときに確かめる。
         */
        private fun parseCode(url: String): GitHubLink? {
            RepositoryUrl.matchEntire(url)?.let { match ->
                val (owner, repo) = match.destructured
                if (owner.lowercase() in ReservedNames) return null
                return Folder(CodePlace(RepositoryRef(owner, repo.removeSuffix(".git"))))
            }
            val (owner, repo, kind, rest, fragment) = CodeUrl.matchEntire(url)?.destructured ?: return null
            val decoded = rest.decodeURLPart()
            val place =
                CodePlace(
                    RepositoryRef(owner, repo),
                    revision = decoded.substringBefore('/').takeIf { it != "HEAD" },
                    path = decoded.substringAfter('/', ""),
                )
            return if (kind.lowercase() == "tree") Folder(place) else File(place, linesOf(fragment))
        }

        private fun parseProfile(url: String): GitHubLink? {
            val match = OrganizationUrl.matchEntire(url) ?: ProfileUrl.matchEntire(url) ?: return null
            val (login, path) = match.destructured
            if (login.lowercase() in ReservedNames) return null
            val group = PeopleGroup.entries.firstOrNull { it.path == path.lowercase() }
            if (group != null) return People(login, group)
            return Profile(login, Profile.Page.entries.first { it.path == path.lowercase() })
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

        /** URL のすぐ後ろに書いた、文の区切り */
        private const val PUNCTUATION = ".,;:!?"

        private val Url = Regex("""https?://[^\s<>"'`)\]、。」]+""")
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
    }
}
