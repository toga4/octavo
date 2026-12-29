package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.clomie.octavo.feature.diff.DiffSubject
import dev.clomie.octavo.feature.release.ReleaseRoute
import dev.clomie.octavo.feature.release.ReleaseViewModel
import dev.clomie.octavo.feature.releaseeditor.ReleaseEditorRoute
import dev.clomie.octavo.feature.releaseeditor.ReleaseEditorViewModel
import dev.clomie.octavo.feature.releaseeditor.ReleaseSubject
import dev.clomie.octavo.feature.releaseeditor.ReleaseText
import dev.clomie.octavo.feature.releases.ReleasesRoute
import dev.clomie.octavo.feature.releases.ReleasesViewModel
import dev.clomie.octavo.feature.repository.RepositoryTab

/** リポジトリの Release の一覧 */
@Composable
internal fun ReleasesTabEntry(
    route: Route.Repository,
    container: AppContainer,
    navigator: Navigator,
) = ReleasesRoute(
    viewModel {
        ReleasesViewModel(route.ref, container.releasesApi, container.releaseApi, container.downloader)
    },
    onOpen = { navigator.open(Route.Release(it)) },
    onEdit = { navigator.open(Route.ReleaseEditor(route.ref, it?.id, it?.ref?.tag)) },
    onCopy = container.platform::copyText,
    markdownRenderers = container.markdownRenderers,
)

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
        onOpenRepository = {
            navigator.openOrReturn(Route.Repository(route.ref.repository, tab = RepositoryTab.Releases))
        },
        onOpenCommit = { navigator.open(Route.RepositoryCommit(route.ref.repository, it)) },
        onOpenChanges = { previous -> navigator.open(Route.Comparison(route.ref.repository, previous, route.ref.tag)) },
        onEdit = { navigator.open(Route.ReleaseEditor(route.ref.repository, it, route.ref.tag)) },
        onOpenInBrowser = container.platform::openInBrowser,
        onShare = container.platform::share,
        onCopy = container.platform::copyText,
        markdownRenderers = container.markdownRenderers,
    )
}

/** Release を書く画面。書く欄を畳むと、前の版からの変更を見せる */
@Composable
internal fun ReleaseEditorEntry(
    route: Route.ReleaseEditor,
    container: AppContainer,
    navigator: Navigator,
) = ReleaseEditorRoute(
    viewModel {
        ReleaseEditorViewModel(
            ReleaseSubject(route.repository, route.id, route.text),
            container.releaseEditorApi,
            container.releaseChangesApi,
            container.peopleApi,
            container.releaseDrafts,
        )
    },
    onClose = navigator::back,
    onSave = { published ->
        navigator.back()
        if (published != null) navigator.open(Route.Release(published))
    },
) { previous, head ->
    CommitEntry(DiffSubject.Comparison(route.repository, previous, head), initialAction = null, container, navigator)
}

/** 前の画面か URL で分かっている内容。何も無ければ null */
private val Route.ReleaseEditor.text: ReleaseText?
    get() =
        ReleaseText(tag.orEmpty(), target, title.takeIf { it != tag }, body.orEmpty()).takeIf { it != ReleaseText() }
