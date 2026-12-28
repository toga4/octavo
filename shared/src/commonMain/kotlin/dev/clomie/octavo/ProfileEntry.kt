package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.people.PeopleRoute
import dev.clomie.octavo.feature.people.PeopleViewModel
import dev.clomie.octavo.feature.profile.ActivityViewModel
import dev.clomie.octavo.feature.profile.Profile
import dev.clomie.octavo.feature.profile.ProfileRoute
import dev.clomie.octavo.feature.profile.ProfileTab
import dev.clomie.octavo.feature.profile.ProfileViewModel
import dev.clomie.octavo.feature.projects.ProjectPlace
import dev.clomie.octavo.feature.summaries.SummariesRoute
import dev.clomie.octavo.feature.summaries.SummariesViewModel

/** [route] が null なら、最初の画面に置く、自分のページ */
@Composable
internal fun ProfileEntry(
    route: Route.Profile?,
    container: AppContainer,
    navigator: Navigator,
    modifier: Modifier = Modifier,
    home: HomeActions? = null,
) {
    val openRepository = { ref: RepositoryRef -> navigator.open(Route.Repository(ref)) }
    ProfileRoute(
        viewModel { ProfileViewModel(route?.login, container.profileApi) },
        activityViewModel = { login -> viewModel { ActivityViewModel(login, container.activityApi) } },
        onBack = if (route == null) null else navigator::back,
        home = home,
        onOpenRepository = openRepository,
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
        modifier = modifier,
        tab = route?.tab ?: ProfileTab.Overview,
    ) { tab, profile -> ProfileTabContent(tab, profile, container, navigator) }
}

/** 概要のほかのタブ */
@Composable
private fun ProfileTabContent(
    tab: ProfileTab,
    profile: Profile,
    container: AppContainer,
    navigator: Navigator,
) {
    val login = profile.actor.name
    val onOpenRepository = { ref: RepositoryRef -> navigator.open(Route.Repository(ref)) }
    when (tab) {
        // ProfileScreen が描く
        ProfileTab.Overview -> {}

        ProfileTab.Repositories -> {
            SummariesRoute(
                viewModel(key = "owned") { SummariesViewModel(container.ownedRepositories(login)) },
                owner = login,
                hasPrivate = profile.isViewer || profile.isOrganization,
                onOpen = onOpenRepository,
            )
        }

        ProfileTab.Projects -> {
            ProjectsEntry(ProjectPlace.Owner(login), container, navigator)
        }

        ProfileTab.Packages -> {
            PackagesEntry(login, profile.isOrganization, container, navigator)
        }

        ProfileTab.Stars -> {
            SummariesRoute(
                viewModel(key = "starred") { SummariesViewModel(container.starredRepositories(login)) },
                owner = null,
                hasPrivate = profile.isViewer,
                onOpen = onOpenRepository,
            )
        }
    }
}

@Composable
internal fun PeopleEntry(
    route: Route.People,
    container: AppContainer,
    navigator: Navigator,
) = PeopleRoute(
    route.login,
    route.group,
    viewModel = { group -> viewModel(key = group.name) { PeopleViewModel(route.login, group, container.crowdApi) } },
    onBack = navigator::back,
    onShare = container.platform::share,
)
