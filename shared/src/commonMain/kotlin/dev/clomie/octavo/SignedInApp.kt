package dev.clomie.octavo

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import dev.clomie.octavo.core.design.ScreenNavDisplay
import dev.clomie.octavo.feature.issue.IssueRoute
import dev.clomie.octavo.feature.issue.IssueViewModel
import dev.clomie.octavo.feature.profile.ProfileRoute
import dev.clomie.octavo.feature.profile.ProfileViewModel
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.settings.SettingsRoute
import dev.clomie.octavo.feature.settings.SettingsViewModel

/** ログインした後の画面 */
@Composable
internal fun SignedInApp(container: AppContainer) {
    val backStack = rememberNavBackStack(RouteConfiguration, Route.Home)
    val navigator = remember(backStack, container) { Navigator(backStack, container.platform::openInBrowser) }
    LaunchedEffect(container, navigator) {
        container.links.collect(navigator::open)
    }
    ScreenNavDisplay(
        backStack = backStack,
        onBack = navigator::back,
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
    ) { key ->
        when (val route = key as Route) {
            Route.Home -> HomeEntry(container, navigator)
            is Route.Pull -> PullEntry(route, container, navigator)
            is Route.InPull -> InPullEntry(route, container, navigator)
            is Route.Issue -> IssueEntry(route, container, navigator)
            is Route.Repository -> RepositoryEntry(route, container, navigator)
            is Route.Release -> ReleaseEntry(route, container, navigator)
            is Route.Run -> RunEntry(route, container, navigator)
            is Route.Job -> JobEntry(route, container, navigator)
            is Route.File -> FileEntry(route, container, navigator)
            is Route.Profile -> ProfileEntry(route.login, container, navigator, Modifier.safeDrawingPadding())
            Route.Settings -> SettingsEntry(container, navigator)
        }
    }
}

@Composable
private fun HomeEntry(
    container: AppContainer,
    navigator: Navigator,
) {
    Home(
        container,
        navigator::open,
        onOpenRepository = { navigator.open(Route.Repository(it)) },
        onOpenSettings = { navigator.open(Route.Settings) },
        ownProfile = { ProfileEntry(login = null, container, navigator, it) },
    )
}

/** [login] が null なら、最初の画面に置く、自分のページ */
@Composable
private fun ProfileEntry(
    login: String?,
    container: AppContainer,
    navigator: Navigator,
    modifier: Modifier = Modifier,
) = ProfileRoute(
    viewModel { ProfileViewModel(login, container.profileApi) },
    onBack = if (login == null) null else navigator::back,
    onOpenSettings = if (login == null) ({ navigator.open(Route.Settings) }) else null,
    onOpenRepository = { navigator.open(Route.Repository(it)) },
    onOpenInBrowser = container.platform::openInBrowser,
    onCopy = container.platform::copyText,
    markdownRenderers = container.markdownRenderers,
    modifier = modifier,
)

@Composable
private fun IssueEntry(
    route: Route.Issue,
    container: AppContainer,
    navigator: Navigator,
) {
    IssueRoute(
        viewModel =
            viewModel {
                IssueViewModel(
                    route.ref,
                    container.issueApi,
                    container.assigneeApi,
                    container.labelApi,
                    container.originalApi,
                    container.peopleApi,
                )
            },
        onBack = navigator::back,
        onOpenRepository = { navigator.openRepository(route.ref.repository, RepositoryTab.Issues) },
        onOpen = navigator::open,
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

@Composable
private fun SettingsEntry(
    container: AppContainer,
    navigator: Navigator,
) {
    SettingsRoute(
        viewModel =
            viewModel {
                SettingsViewModel(container.session, container.displaySettings, container.platform::opensGitHubLinks)
            },
        onBack = navigator::back,
        onOpenLinkSettings = container.platform::openLinkSettings,
        onOpenOrganizationAccess = { container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL) },
    )
}
