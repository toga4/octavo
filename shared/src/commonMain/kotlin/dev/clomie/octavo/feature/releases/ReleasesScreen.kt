package dev.clomie.octavo.feature.releases

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.NextMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.release.Release
import dev.clomie.octavo.core.release.ReleaseFileRow
import dev.clomie.octavo.core.release.ReleaseKind
import dev.clomie.octavo.core.release.ReleaseMark
import dev.clomie.octavo.core.text.countText
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ReleasesRoute(
    viewModel: ReleasesViewModel,
    onOpen: (ReleaseRef) -> Unit,
    /** Release を書き換える。null なら、新しく作る */
    onEdit: (ReleaseItem?) -> Unit,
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
    ReleasesScreen(
        state,
        viewModel::perform,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onOpen,
        onEdit,
        actions,
        modifier,
    )
}

/** リポジトリの Release。最新版の変更点とファイルを一番上に見せ、その下に、ほかの版を新しいものから順に並べる */
@Composable
fun ReleasesScreen(
    state: ReleasesUiState,
    onPerform: (ReleasesAction) -> Unit,
    onRefresh: () -> Unit,
    onOpen: (ReleaseRef) -> Unit,
    onEdit: (ReleaseItem?) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val colors = OctavoTheme.colors
    Column(modifier.fillMaxSize()) {
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (state.canWrite) {
                    item(key = "new") {
                        NewReleaseRow(onClick = { onEdit(null) })
                        HorizontalDivider(color = colors.line)
                    }
                }
                if (state.latest != null) {
                    item(key = "latest") {
                        LatestRelease(state.latest, state, onPerform, onOpen, actions, now)
                        HorizontalDivider(thickness = 3.dp, color = colors.line)
                    }
                }
                if (state.releases != null) {
                    items(state.others, key = ReleaseItem::url) { item ->
                        // 公開していない Release は、読む画面を挟まずに、続きを書く
                        val isDraft = item.kind == ReleaseKind.Draft
                        val onClick = { if (isDraft) onEdit(item) else onOpen(item.ref) }
                        ReleaseRow(item, now, onClick)
                        HorizontalDivider(color = colors.line)
                    }
                    moreRow(state.releases, onReadMore = { onPerform(ReleasesAction.ReadMore) })
                    if (state.releases.items.isEmpty()) {
                        item { EmptyNotice(Glyph.Tag, "No releases") }
                    }
                }
            }
        }
    }
}

/** 新しい Release を書く画面を開く */
@Composable
private fun NewReleaseRow(onClick: () -> Unit) =
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 42.dp)
                .padding(horizontal = ScreenEdge),
    ) {
        GlyphIcon(Glyph.Edit, null, size = 14.dp, tint = OctavoTheme.colors.subtle)
        Text("Draft a new release", style = OctavoTheme.type.label, color = OctavoTheme.colors.subtle)
    }

/** 最新版の変更点とファイル */
@Composable
private fun LatestRelease(
    release: Release,
    state: ReleasesUiState,
    onPerform: (ReleasesAction) -> Unit,
    onOpen: (ReleaseRef) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val colors = OctavoTheme.colors
    Column {
        Column(
            Modifier
                .clickable(onClickLabel = "Open ${release.title}") { onOpen(release.ref) }
                .padding(start = ScreenEdge, top = 10.dp, end = ScreenEdge, bottom = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        release.title,
                        Modifier.weight(1f, fill = false),
                        style = OctavoTheme.type.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ReleaseMark(release.kind)
                }
                TimeText(release.publishedAt, now)
            }
            if (release.body.isNotEmpty()) {
                Cropped(MaxBodyHeight, fade = colors.background) { MarkdownView(release.body, actions) }
            }
        }
        for (file in release.files.take(MAX_FILES)) {
            HorizontalDivider(color = colors.line)
            ReleaseFileRow(
                file,
                state.downloads[file.file.key],
                onDownload = { onPerform(ReleasesAction.Download(file.file)) },
                onCancel = { onPerform(ReleasesAction.CancelDownload(file.file)) },
                Modifier.padding(horizontal = ScreenEdge),
            )
        }
        if (release.files.size > MAX_FILES) {
            HorizontalDivider(color = colors.line)
            MoreFiles(release.files.size - MAX_FILES, onClick = { onOpen(release.ref) })
        }
    }
}

@Composable
private fun MoreFiles(
    count: Int,
    onClick: () -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(9.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 38.dp)
            .padding(horizontal = ScreenEdge),
) {
    val colors = OctavoTheme.colors
    Text(countText(count, "more file"), Modifier.weight(1f), style = OctavoTheme.type.body, color = colors.subtle)
    NextMark()
}

@Composable
private fun ReleaseRow(
    item: ReleaseItem,
    now: Instant,
    onClick: () -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 42.dp)
            .padding(horizontal = ScreenEdge),
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    GlyphIcon(Glyph.Tag, null, size = 14.dp, tint = colors.subtle)
    // 長いタグでも、変更点の文の場所を残す
    Text(
        // 下書きは、タグを選ばなくても残せる
        item.ref.tag.ifEmpty { "Untagged" },
        Modifier.widthIn(max = 160.dp),
        style = type.label,
        maxLines = 1,
        overflow = TextOverflow.MiddleEllipsis,
    )
    Text(
        item.summary,
        Modifier.weight(1f),
        style = type.body.copy(fontSize = 12.5.sp),
        color = colors.subtle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    ReleaseMark(item.kind)
    TimeText(item.publishedAt, now)
}

@Composable
private fun TimeText(
    time: Instant,
    now: Instant,
) = Text(
    time.toShortText(now, LocalDatePattern.current),
    style = OctavoTheme.type.meta,
    color = OctavoTheme.colors.subtle,
    maxLines = 1,
)

private const val MAX_FILES = 5

/** 変更点が長くても、ファイルと前の版が最初の画面に見える高さ */
private val MaxBodyHeight = 300.dp
