package dev.clomie.octavo.feature.commits

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.commit.CommitRow
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun CommitsRoute(
    viewModel: CommitsViewModel,
    onBack: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    CommitsScreen(state, onRefresh = { viewModel.refresh(byUser = true) }, onBack, onOpenCommit, modifier)
}

/** PR のコミットを、新しい順に並べる */
@Composable
fun CommitsScreen(
    state: CommitsUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenCommit: (sha: String) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val commits = state.commits
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        NamedBar(
            "コミット",
            onBack,
            note = listOfNotNull(commits?.size, "#${state.ref.number}").joinToString(" · "),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                items(commits.orEmpty(), key = { it.sha }) { commit ->
                    val age = (now - commit.committedAt).toShortText()
                    CommitRow(commit, age, onClick = { onOpenCommit(commit.sha) })
                    HorizontalDivider(color = OctavoTheme.colors.line)
                }
            }
        }
    }
}
