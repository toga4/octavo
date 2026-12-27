package dev.clomie.octavo.feature.issues

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.listing.ItemList
import dev.clomie.octavo.core.listing.ItemTab
import dev.clomie.octavo.core.listing.RepositoryFilter
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun IssuesRoute(
    viewModel: IssuesViewModel,
    newIssueViewModel: NewIssueViewModel,
    /** 新しい Issue を書いている */
    isWriting: Boolean,
    onWrite: (Boolean) -> Unit,
    onOpenIssue: (IssueRef) -> Unit,
    home: HomeActions,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val newIssue by newIssueViewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    IssuesScreen(
        state,
        newIssue,
        isWriting,
        { viewModel.refresh(byUser = true) },
        viewModel::changeFilter,
        newIssueViewModel::perform,
        onWrite,
        onOpenIssue,
        home,
        modifier,
    )
}

@Composable
fun IssuesScreen(
    state: IssuesUiState,
    newIssue: NewIssueUiState,
    /** 新しい Issue を書いている */
    isWriting: Boolean,
    onRefresh: () -> Unit,
    onChangeFilter: ((RepositoryFilter) -> RepositoryFilter) -> Unit,
    onPerformNewIssue: (NewIssueAction) -> Unit,
    onWrite: (Boolean) -> Unit,
    onOpenIssue: (IssueRef) -> Unit,
    home: HomeActions,
    modifier: Modifier = Modifier,
    initialTab: IssuesTab = IssuesTab.Assigned,
    now: Instant = Clock.System.now(),
) {
    NewIssueLayout(newIssue, isWriting, onPerformNewIssue, onWrite, onOpenIssue, modifier) {
        ItemList(
            tabs = IssuesTab.entries.map { ItemTab(it, it.label, state.lists?.of(it)) },
            initialTab = initialTab,
            noun = "issues",
            glyph = Glyph.Issue,
            filter = state.filter,
            isLoading = state.progress.isLoading,
            error = state.error,
            onRefresh = onRefresh,
            onChangeFilter = onChangeFilter,
            home = home,
            action = { GlyphButton(Glyph.Add, "New issue", onClick = { onWrite(true) }, strokeWidth = 2.2f) },
        ) { _, item ->
            IssueRow(item, state.statuses[item.id], now, onClick = { onOpenIssue(item.ref) })
        }
    }
}

enum class IssuesTab(
    val label: String,
) {
    Assigned("Assigned"),
    Created("Created"),
}

private fun IssueLists.of(tab: IssuesTab) =
    when (tab) {
        IssuesTab.Assigned -> assigned
        IssuesTab.Created -> created
    }
