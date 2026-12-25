package dev.clomie.octavo.feature.recheck

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun RecheckRoute(
    viewModel: RecheckViewModel,
    onBack: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    RecheckScreen(state, onRefresh = { viewModel.refresh(byUser = true) }, onBack, onOpenCommit, modifier)
}

@Composable
fun RecheckScreen(
    state: RecheckUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val tabs = rememberTabPagerState(RecheckTab.entries)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        Header(state, tabs, onBack)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            TabPager(tabs, Modifier.fillMaxSize()) { tab ->
                when (tab) {
                    RecheckTab.Commits -> CommitList(state.commits.orEmpty(), onOpenCommit, now)
                }
            }
        }
    }
}

enum class RecheckTab { Commits }

@Composable
private fun Header(
    state: RecheckUiState,
    tabs: TabPagerState<RecheckTab>,
    onBack: () -> Unit,
) {
    Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        TabStrip(
            tabs = listOf(TabItem(RecheckTab.Commits, "コミット", state.commits?.size)),
            state = tabs,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${state.ref.repo} #${state.ref.number}",
            style = OctavoTheme.type.meta.copy(fontSize = 12.sp),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CommitList(
    commits: List<Commit>,
    onOpen: (sha: String) -> Unit,
    now: Instant,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(commits, key = { it.sha }) { commit ->
            CommitRow(commit, onClick = { onOpen(commit.sha) }, now)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}

@Composable
private fun CommitRow(
    commit: Commit,
    onClick: () -> Unit,
    now: Instant,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(commit.title, style = type.body.copy(fontWeight = FontWeight.Medium))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Author(commit.author, Modifier.weight(1f, fill = false))
                Text(commit.sha.shortCommit(), style = type.metaCode, color = colors.subtle, maxLines = 1)
                ChangeCount(commit.additions, commit.deletions, isMuted = true)
            }
            Text(
                (now - commit.committedAt).toShortText(),
                style = type.meta,
                color = colors.subtle,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Author(
    author: Actor,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Avatar(author, size = 15.dp)
        Text(
            author.name,
            style = OctavoTheme.type.meta,
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
