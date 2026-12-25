package dev.clomie.octavo.feature.pulls

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.Logo
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.unhanded
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun PullsRoute(
    viewModel: PullsViewModel,
    onOpenPull: (PullRequestRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    PullsScreen(
        state,
        { viewModel.refresh(byUser = true) },
        viewModel::changeFilter,
        onOpenPull,
        onOpenSettings,
        modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullsScreen(
    state: PullsUiState,
    onRefresh: () -> Unit,
    onChangeFilter: ((PullFilter) -> PullFilter) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: PullsTab = PullsTab.Mine,
    now: Instant = Clock.System.now(),
) {
    val tabs = rememberTabPagerState(PullsTab.entries, initialTab)
    // 種類を切り替えて戻ったときに、見ていた位置を保つ
    val listStates = PullsTab.entries.associateWith { rememberLazyListState() }
    val lists = state.shownLists
    val owners = state.lists?.owners(state.filter).orEmpty()
    Column(modifier.fillMaxSize()) {
        Header(
            tabs = tabs,
            lists = lists,
            filterButton = {
                FilterButton(owners, state.filter, state.lists?.of(tabs.selected).orEmpty(), onChangeFilter)
            },
            onOpenSettings = onOpenSettings,
            modifier =
                Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (state.filter.scopes.isNotEmpty()) {
            FilterChips(owners, state.filter, onRemove = { scope -> onChangeFilter { it.remove(scope) } })
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        state.error?.let { ErrorRow(it, onRefresh) }
        PullToRefreshBox(
            isRefreshing = state.progress.isLoading,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            TabPager(tabs, Modifier.fillMaxSize()) { tab ->
                LazyColumn(
                    state = listStates.getValue(tab),
                    contentPadding = navigationBarPadding(),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(lists?.of(tab).orEmpty(), key = { it.id }) { item ->
                        PullRow(
                            item = item,
                            status = state.statuses[item.id],
                            showAuthor = tab == PullsTab.Requested,
                            noteCount =
                                state.notes
                                    .of(item.ref)
                                    .unhanded()
                                    .size,
                            now = now,
                            onClick = { onOpenPull(item.ref) },
                        )
                    }
                }
            }
        }
    }
}

enum class PullsTab(
    val label: String,
) {
    Mine("自分の PR"),
    Requested("レビュー依頼"),
}

private fun PullLists.of(tab: PullsTab) =
    when (tab) {
        PullsTab.Mine -> mine
        PullsTab.Requested -> requested
    }

@Composable
private fun navigationBarPadding(): PaddingValues =
    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()

@Composable
private fun Header(
    tabs: TabPagerState<PullsTab>,
    lists: PullLists?,
    filterButton: @Composable () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
    ) {
        Logo(20.dp)
        TabStrip(
            tabs = PullsTab.entries.map { TabItem(it, it.label, lists?.of(it)?.size) },
            state = tabs,
            modifier = Modifier.weight(1f),
        )
        Row {
            filterButton()
            GlyphButton(Glyph.Settings, "設定", onOpenSettings)
        }
    }
}
