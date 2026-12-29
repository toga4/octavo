package dev.clomie.octavo.feature.pulls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.listing.ItemList
import dev.clomie.octavo.core.listing.ItemTab
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.notes.unhanded
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun PullsRoute(
    viewModel: PullsViewModel,
    onOpenPull: (PullRequestRef) -> Unit,
    home: HomeActions,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    PullsScreen(
        state,
        { viewModel.refresh(byUser = true) },
        viewModel::changeFilter,
        viewModel::show,
        onOpenPull,
        home,
        modifier,
    )
}

@Composable
fun PullsScreen(
    state: PullsUiState,
    onRefresh: () -> Unit,
    onChangeFilter: ((RepositoryFilter) -> RepositoryFilter) -> Unit,
    /** 画面に見えている [PullItem.id] が変わった */
    onShow: (List<String>) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    home: HomeActions,
    modifier: Modifier = Modifier,
    initialTab: PullsTab = PullsTab.Mine,
    now: Instant = Clock.System.now(),
) {
    ItemList(
        tabs = PullsTab.entries.map { ItemTab(it, it.label, state.lists?.of(it)) },
        initialTab = initialTab,
        noun = "pull requests",
        glyph = Glyph.Open,
        filter = state.filter,
        isLoading = state.progress.isLoading,
        error = state.error,
        onRefresh = onRefresh,
        onChangeFilter = onChangeFilter,
        home = home,
        modifier = modifier,
        onShow = onShow,
    ) { tab, item ->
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

enum class PullsTab(
    val label: String,
) {
    Mine("Created"),
    Requested("Review requests"),
}

private fun PullLists.of(tab: PullsTab) =
    when (tab) {
        PullsTab.Mine -> mine
        PullsTab.Requested -> requested
    }
