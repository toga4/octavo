package dev.clomie.octavo.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import dev.clomie.octavo.core.code.PathText
import dev.clomie.octavo.core.code.RefPicker
import dev.clomie.octavo.core.code.Revision
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.commit.CommitRow
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.RepositoryName
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.listing.ShownEffect
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.time.toDayText
import dev.clomie.octavo.core.time.toMinuteText
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun HistoryRoute(
    viewModel: HistoryViewModel,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    /** その時点のファイルかフォルダーを開く */
    onOpenCode: (CodePlace) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    HistoryScreen(
        state,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack,
        onOpenRepository,
        onOpenCommit,
        onOpenCode,
        onShare,
        modifier,
    )
}

/** ファイルかフォルダーを変えたコミットを、日ごとに分けて並べる */
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onPerform: (HistoryAction) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    onOpenCode: (CodePlace) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
    zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
) {
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        HistoryHeader(state, onPerform, onBack, onOpenRepository, onShare)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
            val list = state.list
            val days = remember(list?.items, zone) { list?.items.orEmpty().byDay(zone) }
            val today = now.toLocalDateTime(zone).date
            val rows = rememberLazyListState()
            ShownEffect(rows) { onPerform(HistoryAction.Show(it)) }
            LazyColumn(Modifier.fillMaxSize(), rows) {
                for (day in days) {
                    stickyHeader(key = "day:${day.items.first().id}", contentType = "day") {
                        ListHeading(day.date.toDayText(today), count = null)
                    }
                    items(day.items, key = { it.id }, contentType = { "commit" }) { item ->
                        HistoryRow(
                            item.commit,
                            state.checks[item.id],
                            zone,
                            onOpen = { onOpenCommit(item.commit.sha) },
                            onOpenCode = { onOpenCode(state.place.copy(revision = item.commit.sha)) },
                        )
                    }
                }
                if (list != null) {
                    moreRow(list, onReadMore = { onPerform(HistoryAction.ReadMore) })
                    if (list.items.isEmpty()) item(key = "empty") { EmptyNotice(Glyph.Commit, state.place.emptyNotice) }
                }
            }
        }
    }
}

private val CodePlace.emptyNotice: String get() = if (path.isEmpty()) "No commits yet" else "No commits changed $path"

/** リポジトリと見ている版の下に、ファイルかフォルダーのパスを置く */
@Composable
private fun HistoryHeader(
    state: HistoryUiState,
    onPerform: (HistoryAction) -> Unit,
    onBack: () -> Unit,
    onOpenRepository: () -> Unit,
    onShare: (SharedLink) -> Unit,
) {
    val place = state.place
    Column {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                RepositoryName(place.repository, onOpenRepository, Modifier.weight(1f, fill = false))
                place.revision?.let { name ->
                    RefPicker(
                        Revision(name, state.isTag),
                        state.isDefault,
                        state.refs,
                        onFind = { onPerform(HistoryAction.FindRefs(it)) },
                        onSelect = { onPerform(HistoryAction.SelectRef(it)) },
                        Modifier.weight(1f, fill = false),
                    )
                }
            }
            ShareButton(
                SharedLink(place.historyUrl, "History: ${place.path.ifEmpty { "${place.repository}" }}"),
                onShare,
            )
        }
        if (place.path.isNotEmpty()) {
            PathText(
                place.path,
                OctavoTheme.type.heading,
                Modifier.padding(start = ScreenEdge, end = ScreenEdge, bottom = 9.dp),
            )
        }
    }
}

@Composable
private fun HistoryRow(
    commit: Commit,
    checks: CheckSummary?,
    zone: TimeZone,
    onOpen: () -> Unit,
    onOpenCode: () -> Unit,
) = Column {
    CommitRow(
        commit,
        commit.committedAt
            .toLocalDateTime(zone)
            .time
            .toMinuteText(),
        onClick = onOpen,
        checks = checks,
    ) {
        GlyphButton(
            Glyph.Code,
            "Browse files at this commit",
            onOpenCode,
            glyphSize = 17.dp,
            tint = OctavoTheme.colors.subtle,
        )
    }
    HorizontalDivider(color = OctavoTheme.colors.line)
}
