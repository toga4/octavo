package dev.clomie.octavo.feature.recheck

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.NoteText
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.notes.toMessage

@Composable
fun RecheckRoute(
    viewModel: RecheckViewModel,
    onBack: () -> Unit,
    onOpenCommit: (sha: String, target: DiffPosition?) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    RecheckScreen(
        state = state,
        onRefresh = { viewModel.refresh(byUser = true) },
        onPerform = viewModel::perform,
        onBack = onBack,
        onOpenCommit = onOpenCommit,
        onOpenDiff = onOpenDiff,
        onCopy = onCopy,
        modifier = modifier,
    )
}

/** コピーしたコメントを付けた行が、どう直ったかを見せる */
@Composable
fun RecheckScreen(
    state: RecheckUiState,
    onRefresh: () -> Unit,
    onPerform: (RecheckAction) -> Unit,
    onBack: () -> Unit,
    onOpenCommit: (sha: String, target: DiffPosition?) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        NamedBar("My comments", onBack, note = { NoteText("${state.notes.size} · #${state.ref.number}") })
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            TracedNotes(
                state = state,
                onOpen = { note ->
                    val to = state.destinationOf(note)
                    if (to.commit == null) onOpenDiff(to.position) else onOpenCommit(to.commit, to.position)
                },
                onHandAgain = { note ->
                    onCopy(listOf(state.renewed(note)).toMessage())
                    onPerform(RecheckAction.HandAgain(note))
                },
                onFinish = { onPerform(RecheckAction.Finish(it)) },
            )
        }
    }
}
