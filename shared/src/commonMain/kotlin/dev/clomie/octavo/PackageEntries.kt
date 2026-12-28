package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.feature.packages.PackageRoute
import dev.clomie.octavo.feature.packages.PackageViewModel
import dev.clomie.octavo.feature.packages.PackagesRoute
import dev.clomie.octavo.feature.packages.PackagesViewModel

/** 利用者と organization の画面の、Packages のタブ */
@Composable
internal fun PackagesEntry(
    owner: String,
    isOrganization: Boolean,
    container: AppContainer,
    navigator: Navigator,
) = PackagesRoute(
    viewModel { PackagesViewModel(owner, isOrganization, container.packagesApi) },
    onOpen = { navigator.open(Route.Package(it)) },
)

@Composable
internal fun PackageEntry(
    route: Route.Package,
    container: AppContainer,
    navigator: Navigator,
) = PackageRoute(
    viewModel { PackageViewModel(route.ref, container.packagesApi) },
    onBack = navigator::back,
    onOpenRepository = { navigator.open(Route.Repository(it)) },
    onCopy = container.platform::copyText,
    onShare = container.platform::share,
)
