package dev.clomie.octavo.feature.issues

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.listing.ItemList
import dev.clomie.octavo.core.listing.ItemTab
import dev.clomie.octavo.core.listing.RepositoryFilter
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun IssuesRoute(
    viewModel: IssuesViewModel,
    onOpenIssue: (IssueRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    IssuesScreen(
        state,
        { viewModel.refresh(byUser = true) },
        viewModel::changeFilter,
        onOpenIssue,
        onOpenSettings,
        modifier,
    )
}

@Composable
fun IssuesScreen(
    state: IssuesUiState,
    onRefresh: () -> Unit,
    onChangeFilter: ((RepositoryFilter) -> RepositoryFilter) -> Unit,
    onOpenIssue: (IssueRef) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: IssuesTab = IssuesTab.Assigned,
    now: Instant = Clock.System.now(),
) {
    ItemList(
        tabs = IssuesTab.entries.map { ItemTab(it, it.label, state.lists?.of(it)) },
        initialTab = initialTab,
        filter = state.filter,
        isLoading = state.progress.isLoading,
        error = state.error,
        onRefresh = onRefresh,
        onChangeFilter = onChangeFilter,
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    ) { _, item ->
        IssueRow(item, state.statuses[item.id], now, onClick = { onOpenIssue(item.ref) })
    }
}

enum class IssuesTab(
    val label: String,
) {
    Assigned("割り当て"),
    Created("作成した"),
}

private fun IssueLists.of(tab: IssuesTab) =
    when (tab) {
        IssuesTab.Assigned -> assigned
        IssuesTab.Created -> created
    }
