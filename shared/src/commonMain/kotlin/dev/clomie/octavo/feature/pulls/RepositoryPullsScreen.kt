package dev.clomie.octavo.feature.pulls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.listing.FilteredList
import dev.clomie.octavo.core.listing.ItemScope
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.ListingAction
import dev.clomie.octavo.core.notes.unhanded
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun RepositoryPullsRoute(
    viewModel: RepositoryPullsViewModel,
    onOpen: (PullRequestRef) -> Unit,
    /** 新しい PR を書く画面を開く */
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    RepositoryPullsScreen(state, viewModel::perform, { viewModel.refresh(byUser = true) }, onOpen, onCreate, modifier)
}

/** 1 つのリポジトリの PR を、条件で絞って並べる */
@Composable
fun RepositoryPullsScreen(
    state: RepositoryPullsUiState,
    onPerform: (ListingAction) -> Unit,
    onRefresh: () -> Unit,
    onOpen: (PullRequestRef) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = FilteredList(
    state.listing,
    state.progress,
    noun = "pull requests",
    glyph = Glyph.Open,
    states = PullStates,
    onPerform,
    onRefresh,
    modifier,
    action = { GlyphButton(Glyph.Add, "New pull request", onClick = onCreate, strokeWidth = 2.2f) },
) { item ->
    PullRow(
        item,
        state.statuses[item.id],
        showAuthor = true,
        noteCount =
            state.notes
                .of(item.ref)
                .unhanded()
                .size,
        now,
        onClick = { onOpen(item.ref) },
        scope = ItemScope.Repository,
    )
}

private val PullStates =
    listOf(
        // Draft も含む。アイコンを付けると Ready for review と同じになり、見分けられない
        MenuChoice(ItemState.Open, "Open"),
        choice(ItemState.Ready, PullState.Open, "Ready for review"),
        choice(ItemState.Draft, PullState.Draft),
        choice(ItemState.Merged, PullState.Merged),
        choice(ItemState.Closed, PullState.Closed),
        MenuChoice(ItemState.All, "All", startsGroup = true),
    )

private fun choice(
    value: ItemState,
    state: PullState,
    label: String = state.name,
) = MenuChoice(value, label) {
    GlyphIcon(state.glyph, null, size = 15.dp, tint = state.color(OctavoTheme.colors), strokeWidth = 2.4f)
}
