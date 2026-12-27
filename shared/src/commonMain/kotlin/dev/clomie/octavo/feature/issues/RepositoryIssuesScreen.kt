package dev.clomie.octavo.feature.issues

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.listing.FilteredList
import dev.clomie.octavo.core.listing.ItemScope
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.ListingAction
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun RepositoryIssuesRoute(
    viewModel: RepositoryIssuesViewModel,
    newIssueViewModel: NewIssueViewModel,
    onOpen: (IssueRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val newIssue by newIssueViewModel.state.collectAsStateWithLifecycle()
    var isWriting by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    RepositoryIssuesScreen(
        state,
        newIssue,
        isWriting,
        viewModel::perform,
        { viewModel.refresh(byUser = true) },
        newIssueViewModel::perform,
        onWrite = { isWriting = it },
        onOpen,
        modifier,
    )
}

/** 1 つのリポジトリの Issue を、条件で絞って並べる */
@Composable
fun RepositoryIssuesScreen(
    state: RepositoryIssuesUiState,
    newIssue: NewIssueUiState,
    /** 新しい Issue を書いている */
    isWriting: Boolean,
    onPerform: (ListingAction) -> Unit,
    onRefresh: () -> Unit,
    onPerformNewIssue: (NewIssueAction) -> Unit,
    onWrite: (Boolean) -> Unit,
    onOpen: (IssueRef) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = NewIssueLayout(newIssue, isWriting, onPerformNewIssue, onWrite, onOpen, modifier) {
    FilteredList(
        state.listing,
        state.progress,
        noun = "issues",
        glyph = Glyph.Issue,
        states = IssueStates,
        onPerform,
        onRefresh,
        hasAssignee = true,
        action = { GlyphButton(Glyph.Add, "New issue", onClick = { onWrite(true) }, strokeWidth = 2.2f) },
    ) { item ->
        IssueRow(item, state.statuses[item.id], now, onClick = { onOpen(item.ref) }, scope = ItemScope.Repository)
    }
}

private val IssueStates =
    listOf(
        choice(ItemState.Open, "Open", IssueStatus.of("OPEN", reason = null)),
        choice(ItemState.Closed, "Closed", IssueStatus.of("CLOSED", reason = null)),
        MenuChoice(ItemState.All, "All", startsGroup = true),
    )

private fun choice(
    value: ItemState,
    label: String,
    status: IssueStatus,
) = MenuChoice(value, label) {
    val look = status.look(OctavoTheme.colors)
    GlyphIcon(look.glyph, null, size = 15.dp, tint = look.color, strokeWidth = 2.4f)
}
