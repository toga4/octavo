package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.diff.CommitPage
import dev.clomie.octavo.feature.diff.CommitRoute
import dev.clomie.octavo.feature.diff.DiffSubject
import dev.clomie.octavo.feature.diff.DiffViewModel
import dev.clomie.octavo.feature.diff.NoteTools
import dev.clomie.octavo.feature.repository.RepositoryTab

/** リポジトリの 1 つのコミットの画面 */
@Composable
internal fun CommitEntry(
    route: Route.RepositoryCommit,
    container: AppContainer,
    navigator: Navigator,
) = CommitEntry(DiffSubject.Commit(route.repository, route.sha), route.target, container, navigator)

/** 2 つの版を比べた画面 */
@Composable
internal fun ComparisonEntry(
    route: Route.Comparison,
    container: AppContainer,
    navigator: Navigator,
) = CommitEntry(
    DiffSubject.Comparison(route.repository, route.before, route.after, route.isDirect, route.pull),
    target = null,
    container,
    navigator,
)

@Composable
private fun CommitEntry(
    subject: DiffSubject,
    target: DiffPosition?,
    container: AppContainer,
    navigator: Navigator,
) {
    CommitRoute(
        viewModel = diffViewModel(subject, target, container),
        onBack = navigator::back,
        onOpen = { navigator.open(it, subject.repository) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

/** コミットの画面から、[repository] の別の画面を開く */
internal fun Navigator.open(
    page: CommitPage,
    repository: RepositoryRef,
) = when (page) {
    CommitPage.Repository -> openOrReturn(Route.Repository(repository, tab = RepositoryTab.Code))
    is CommitPage.Checks -> openOrReturn(Route.CommitChecks(repository, page.sha))
    is CommitPage.Pull -> open(page.ref)
    is CommitPage.Commit -> open(Route.RepositoryCommit(repository, page.sha))
}

/** 対象ごとの差分。[target] は、差分を初めて読んだときに移る場所 */
@Composable
internal fun diffViewModel(
    subject: DiffSubject,
    target: DiffPosition?,
    container: AppContainer,
) = viewModel(key = "$subject") {
    DiffViewModel(
        subject,
        container.diffApi,
        container.displaySettings,
        NoteTools(container.notes, container.checksApi, container.peopleApi),
        initialTarget = target,
    )
}
