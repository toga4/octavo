package dev.clomie.octavo

import androidx.navigation3.runtime.NavKey
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.profile.ProfileTab
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.run.RunPage

/** 画面を重ねる・戻る操作 */
internal class Navigator(
    private val backStack: MutableList<NavKey>,
    private val onOpenInBrowser: (String) -> Unit,
) {
    fun back() {
        backStack.removeLastOrNull()
    }

    /** 同じ画面を続けて重ねない */
    fun open(route: Route) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }

    fun open(ref: ItemRef) =
        when (ref) {
            is PullRequestRef -> open(Route.Pull(ref))
            is IssueRef -> open(Route.Issue(ref))
        }

    fun open(link: GitHubLink) =
        when (link) {
            is GitHubLink.Pull -> open(Route.Pull(link.ref))
            is GitHubLink.InPull -> openInPull(link.page)
            is GitHubLink.Issue -> open(Route.Issue(link.ref))
            is GitHubLink.InRepository -> open(link)
            is GitHubLink.Profile -> open(Route.Profile(link.login, link.page.tab))
            is GitHubLink.People -> open(Route.People(link.login, link.group))
            is GitHubLink.Unsupported -> onOpenInBrowser(link.url)
        }

    private fun open(link: GitHubLink.InRepository) =
        when (link) {
            is GitHubLink.RepositoryCommit -> open(Route.RepositoryCommit(link.repository, link.sha))
            is GitHubLink.CommitChecks -> openChecks(link.repository, link.sha)
            is GitHubLink.Comparison -> open(link.route)
            is GitHubLink.Listing -> open(Route.Repository(link.repository, link.kind.tab))
            is GitHubLink.File -> open(Route.File(link.place, lines = link.lines, isBlame = link.isBlame))
            is GitHubLink.Folder -> open(link.route)
            is GitHubLink.History -> open(Route.History(link.place))
            is GitHubLink.Release -> open(Route.Release(link.ref))
            is GitHubLink.Run -> open(Route.Run(link.ref, link.attempt))
            is GitHubLink.Job -> openJob(link.ref)
        }

    fun open(page: RunPage) =
        when (page) {
            is RunPage.JobLog -> open(Route.Job(page.ref))
            is RunPage.Pull -> open(page.ref)
            is RunPage.Commit -> open(Route.RepositoryCommit(page.repository, page.sha))
            is RunPage.Diff -> openInPull(Route.Diff(page.pull, page.position))
            is RunPage.File -> open(Route.File(page.place, page.place.revision, page.lines))
            is RunPage.Web -> onOpenInBrowser(page.url)
        }

    /** ファイルとして開いた場所がフォルダーだったため、ファイルの画面の代わりに、フォルダーを開く */
    fun replaceWithFolder(place: CodePlace) {
        back()
        open(GitHubLink.Folder(place).route)
    }

    /** コミットの CI の結果を開く。戻ると、そのコミットの差分が出るようにする */
    private fun openChecks(
        repository: RepositoryRef,
        sha: String,
    ) {
        open(Route.RepositoryCommit(repository, sha))
        open(Route.CommitChecks(repository, sha))
    }

    /** ジョブを開く。戻ると、同じ実行の画面が出るようにする */
    private fun openJob(ref: JobRef) {
        open(Route.Run(ref.run))
        open(Route.Job(ref))
    }

    /** [route] を開く。同じリポジトリ・実行・コミットの CI の結果を見せる画面から来ていたら、重ねずに、そこへ戻る */
    fun openOrReturn(route: Route) {
        if (backStack.getOrNull(backStack.lastIndex - 1)?.isSamePageAs(route) == true) back() else open(route)
    }

    /** PR の中の画面を開く。戻ると、同じ PR の概要が出るようにする */
    fun openInPull(page: Route.InPull) {
        val current = backStack.lastOrNull()
        if (current is Route.InPull && current.covers(page)) return
        open(Route.Pull(page.ref))
        open(page)
    }
}

/** 初めに見せるタブや回が違っても、同じものを見せる画面なら同じとみなす */
private fun NavKey.isSamePageAs(route: Route): Boolean =
    when (route) {
        is Route.Repository -> this is Route.Repository && ref == route.ref
        is Route.Run -> this is Route.Run && ref == route.ref
        else -> this == route
    }

private val GitHubLink.Folder.route: Route
    get() {
        val isRoot = place == CodePlace(place.repository)
        return Route.Repository(place.repository, RepositoryTab.Code, place.takeUnless { isRoot })
    }

private val GitHubLink.InPull.page: Route.InPull
    get() =
        when (this) {
            is GitHubLink.Diff -> Route.Diff(ref)
            is GitHubLink.Checks -> Route.Checks(ref)
            is GitHubLink.Commits -> Route.Diff(ref, showsCommits = true)
            is GitHubLink.Commit -> Route.Diff(ref, commit = sha)
        }

private val GitHubLink.Listing.Kind.tab
    get() =
        when (this) {
            GitHubLink.Listing.Kind.Issues -> RepositoryTab.Issues
            GitHubLink.Listing.Kind.Pulls -> RepositoryTab.Pulls
            GitHubLink.Listing.Kind.Actions -> RepositoryTab.Actions
            GitHubLink.Listing.Kind.Releases -> RepositoryTab.Releases
        }

private val GitHubLink.Profile.Page.tab
    get() =
        when (this) {
            GitHubLink.Profile.Page.Overview -> ProfileTab.Overview
            GitHubLink.Profile.Page.Repositories -> ProfileTab.Repositories
            GitHubLink.Profile.Page.Stars -> ProfileTab.Stars
        }

private val GitHubLink.Comparison.route get() = Route.Comparison(repository, before, after, isDirect)
