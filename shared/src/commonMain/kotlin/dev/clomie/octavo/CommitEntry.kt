package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.feature.diff.CommitPage
import dev.clomie.octavo.feature.diff.CommitRoute
import dev.clomie.octavo.feature.diff.DiffAction
import dev.clomie.octavo.feature.diff.DiffSubject
import dev.clomie.octavo.feature.diff.DiffViewModel
import dev.clomie.octavo.feature.diff.NoteTools
import dev.clomie.octavo.feature.newpull.NewPullRoute
import dev.clomie.octavo.feature.newpull.NewPullViewModel
import dev.clomie.octavo.feature.newpull.PullDraft
import dev.clomie.octavo.feature.repository.RepositoryTab

/** リポジトリの 1 つのコミットの画面 */
@Composable
internal fun CommitEntry(
    route: Route.RepositoryCommit,
    container: AppContainer,
    navigator: Navigator,
) = CommitEntry(
    DiffSubject.Commit(route.repository, route.sha),
    route.anchor?.let { DiffAction.ShowLinked(it) } ?: route.target?.let { DiffAction.Show(it) },
    container,
    navigator,
)

/** 2 つの版を比べた画面 */
@Composable
internal fun ComparisonEntry(
    route: Route.Comparison,
    container: AppContainer,
    navigator: Navigator,
) = CommitEntry(
    DiffSubject.Comparison(route.repository, route.before, route.after, route.isDirect, route.pull),
    route.anchor?.let { DiffAction.ShowLinked(it) },
    container,
    navigator,
    onCreatePull = { navigator.open(Route.NewPull(route.repository, route.before, route.after)) },
)

@Composable
internal fun CommitEntry(
    subject: DiffSubject,
    initialAction: DiffAction?,
    container: AppContainer,
    navigator: Navigator,
    onCreatePull: (() -> Unit)? = null,
) {
    CommitRoute(
        viewModel = diffViewModel(subject, initialAction, container),
        onBack = navigator::back,
        onOpen = { navigator.open(it, subject.repository) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
        onCreatePull = onCreatePull,
    )
}

/** 新しい PR を書く画面。書く欄を畳むと、これから作る PR の変更を見せる */
@Composable
internal fun NewPullEntry(
    route: Route.NewPull,
    container: AppContainer,
    navigator: Navigator,
) = NewPullRoute(
    viewModel {
        NewPullViewModel(
            PullDraft(route.repository, route.head, route.base, route.title, route.body),
            container.newPullApi,
            container.peopleApi,
            container.pullDrafts,
        )
    },
    onClose = navigator::back,
    onCreate = navigator::leave,
    onOpenPull = navigator::open,
) { base, head ->
    CommitEntry(DiffSubject.Comparison(route.repository, base, head), initialAction = null, container, navigator)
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
    is CommitPage.References -> open(page.toRoute(repository))
}

private fun CommitPage.References.toRoute(repository: RepositoryRef) =
    Route.File(
        CodePlace(repository, commit, name.path),
        commit,
        line = name.number,
        name = name.name,
        showsUsages = true,
    )

/** 対象ごとの差分。[initialAction] は、差分を初めて読んだ後にする操作 */
@Composable
internal fun diffViewModel(
    subject: DiffSubject,
    initialAction: DiffAction?,
    container: AppContainer,
) = viewModel(key = "$subject") {
    DiffViewModel(
        subject,
        container.diffApi,
        container.displaySettings,
        NoteTools(container.notes, container.checksApi, container.peopleApi),
        initialAction = initialAction,
    )
}
