package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.feature.diff.CommitPage
import dev.clomie.octavo.feature.diff.CommitRoute
import dev.clomie.octavo.feature.diff.DiffSubject
import dev.clomie.octavo.feature.diff.DiffViewModel
import dev.clomie.octavo.feature.diff.NoteTools

/** PR のコミットの一覧から開く、1 つのコミットの画面 */
@Composable
internal fun CommitEntry(
    route: Route.Commit,
    container: AppContainer,
    navigator: Navigator,
) = CommitEntry(
    DiffSubject.Commit(route.ref.repository, route.sha, route.ref),
    route.target,
    container,
    navigator,
)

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
    val repository = subject.repository
    CommitRoute(
        viewModel = diffViewModel(subject, target, container),
        onBack = navigator::back,
        onOpen = { page ->
            when (page) {
                CommitPage.Repository -> navigator.openOrReturn(Route.Repository(repository))
                is CommitPage.Checks -> navigator.openOrReturn(Route.CommitChecks(repository, page.sha))
                is CommitPage.Pull -> navigator.open(page.ref)
                is CommitPage.Commit -> navigator.open(Route.RepositoryCommit(repository, page.sha))
            }
        },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

/** [target] は、差分を初めて読んだときに移る場所 */
@Composable
internal fun diffViewModel(
    subject: DiffSubject,
    target: DiffPosition?,
    container: AppContainer,
) = viewModel {
    DiffViewModel(
        subject,
        container.diffApi,
        container.displaySettings,
        NoteTools(container.notes, container.checksApi, container.peopleApi),
        initialTarget = target,
    )
}
