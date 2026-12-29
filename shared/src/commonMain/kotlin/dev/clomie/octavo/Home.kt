package dev.clomie.octavo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.SectionBar
import dev.clomie.octavo.core.design.SectionItem
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.inbox.InboxRoute
import dev.clomie.octavo.feature.inbox.InboxViewModel
import dev.clomie.octavo.feature.issues.HomeDraft
import dev.clomie.octavo.feature.issues.IssuesRoute
import dev.clomie.octavo.feature.issues.IssuesViewModel
import dev.clomie.octavo.feature.issues.NewIssueViewModel
import dev.clomie.octavo.feature.pulls.PullsRoute
import dev.clomie.octavo.feature.pulls.PullsViewModel
import dev.clomie.octavo.feature.repositories.RepositoriesRoute
import dev.clomie.octavo.feature.repositories.RepositoriesViewModel
import dev.clomie.octavo.feature.search.SearchKind
import kotlinx.coroutines.flow.map

private enum class HomeSection(
    /** 検索を開いたときに、初めに見せる種類 */
    val searched: SearchKind,
) {
    Inbox(SearchKind.Pulls),
    Pulls(SearchKind.Pulls),
    Issues(SearchKind.Issues),
    Repositories(SearchKind.Repositories),
    Profile(SearchKind.People),
}

private fun sections(hasUnread: Boolean) =
    listOf(
        SectionItem(HomeSection.Inbox, "Notifications", Glyph.Inbox, hasNews = hasUnread),
        SectionItem(HomeSection.Pulls, "Pull requests", Glyph.Open),
        SectionItem(HomeSection.Issues, "Issues", Glyph.Issue),
        SectionItem(HomeSection.Repositories, "Repositories", Glyph.Repository),
        SectionItem(HomeSection.Profile, "Profile", Glyph.Person),
    )

/** 最初の画面。通知・PR・Issue・リポジトリの一覧と、[ownProfile] で描く自分のページを、下のタブで切り替える */
@Composable
internal fun Home(
    container: AppContainer,
    onOpen: (ItemRef) -> Unit,
    onOpenRepository: (RepositoryRef) -> Unit,
    onSearch: (SearchKind) -> Unit,
    onOpenSettings: () -> Unit,
    ownProfile: @Composable (HomeActions, Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    var section by rememberSaveable { mutableStateOf(HomeSection.Inbox) }
    var isWritingIssue by rememberSaveable { mutableStateOf(false) }
    val home = HomeActions(onSearch = { onSearch(section.searched) }, onOpenSettings)
    val inbox = inboxViewModel(container)
    val hasUnread by remember(inbox) { inbox.state.map { it.hasUnread } }.collectAsStateWithLifecycle(false)
    val isInboxRead by remember(inbox) { inbox.state.map { it.inbox != null } }.collectAsStateWithLifecycle(false)
    if (isInboxRead) PreloadLists(container)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { inbox.refresh(byUser = false) }
    // 切り替えて戻ったときに、上のタブと、見ていた位置を保つ
    val holder = rememberSaveableStateHolder()
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            holder.SaveableStateProvider(section.name) {
                when (section) {
                    HomeSection.Inbox -> {
                        InboxRoute(inboxViewModel(container), home)
                    }

                    HomeSection.Pulls -> {
                        PullsSection(container, onOpen, home)
                    }

                    HomeSection.Issues -> {
                        IssuesSection(container, isWritingIssue, { isWritingIssue = it }, onOpen, home)
                    }

                    HomeSection.Repositories -> {
                        RepositoriesRoute(repositoriesViewModel(container), onOpenRepository, home)
                    }

                    HomeSection.Profile -> {
                        ownProfile(
                            home,
                            Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                            ),
                        )
                    }
                }
            }
        }
        // 書いている間は、入力欄を画面の下の端に置く
        if (!isWritingIssue) SectionBar(sections(hasUnread), section, onSelect = { section = it })
    }
}

@Composable
private fun PullsSection(
    container: AppContainer,
    onOpen: (ItemRef) -> Unit,
    home: HomeActions,
) = PullsRoute(pullsViewModel(container), onOpen, home)

@Composable
private fun IssuesSection(
    container: AppContainer,
    isWriting: Boolean,
    onWrite: (Boolean) -> Unit,
    onOpen: (ItemRef) -> Unit,
    home: HomeActions,
) = IssuesRoute(
    issuesViewModel(container),
    viewModel { NewIssueViewModel(container.newIssueApi, container.peopleApi, HomeDraft(container.issueDraft)) },
    isWriting,
    onWrite,
    onOpen,
    home,
)

/** ほかのタブを初めて開いたときに待たせないように、通知を読み終えたら、残りの一覧も読む */
@Composable
private fun PreloadLists(container: AppContainer) {
    val pulls = pullsViewModel(container)
    val issues = issuesViewModel(container)
    val repositories = repositoriesViewModel(container)
    LaunchedEffect(pulls, issues, repositories) {
        pulls.preload()
        issues.preload()
        repositories.preload()
    }
}

@Composable
private fun pullsViewModel(container: AppContainer) =
    viewModel { PullsViewModel(container.pullsApi, container.notes, container.pullFilter, container.ownerApi) }

@Composable
private fun issuesViewModel(container: AppContainer) =
    viewModel { IssuesViewModel(container.issuesApi, container.issueFilter, container.ownerApi) }

@Composable
private fun repositoriesViewModel(container: AppContainer) =
    viewModel { RepositoriesViewModel(container.repositoriesApi, container.pinnedRepositories) }

/** 未読の印を付けるため、ほかの一覧を見ている間も読む。どこから呼んでも、同じものを返す */
@Composable
private fun inboxViewModel(container: AppContainer) =
    viewModel { InboxViewModel(container.inboxApi, container.inboxSwipes) }
