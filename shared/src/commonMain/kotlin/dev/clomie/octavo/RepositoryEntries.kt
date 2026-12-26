package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.feature.job.JobRoute
import dev.clomie.octavo.feature.job.JobViewModel
import dev.clomie.octavo.feature.release.ReleaseRoute
import dev.clomie.octavo.feature.release.ReleaseViewModel
import dev.clomie.octavo.feature.releases.ReleasesRoute
import dev.clomie.octavo.feature.releases.ReleasesViewModel
import dev.clomie.octavo.feature.repository.RepositoryRoute
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.repository.RepositoryViewModel
import dev.clomie.octavo.feature.run.RunRoute
import dev.clomie.octavo.feature.run.RunViewModel
import dev.clomie.octavo.feature.runs.DispatchViewModel
import dev.clomie.octavo.feature.runs.RunsRoute
import dev.clomie.octavo.feature.runs.RunsViewModel

@Composable
internal fun RepositoryEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
) {
    RepositoryRoute(
        viewModel =
            viewModel { RepositoryViewModel(route.ref, container.repositoryApi, container.pinnedRepositories) },
        tab = route.tab,
        onBack = navigator::back,
        onOpenInBrowser = container.platform::openInBrowser,
    ) { tab, head ->
        when (tab) {
            RepositoryTab.Actions -> {
                RunsRoute(
                    viewModel { RunsViewModel(route.ref, container.runsApi, container.actionsApi) },
                    if (head?.canWrite == true) {
                        viewModel { DispatchViewModel(route.ref, container.dispatchApi, container.runsApi) }
                    } else {
                        null
                    },
                    onOpen = { navigator.open(Route.Run(it)) },
                )
            }

            RepositoryTab.Releases -> {
                ReleasesRoute(
                    viewModel {
                        ReleasesViewModel(
                            route.ref,
                            container.releasesApi,
                            container.releaseApi,
                            container.downloader,
                        )
                    },
                    onOpen = { navigator.open(Route.Release(it)) },
                    onOpenInBrowser = container.platform::openInBrowser,
                    onCopy = container.platform::copyText,
                    markdownRenderers = container.markdownRenderers,
                )
            }
        }
    }
}

@Composable
internal fun ReleaseEntry(
    route: Route.Release,
    container: AppContainer,
    navigator: Navigator,
) {
    ReleaseRoute(
        viewModel =
            viewModel {
                ReleaseViewModel(route.ref, container.releaseApi, container.releaseChangesApi, container.downloader)
            },
        onBack = navigator::back,
        onOpenRepository = { navigator.openRepository(route.ref.repository, RepositoryTab.Releases) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

@Composable
internal fun RunEntry(
    route: Route.Run,
    container: AppContainer,
    navigator: Navigator,
) {
    RunRoute(
        viewModel =
            viewModel {
                RunViewModel(
                    route.ref,
                    container.runApi,
                    container.actionsApi,
                    container.downloader,
                    container.checksApi,
                    container.displaySettings,
                    route.attempt,
                )
            },
        onBack = navigator::back,
        onOpen = navigator::open,
        onCopy = container.platform::copyText,
    )
}

@Composable
internal fun JobEntry(
    route: Route.Job,
    container: AppContainer,
    navigator: Navigator,
) {
    JobRoute(
        viewModel =
            viewModel {
                JobViewModel(route.ref, container.jobApi, container.actionsApi, container.displaySettings)
            },
        onBack = navigator::back,
        onOpenRun = navigator::openRunOfJob,
        onOpenInBrowser = container.platform::openInBrowser,
    )
}
