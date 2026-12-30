package dev.clomie.octavo

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.code.LocalCodeSearch
import dev.clomie.octavo.core.code.LocalTextShare
import dev.clomie.octavo.core.design.ScreenNavDisplay
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.ClearsBodySelection
import dev.clomie.octavo.core.timeline.LinkedEventViewModel
import dev.clomie.octavo.core.timeline.ResolveEvent
import dev.clomie.octavo.feature.artifact.ItemArtifactRoute
import dev.clomie.octavo.feature.artifact.ItemArtifactViewModel
import dev.clomie.octavo.feature.issue.IssueRoute
import dev.clomie.octavo.feature.issue.IssueViewModel
import dev.clomie.octavo.feature.licenses.LicensesRoute
import dev.clomie.octavo.feature.licenses.LicensesViewModel
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.search.SearchKind
import dev.clomie.octavo.feature.search.toCodePhrase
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
        val route = key as Route
        CompositionLocalProvider(LocalTextShare provides container.platform::shareText) {
            SearchesSelectedCode(route.repository, navigator) {
                ClearsBodySelection { RouteEntry(route, container, navigator) }
            }
        }
    }
}

@Composable
private fun RouteEntry(
    route: Route,
    container: AppContainer,
    navigator: Navigator,
) = when (route) {
    Route.Home -> HomeEntry(container, navigator)
    is Route.Pull -> PullEntry(route, container, navigator)
    is Route.Former -> PullEntry(route.current, container, navigator)
    is Route.InPull -> InPullEntry(route, container, navigator)
    is Route.Issue -> IssueEntry(route, container, navigator)
    is Route.ItemArtifact -> ItemArtifactEntry(route, container, navigator)
    is Route.Discussion -> DiscussionEntry(route, container, navigator)
    is Route.InRepository -> InRepositoryEntry(route, container, navigator)
    is Route.OfOwner -> OwnerEntry(route, container, navigator)
    is Route.Search -> SearchEntry(route, container, navigator)
    Route.Settings -> SettingsEntry(container, navigator)
    Route.Licenses -> LicensesRoute(viewModel { LicensesViewModel() }, navigator::back)
}

@Composable
private fun OwnerEntry(
    route: Route.OfOwner,
    container: AppContainer,
    navigator: Navigator,
) = when (route) {
    is Route.Profile -> ProfileEntry(route, container, navigator, Modifier.safeDrawingPadding())
    is Route.Project -> ProjectEntry(route, container, navigator)
    is Route.Package -> PackageEntry(route, container, navigator)
    is Route.People -> PeopleEntry(route, container, navigator)
}

/** [content] で選んだコードを、[repository] の中から探せるようにする */
@Composable
private fun SearchesSelectedCode(
    repository: RepositoryRef?,
    navigator: Navigator,
    content: @Composable () -> Unit,
) {
    val onSearch =
        remember(repository, navigator) {
            repository?.let {
                { code: String -> navigator.open(Route.Search(it, SearchKind.Code, code.toCodePhrase())) }
            }
        }
    CompositionLocalProvider(LocalCodeSearch provides onSearch, content)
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
        onSearch = { navigator.open(Route.Search(kind = it)) },
        onOpenSettings = { navigator.open(Route.Settings) },
        ownProfile = { home, modifier -> ProfileEntry(route = null, container, navigator, modifier, home) },
    )
}

@Composable
private fun IssueEntry(
    route: Route.Issue,
    container: AppContainer,
    navigator: Navigator,
) {
    val anchor = rememberAnchorState(route.anchor, navigator.requestedAnchor, navigator::anchorShown)
    anchor.ResolveEvent(viewModel { LinkedEventViewModel(route.ref, container.timelineApi) })
    IssueRoute(
        viewModel =
            viewModel {
                IssueViewModel(
                    route.ref,
                    container.issueApi,
                    container.timelineApi,
                    container.issueChoiceApis,
                    container.displaySettings,
                )
            },
        onBack = navigator::back,
        onOpenRepository = {
            navigator.openOrReturn(Route.Repository(route.ref.repository, tab = RepositoryTab.Issues))
        },
        onOpen = navigator::open,
        onOpenArtifact = { navigator.open(Route.ItemArtifact(it)) },
        onLeave = navigator::leave,
        onOpenLabel = { label ->
            val pressed = Route.PressedLabel(label, route.ref.number)
            navigator.open(Route.Repository(route.ref.repository, tab = RepositoryTab.Issues, pressed = pressed))
        },
        onOpenCode = { navigator.open(it.routeFrom(route.ref)) },
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
        anchor = anchor,
    )
}

@Composable
private fun ItemArtifactEntry(
    route: Route.ItemArtifact,
    container: AppContainer,
    navigator: Navigator,
) = ItemArtifactRoute(
    viewModel = viewModel { ItemArtifactViewModel(route.ref, container.itemArtifactApi) },
    onBack = navigator::back,
    onOpenInBrowser = container.platform::openInBrowser,
    onShare = container.platform::share,
    onCopy = container.platform::copyText,
    markdownRenderers = container.markdownRenderers,
    pageRenderer = container.platform.pageRenderer,
)

@Composable
private fun SettingsEntry(
    container: AppContainer,
    navigator: Navigator,
) {
    SettingsRoute(
        viewModel =
            viewModel {
                SettingsViewModel(
                    container.session,
                    container.displaySettings,
                    container.inboxSwipes,
                    container.platform.version,
                    container.platform::opensGitHubLinks,
                )
            },
        onBack = navigator::back,
        onOpenLinkSettings = container.platform::openLinkSettings,
        onOpenOrganizationAccess = { container.platform.openInBrowser(AppContainer.ORGANIZATION_ACCESS_URL) },
        onOpenLicenses = { navigator.open(Route.Licenses) },
        onOpenRelease = { navigator.open(Route.Release(ReleaseRef(AppContainer.OwnRepository, "v$it"))) },
    )
}
