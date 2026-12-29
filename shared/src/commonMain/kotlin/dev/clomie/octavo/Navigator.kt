package dev.clomie.octavo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavKey
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.GitHubLink
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.feature.profile.ProfileTab
import dev.clomie.octavo.feature.pull.PullTab
import dev.clomie.octavo.feature.pull.PullView
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.run.RunPage

/** 画面を重ねる・戻る操作 */
internal class Navigator(
    private val backStack: MutableList<NavKey>,
    private val onOpenInBrowser: (String) -> Unit,
) {
    /** いちばん上にある PR の画面で、次に見せるタブ。見せたら [viewShown] を呼ぶ */
    var requestedView by mutableStateOf<PullView?>(null)
        private set

    fun viewShown() {
        requestedView = null
    }

    /** いちばん上にある Issue か Discussion の画面で、次に見せるもの。見せたら [anchorShown] を呼ぶ */
    var requestedAnchor by mutableStateOf<ItemAnchor?>(null)
        private set

    fun anchorShown() {
        requestedAnchor = null
    }

    fun back() {
        backStack.removeLastOrNull()
    }

    /** 同じ画面を続けて重ねない。見ている PR・Issue・Discussion の別の場所なら、その画面の中で見せる */
    fun open(route: Route) {
        val isShown = backStack.lastOrNull()?.isSamePageAs(route) == true
        when (route) {
            is Route.Pull -> if (isShown) requestedView = route.view else backStack.add(route)
            is Route.Issue -> if (isShown) requestedAnchor = route.anchor else backStack.add(route)
            is Route.Discussion -> if (isShown) requestedAnchor = route.anchor else backStack.add(route)
            is Route.Search -> if (!isShown) backStack.add(route.copy(depth = backStack.count { it is Route.Search }))
            else -> if (backStack.lastOrNull() != route) backStack.add(route)
        }
    }

    fun open(ref: ItemRef) = open(ref.route)

    fun open(link: GitHubLink) {
        val routes = link.routes
        when {
            link is GitHubLink.Unsupported -> {
                onOpenInBrowser(link.url)
            }

            // 指すものから離れた後で、同じリンクをもう一度押すことがある
            backStack.lastOrNull() != routes.last() || link.pointsInside -> {
                // 戻ったときに出す画面をもう見ているなら、見ていたタブのまま、その上に重ねる
                routes.dropLast(1).filterNot { backStack.lastOrNull()?.isSamePageAs(it) == true }.forEach(::open)
                open(routes.last())
            }
        }
    }

    fun open(page: RunPage) =
        when (page) {
            is RunPage.JobLog -> open(Route.Job(page.ref))
            is RunPage.Pull -> open(page.ref)
            is RunPage.Commit -> open(Route.RepositoryCommit(page.repository, page.sha))
            is RunPage.Diff -> open(Route.Pull(page.pull, DiffPlace(page.position)))
            is RunPage.File -> open(Route.File(page.place, page.place.revision, page.lines))
            is RunPage.Web -> onOpenInBrowser(page.url)
        }

    /** 見ていたものが無くなったため、前の画面に戻る。[destination] があれば、代わりに開く */
    fun leave(destination: ItemRef?) {
        back()
        if (destination != null) open(destination)
    }

    /** ファイルとして開いた場所がフォルダーだったため、ファイルの画面の代わりに、フォルダーを開く */
    fun replaceWithFolder(place: CodePlace) {
        back()
        open(GitHubLink.Folder(place).route)
    }

    /** [route] を開く。同じリポジトリ・実行・コミットの CI の結果を見せる画面から来ていたら、重ねずに、そこへ戻る */
    fun openOrReturn(route: Route) {
        if (backStack.getOrNull(backStack.lastIndex - 1)?.isSamePageAs(route) == true) back() else open(route)
    }
}

/** 初めに見せるタブ・回・文と、重なっている数が違っても、同じものを見せる画面なら同じとみなす */
private fun NavKey.isSamePageAs(route: Route): Boolean =
    when (route) {
        is Route.Repository -> this is Route.Repository && ref == route.ref
        is Route.Run -> this is Route.Run && ref == route.ref
        is Route.Pull -> this is Route.Pull && ref.isSameAs(route.ref)
        is Route.Issue -> this is Route.Issue && ref.isSameAs(route.ref)
        is Route.Discussion -> this is Route.Discussion && ref.isSameAs(route.ref)
        is Route.Search -> this is Route.Search && copy(depth = route.depth) == route
        else -> this == route
    }

/** 画面の中の、タブ・文・出来事・差分の行を指している */
private val GitHubLink.pointsInside: Boolean
    get() =
        when (this) {
            is GitHubLink.Pull -> anchor != null

            // PR の画面に重ねる別の画面ではなく、PR の画面のタブを開くもの
            is GitHubLink.InPull -> routes.last() is Route.Pull

            is GitHubLink.Issue -> anchor != null

            is GitHubLink.Discussion -> anchor != null

            else -> false
        }

