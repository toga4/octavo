package dev.clomie.octavo.feature.runs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.task.RefreshEffects
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.core.time.rememberNow
import kotlin.time.Clock

@Composable
fun RunsRoute(
    viewModel: RunsViewModel,
    /** 利用者がワークフローを動かせなければ null */
    dispatchViewModel: DispatchViewModel?,
    onOpen: (RunRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var isDispatching by rememberSaveable { mutableStateOf(false) }
    RefreshEffects(onShow = { viewModel.refresh(byUser = false) }, whileVisible = { viewModel.keepRefreshing() })
    RunsScreen(
        state,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onOpen,
        onDispatch = dispatchViewModel?.let { { isDispatching = true } },
        modifier,
    )
    if (dispatchViewModel != null) {
        val dispatch by dispatchViewModel.state.collectAsStateWithLifecycle()
        // 送っている間に閉じても、始まったら開く
        val started = dispatch.started
        val currentOnStart by rememberUpdatedState { run: RunRef? ->
            isDispatching = false
            dispatchViewModel.perform(DispatchAction.Opened)
            if (run != null) onOpen(run) else viewModel.refresh(byUser = true)
        }
        LaunchedEffect(started) { if (started != null) currentOnStart(started.run) }
        if (isDispatching) {
            DispatchSheet(
                dispatch,
                file = state.filter.workflow?.file,
                dispatchViewModel::perform,
                onClose = { isDispatching = false },
            )
        }
    }
}

/** リポジトリの Actions の実行を、新しいものから順に並べる */
@Composable
fun RunsScreen(
    state: RunsUiState,
    onPerform: (RunsAction) -> Unit,
    onRefresh: () -> Unit,
    onOpen: (RunRef) -> Unit,
    /** ワークフローを手動で実行する。動かせなければ null */
    onDispatch: (() -> Unit)?,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.System,
) {
    val runs = state.runs
    val now by rememberNow(clock, isTicking = runs?.items?.any { it.state == RunState.Running } == true)
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RunFilterBar(state, onPerform, Modifier.weight(1f))
            if (onDispatch != null) {
                GlyphButton(Glyph.Play, "手動で実行", onDispatch, glyphSize = 17.dp, strokeWidth = 2.4f)
            }
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (runs != null) {
                    items(runs.items, key = { it.ref.id }) { run ->
                        Column {
                            RunRow(run, state.gates[run.ref.id].orEmpty(), now, onClick = { onOpen(run.ref) })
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
