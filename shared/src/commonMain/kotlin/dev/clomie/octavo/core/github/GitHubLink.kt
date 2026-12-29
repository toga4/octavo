package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.actions.RunQuery
import dev.clomie.octavo.core.diff.DiffAnchor

/** アプリに渡された URL の開き先 */
sealed interface GitHubLink {
    data class Pull(
        val ref: PullRequestRef,
        val anchor: ItemAnchor? = null,
    ) : GitHubLink

    /** Issue か PR に添えた artifact */
    data class ItemArtifact(
        val ref: ItemArtifactRef,
    ) : GitHubLink

    /** PR の概要から開く、同じ PR の画面 */
    sealed interface InPull : GitHubLink

    /** PR の変更の全体 */
    data class Diff(
        val ref: PullRequestRef,
        val anchor: DiffAnchor? = null,
    ) : InPull

    /** PR の途中の、2 つのコミットの間の変更。push を知らせるメールが指す */
    data class Push(
        val ref: PullRequestRef,
        val before: String,
        val after: String,
        val anchor: DiffAnchor? = null,
    ) : InPull

    /** PR の CI の結果 */
    data class Checks(
        val ref: PullRequestRef,
    ) : InPull

    /** PR に添えた artifact の一覧 */
    data class Artifacts(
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
        val anchor: DiffAnchor? = null,
    ) : InPull

    /** リポジトリの中の画面 */
    sealed interface InRepository : GitHubLink

    /** リポジトリの概要 */
    data class Repository(
        val repository: RepositoryRef,
        /** URL が指す、README の中の見出し */
        val heading: String? = null,
    ) : InRepository

    /** リポジトリの 1 つのコミット */
    data class RepositoryCommit(
        val repository: RepositoryRef,
        val sha: String,
        val anchor: DiffAnchor? = null,
    ) : InRepository

    /** リポジトリの 1 つのコミットの、CI の結果 */
    data class CommitChecks(
        val repository: RepositoryRef,
        val sha: String,
    ) : InRepository

    /** 2 つの版の比較 */
    data class Comparison(
        val repository: RepositoryRef,
        /** 比べるコミット・ブランチ・タグの名前 */
        val before: String,
        val after: String,
        /** 2 つの版を直接比べる。false なら、2 つが分かれた所から [after] までの変更 */
        val isDirect: Boolean = false,
        val anchor: DiffAnchor? = null,
    ) : InRepository

    /** 新しい PR を書く画面 */
    data class NewPull(
        val repository: RepositoryRef,
        /** 取り込む先のブランチ。null なら、既定のブランチ */
        val base: String? = null,
        /** 取り込んでもらうブランチ。null なら、画面で選ぶ */
        val head: String? = null,
        val title: String? = null,
        val body: String? = null,
    ) : InRepository

    data class Issue(
        val ref: IssueRef,
        val anchor: ItemAnchor? = null,
    ) : GitHubLink

    data class Discussion(
        val ref: DiscussionRef,
        val anchor: ItemAnchor? = null,
    ) : GitHubLink

    /** リポジトリの中の一覧 */
    data class Listing(
        val repository: RepositoryRef,
        val kind: Kind,
    ) : InRepository {
        enum class Kind(
            /** URL の中の名前 */
            internal val path: String,
        ) {
            Issues("issues"),
            Pulls("pulls"),
            Releases("releases"),
            Discussions("discussions"),
            Projects("projects"),
        }
    }

    /** リポジトリの中のファイル */
    data class File(
        val place: CodePlace,
        /** URL が指す行 */
        val lines: LineRange? = null,
        /** 行ごとに、最後に変えたコミットを見せる */
        val isBlame: Boolean = false,
        /** URL が指す、文書の中の見出し */
        val heading: String? = null,
    ) : InRepository

    /** リポジトリの中のフォルダー。根も含む */
    data class Folder(
        val place: CodePlace,
    ) : InRepository

    /** ブランチの一覧 */
    data class Branches(
        val repository: RepositoryRef,
        val view: BranchView = BranchView.All,
    ) : InRepository

    /** ファイルかフォルダーを変えたコミットの一覧 */
    data class History(
        val place: CodePlace,
    ) : InRepository

    data class Release(
        val ref: ReleaseRef,
    ) : InRepository

    /** 新しい Release を書く画面 */
    data class NewRelease(
        val repository: RepositoryRef,
        val tag: String? = null,
        /** 新しいタグを付けるブランチ。null なら、既定のブランチ */
        val target: String? = null,
        val title: String? = null,
        val body: String? = null,
    ) : InRepository

    /** GitHub Actions の実行の一覧 */
    data class Runs(
        val repository: RepositoryRef,
        val query: RunQuery = RunQuery(),
    ) : InRepository

    /** GitHub Actions の 1 回の実行 */
    data class Run(
        val ref: RunRef,
        /** URL が指す回。null なら最後の回 */
        val attempt: Int? = null,
    ) : InRepository

    /** 実行の中の 1 つのジョブ */
    data class Job(
        val ref: JobRef,
    ) : InRepository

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
            Projects("projects"),
            Packages("packages"),
            Stars("stars"),
        }
    }

    /** 利用者か organization の Project */
    data class Project(
        val ref: ProjectRef,
        /** URL が指す view の番号 */
        val view: Int? = null,
    ) : GitHubLink

    /** 利用者か organization の Package */
    data class Package(
        val ref: PackageRef,
    ) : GitHubLink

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
        fun of(url: String): GitHubLink = parseGitHubLink(url) ?: Unsupported(url)

        /**
         * [text] が含む URL の開き先を返す。URL が無ければ null を返す。
         *
         * 共有メニューから渡される文は、URL の前後に題名などを含むことがある。
         */
        fun find(text: String): GitHubLink? {
            val urls = Url.findAll(text).map { it.value.trimEnd { char -> char in PUNCTUATION } }.toList()
            return urls.firstNotNullOfOrNull(::parseGitHubLink) ?: urls.firstOrNull()?.let(::Unsupported)
        }

        /** URL のすぐ後ろに書いた、文の区切り */
        private const val PUNCTUATION = ".,;:!?"

        private val Url = Regex("""https?://[^\s<>"'`)\]、。」]+""")
    }
}
