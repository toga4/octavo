package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.checks.ChecksSubject
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.feature.checks.ChecksRoute
import dev.clomie.octavo.feature.checks.ChecksViewModel

/** PR の最新のコミットの、CI の結果の画面 */
@Composable
internal fun ChecksEntry(
    route: Route.Checks,
    container: AppContainer,
    navigator: Navigator,
) = ChecksEntry(ChecksSubject.Pull(route.ref), { Route.Pull(route.ref, DiffPlace(it)) }, container, navigator)

/** 1 つのコミットの、CI の結果の画面 */
@Composable
internal fun ChecksEntry(
    route: Route.CommitChecks,
    container: AppContainer,
    navigator: Navigator,
) = ChecksEntry(
    ChecksSubject.Commit(route.repository, route.sha),
    { Route.RepositoryCommit(route.repository, route.sha, it) },
    container,
    navigator,
)

/** [diffAt] は、失敗の原因の場所を見せる差分の画面 */
@Composable
private fun ChecksEntry(
    subject: ChecksSubject,
    diffAt: (DiffPosition) -> Route,
    container: AppContainer,
    navigator: Navigator,
) {
    ChecksRoute(
        viewModel = viewModel { ChecksViewModel(subject, container.checksApi, container.actionsApi, container.notes) },
        onBack = navigator::back,
        onOpenDiff = { navigator.open(diffAt(it)) },
        onOpenJob = { navigator.open(Route.Job(it)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onCopy = container.platform::copyText,
    )
}