/** リンクから開く画面。2 つ以上なら順に重ね、戻ると前の画面が出るようにする。アプリに対応する画面が無ければ空になる */
private val GitHubLink.routes: List<Route>
    get() =
        when (this) {
            is GitHubLink.Pull -> listOf(Route.Pull(ref, view))
            is GitHubLink.InPull -> routes
            is GitHubLink.Issue -> listOf(Route.Issue(ref, anchor))
            is GitHubLink.ItemArtifact -> listOf(ref.item.route, Route.ItemArtifact(ref))
            is GitHubLink.Discussion -> listOf(Route.Discussion(ref, anchor))
            is GitHubLink.InRepository -> routes
            is GitHubLink.Profile -> listOf(Route.Profile(login, page.tab))
            is GitHubLink.Project -> listOf(Route.Project(ref, view))
            is GitHubLink.Package -> listOf(Route.Package(ref))
            is GitHubLink.People -> listOf(Route.People(login, group))
            is GitHubLink.Unsupported -> emptyList()
        }

private val ItemRef.route: Route
    get() =
        when (this) {
            is PullRequestRef -> Route.Pull(this)
            is IssueRef -> Route.Issue(this)
            is DiscussionRef -> Route.Discussion(this)
        }

/** 文と出来事は、アクティビティのタブに並んでいる */
private val GitHubLink.Pull.view: PullView
    get() = if (anchor == null) PullView() else PullView(PullTab.Activity, anchor = anchor)

private val GitHubLink.InPull.routes: List<Route>
    get() =
        when (this) {
            is GitHubLink.Diff -> {
                listOf(
                    Route.Pull(ref, PullView(PullTab.Diff, anchor?.let { DiffPlace(anchor = it) })),
                )
            }

            is GitHubLink.Checks -> {
                listOf(Route.Pull(ref), Route.Checks(ref))
            }

            // artifact は、概要に並んでいる
            is GitHubLink.Artifacts -> {
                listOf(Route.Pull(ref, PullView(PullTab.Overview)))
            }

            is GitHubLink.Commits -> {
                listOf(Route.Pull(ref, DiffPlace(showsCommits = true)))
            }

            is GitHubLink.Commit -> {
                listOf(Route.Pull(ref, DiffPlace(commit = sha, anchor = anchor)))
            }

            is GitHubLink.Push -> {
                listOf(Route.Pull(ref), comparison)
            }
        }

/** force push の前と後のように、2 つのコミットを直接比べる */
private val GitHubLink.Push.comparison: Route
    get() = Route.Comparison(ref.repository, before, after, isDirect = true, ref, anchor)

private val GitHubLink.InRepository.routes: List<Route>
    get() =
        when (this) {
            is GitHubLink.Repository -> {
                listOf(Route.Repository(repository, heading = heading))
            }

            is GitHubLink.RepositoryCommit -> {
                listOf(Route.RepositoryCommit(repository, sha, anchor = anchor))
            }

            is GitHubLink.CommitChecks -> {
                listOf(
                    Route.RepositoryCommit(repository, sha),
                    Route.CommitChecks(repository, sha),
                )
            }

            is GitHubLink.Comparison -> {
                listOf(Route.Comparison(repository, before, after, isDirect, anchor = anchor))
            }

            is GitHubLink.NewPull -> {
                listOf(Route.NewPull(repository, base, head, title, body))
            }

            is GitHubLink.Listing -> {
                listOf(Route.Repository(repository, tab = kind.tab))
            }

            is GitHubLink.File -> {
                listOf(Route.File(place, lines = lines, isBlame = isBlame, heading = heading))
            }

            is GitHubLink.Folder -> {
                listOf(route)
            }

            is GitHubLink.Branches -> {
                listOf(Route.Branches(repository, view))
            }

            is GitHubLink.History -> {
                listOf(Route.History(place))
            }

            is GitHubLink.Release -> {
                listOf(Route.Release(ref))
            }

            is GitHubLink.NewRelease -> {
                listOf(Route.ReleaseEditor(repository, tag = tag, target = target, title = title, body = body))
            }

            is GitHubLink.Runs -> {
                listOf(Route.Repository(repository, tab = RepositoryTab.Actions, runs = query))
            }

            is GitHubLink.Run -> {
                listOf(Route.Run(ref, attempt))
            }

            is GitHubLink.Job -> {
                listOf(Route.Run(ref.run), Route.Job(ref))
            }
        }

private val GitHubLink.Folder.route: Route
    get() {
        val isRoot = place == CodePlace(place.repository)
        return Route.Repository(place.repository, place.takeUnless { isRoot }, RepositoryTab.Code)
    }

private val GitHubLink.Listing.Kind.tab
    get() =
        when (this) {
            GitHubLink.Listing.Kind.Issues -> RepositoryTab.Issues
            GitHubLink.Listing.Kind.Pulls -> RepositoryTab.Pulls
            GitHubLink.Listing.Kind.Releases -> RepositoryTab.Releases
            GitHubLink.Listing.Kind.Discussions -> RepositoryTab.Discussions
            GitHubLink.Listing.Kind.Projects -> RepositoryTab.Projects
        }

private val GitHubLink.Profile.Page.tab
    get() =
        when (this) {
            GitHubLink.Profile.Page.Overview -> ProfileTab.Overview
            GitHubLink.Profile.Page.Repositories -> ProfileTab.Repositories
            GitHubLink.Profile.Page.Projects -> ProfileTab.Projects
            GitHubLink.Profile.Page.Packages -> ProfileTab.Packages
            GitHubLink.Profile.Page.Stars -> ProfileTab.Stars
        }
