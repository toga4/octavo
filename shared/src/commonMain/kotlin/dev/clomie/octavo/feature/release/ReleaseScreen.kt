package dev.clomie.octavo.feature.release

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.RepositoryName
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.reaction.ReactionRow
import dev.clomie.octavo.core.release.Release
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
    onOpenInBrowser: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val release = state.release
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
            Box(Modifier.weight(1f)) { RepositoryName(state.ref.repository, onOpenRepository) }
            ShareButton(SharedLink(state.ref.url, "${state.ref.repository.name} ${state.ref.tag}"), onShare)
        }
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            if (release != null) {
                LazyColumn(Modifier.fillMaxSize()) {
                    item(key = "heading") {
                        Heading(release, state.changes, onOpenCommit, onOpenChanges, onOpenInBrowser, now)
                    }
                    item(key = "body") {
                        Column(Modifier.padding(start = ScreenEdge, top = 10.dp, end = ScreenEdge, bottom = 10.dp)) {
                            if (release.body.isNotEmpty()) {
                                MarkdownView(release.body, actions, Modifier.padding(bottom = 12.dp))
                            }
                            ReactionRow(
                                release.reactions,
                                onSet = { kind, isOn -> onPerform(ReleaseAction.SetReaction(kind, isOn)) },
                            )
                        }
                    }
                    val files = release.files + release.sources
                    item(key = "files") { ListHeading("Files", files.size) }
                    items(files, key = { it.file.key }) { file ->
                        ReleaseFileRow(
                            file,
                            state.downloads[file.file.key],
                            onDownload = { onPerform(ReleaseAction.Download(file.file)) },
                            onCancel = { onPerform(ReleaseAction.CancelDownload(file.file)) },
                            Modifier.padding(horizontal = ScreenEdge),
                            isTall = true,
                        )
                        HorizontalDivider(color = OctavoTheme.colors.line)
                    }
                }
            }
        }
    }
}

/** 題名・種類・作った人と、タグのコミット・前の版からの変更 */
@Composable
private fun Heading(
    release: Release,
    changes: ReleaseChanges?,
    onOpenCommit: (sha: String) -> Unit,
    onOpenChanges: (previous: String) -> Unit,
    onOpenInBrowser: (String) -> Unit,
    now: Instant,
) {
    val colors = OctavoTheme.colors
    Column {
        Column(Modifier.padding(horizontal = ScreenEdge)) {
            Text(release.title, style = OctavoTheme.type.title)
            IdentityLine(release.author, release.publishedAt, now) { ReleaseMark(release.kind, isFilled = true) }
        }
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
