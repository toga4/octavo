package dev.clomie.octavo.feature.runs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.task.RefreshEffects
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.core.time.rememberNow
import kotlin.time.Clock

@Composable
fun RunsRoute(
    viewModel: RunsViewModel,
    onOpen: (RunRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RefreshEffects(onShow = { viewModel.refresh(byUser = false) }, whileVisible = { viewModel.keepRefreshing() })
    RunsScreen(state, viewModel::perform, onRefresh = { viewModel.refresh(byUser = true) }, onOpen, modifier)
}

/** リポジトリの Actions の実行を、新しいものから順に並べる */
@Composable
fun RunsScreen(
    state: RunsUiState,
    onPerform: (RunsAction) -> Unit,
    onRefresh: () -> Unit,
    onOpen: (RunRef) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.System,
) {
    val runs = state.runs
    val now by rememberNow(clock, isTicking = runs?.items?.any { it.state == RunState.Running } == true)
    Column(modifier.fillMaxSize()) {
        RunFilterBar(state, onPerform)
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (runs != null) {
                    items(runs.items, key = { it.ref.id }) { run ->
                        Column {
                            RunRow(run, now, onClick = { onOpen(run.ref) })
                            HorizontalDivider(color = OctavoTheme.colors.line)
                        }
                    }
                    moreRow(runs, onReadMore = { onPerform(RunsAction.ReadMore) })
                    if (runs.items.isEmpty()) {
                        item {
                            Text(
                                if (state.filter == RunFilter()) "実行が無い" else "条件に合う実行が無い",
                                style = OctavoTheme.type.body,
                                color = OctavoTheme.colors.subtle,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
