package dev.clomie.octavo.feature.release

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FactRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.KnownTitle
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.RepositoryName
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ScreenTitle
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TopBar
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.FindMoverSpace
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownSearch
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.markdown.SearchedList
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.reaction.ReactionRow
import dev.clomie.octavo.core.release.Release
import dev.clomie.octavo.core.release.ReleaseChanges
import dev.clomie.octavo.core.release.ReleaseFileRow
import dev.clomie.octavo.core.release.ReleaseMark
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ReleaseRoute(
    viewModel: ReleaseViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    onOpenChanges: (previous: String) -> Unit,
    /** 番号の Release を書き換える */
    onEdit: (Long) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    ReleaseScreen(
        state,
        viewModel::perform,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onBack,
        onOpenRepository,
        onOpenCommit,
        onOpenChanges,
        onEdit,
        onOpenInBrowser,
        onShare,
        actions,
        modifier,
    )
}

/** 1 つの Release。変更点と、端末に保存できるファイルを見せる */
@Composable
fun ReleaseScreen(
    state: ReleaseUiState,
    onPerform: (ReleaseAction) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    onOpenChanges: (previous: String) -> Unit,
    onEdit: (Long) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val release = state.release
    val list = rememberLazyListState()
    val body = release?.body.orEmpty()
    val search =
        rememberMarkdownSearch(
            listOf(FindableItem(BODY, listOf(body))),
            "Find in release notes",
            actions,
            SearchedList(list) { BODY_INDEX },
        )
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Bar(state, search, onBack, onOpenRepository, onEdit, onShare)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(
            state.progress.isLoading && !state.showsOnlyTitle,
            onRefresh,
            Modifier.weight(1f),
        ) {
            if (release == null) {
                KnownTitle(state.title, state.progress.isLoading)
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    list,
                    contentPadding = PaddingValues(bottom = if (search.isOpen) FindMoverSpace else 0.dp),
                ) {
                    item(key = "heading") {
                        Heading(
                            release,
                            state.changes,
                            showsFacts = !state.awaitsRows,
                            onOpenCommit,
                            onOpenChanges,
                            onOpenInBrowser,
                            now,
                        )
                    }
                    if (state.awaitsRows) {
                        item(key = "loading") { LoadingRow() }
                        return@LazyColumn
                    }
                    notes(release, search, onPerform)
                    files(release, state.downloads, onPerform)
                }
            }
            if (search.isOpen) FindMover(search.control)
        }
    }
}

/** 変更点とリアクション */
private fun LazyListScope.notes(
    release: Release,
    search: MarkdownSearch,
    onPerform: (ReleaseAction) -> Unit,
) {
    item(key = BODY) {
        Column(Modifier.padding(start = ScreenEdge, top = 10.dp, end = ScreenEdge, bottom = 10.dp)) {
            if (release.body.isNotEmpty()) {
                MarkdownView(release.body, search.actions, Modifier.padding(bottom = 12.dp))
            }
            ReactionRow(
                release.reactions,
                onSet = { kind, isOn -> onPerform(ReleaseAction.SetReaction(kind, isOn)) },
            )
        }
    }
}

/** 添付したファイルと、ソースコードの書庫 */
private fun LazyListScope.files(
    release: Release,
    downloads: Map<String, DownloadState>,
    onPerform: (ReleaseAction) -> Unit,
) {
    val files = release.files + release.sources
    item(key = "files") { ListHeading("Files", files.size) }
    items(files, key = { it.file.key }) { file ->
        ReleaseFileRow(
            file,
            downloads[file.file.key],
            onDownload = { onPerform(ReleaseAction.Download(file.file)) },
            onCancel = { onPerform(ReleaseAction.CancelDownload(file.file)) },
            Modifier.padding(horizontal = ScreenEdge),
            isTall = true,
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
}

/** 場所と、Release の全体でできる操作。変更点の中を探している間は、検索欄に替える */
@Composable
private fun Bar(
    state: ReleaseUiState,
    search: MarkdownSearch,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onEdit: (Long) -> Unit,
    onShare: (SharedLink) -> Unit,
) {
    if (search.isOpen) {
        FindBar(search.control)
        return
    }
    TopBar(
        onBack,
        buttons = {
            if (state.release?.body?.isNotEmpty() == true) FindButton(search.control)
            state.release?.takeIf { it.canEdit }?.let { release ->
                GlyphButton(Glyph.Edit, "Edit release", onClick = { onEdit(release.id) }, glyphSize = 16.dp)
            }
            ShareButton(SharedLink(state.ref.url, "${state.ref.repository.name} ${state.ref.tag}"), onShare)
        },
    ) { RepositoryName(state.ref.repository, onOpenRepository) }
}

/** 題名・種類・作った人と、タグのコミット・前の版からの変更 */
@Composable
private fun Heading(
    release: Release,
    changes: ReleaseChanges?,
    /** false なら、並べる行がそろっていないため、題名と作った人だけを見せる */
    showsFacts: Boolean,
    onOpenCommit: (sha: String) -> Unit,
    onOpenChanges: (previous: String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    now: Instant,
) {
    val colors = OctavoTheme.colors
    Column {
        Column(Modifier.padding(horizontal = ScreenEdge)) {
            ScreenTitle(release.title)
            IdentityLine(release.author, release.publishedAt, now) { ReleaseMark(release.kind, isFilled = true) }
        }
        if (!showsFacts) return@Column
        FactPanel {
            FactRow(
                Glyph.Tag,
                colors.subtle,
                release.ref.tag,
                release.sha?.shortCommit().orEmpty(),
                onClick = {
                    val sha = release.sha
                    if (sha == null) onOpenInBrowser(release.ref.url) else onOpenCommit(sha)
                },
            )
            if (changes != null) {
                FactRow(
                    Glyph.Commit,
                    colors.subtle,
                    "Changes since ${changes.previous}",
                    "${changes.commits}",
                    onClick = { onOpenChanges(changes.previous) },
                )
            }
        }
    }
}

/** 変更点の項目の key と、一覧の中での番号 */
private const val BODY = "body"
private const val BODY_INDEX = 1
