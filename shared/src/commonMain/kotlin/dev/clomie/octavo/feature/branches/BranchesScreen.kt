package dev.clomie.octavo.feature.branches

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.NoteText
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.github.BranchView
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.Notice
import dev.clomie.octavo.core.listing.ShownEffect
import dev.clomie.octavo.core.listing.ViewMenu
import dev.clomie.octavo.core.listing.WordsButton
import dev.clomie.octavo.core.platform.SharedLink
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun BranchesRoute(
    viewModel: BranchesViewModel,
    repository: RepositoryRef,
    onBack: () -> Unit,
    /** ブランチのコードを開く */
    onOpen: (String) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    /** ブランチから PR を作る */
    onNewPull: (String) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    BranchesScreen(
        state,
        repository,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack,
        onOpen,
        onOpenPull,
        onNewPull,
        onCopy,
        onShare,
        modifier,
    )
}

/** リポジトリのブランチの一覧。最後のコミットが新しいものから順に並べる */
@Composable
fun BranchesScreen(
    state: BranchesUiState,
    repository: RepositoryRef,
    onPerform: (BranchesAction) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    onNewPull: (String) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val rows = rememberLazyListState()
    ShownEffect(rows) { onPerform(BranchesAction.See(it)) }
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        NamedBar("Branches", onBack, note = { NoteText(repository.name) }) {
            if (state.list?.canWrite == true) {
                GlyphButton(Glyph.Add, "New branch", onClick = { onPerform(NewBranchAction.Open) })
            }
            ShareButton(SharedLink(state.view.urlIn(repository), "Branches · $repository"), onShare)
        }
        Filters(state, onPerform)
        HorizontalDivider(color = OctavoTheme.colors.line)
        // 作る画面を開いている間の失敗は、その画面で見せる
        state.progress.error
            ?.takeIf { state.draft == null }
            ?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), rows) {
                val list = state.list ?: return@LazyColumn
                val shown = state.shown(now)
                items(shown, key = { it.id }) { branch ->
                    Column {
                        BranchRow(
                            branch,
                            state.details[branch.id],
                            now,
                            onClick = { onOpen(branch.name) },
                        ) {
                            BranchMenu(branch, state, onPerform, onOpenPull, onNewPull, onCopy)
                        }
                        HorizontalDivider(color = OctavoTheme.colors.line)
                    }
                }
                if (list.isCut) {
                    item { Notice("Too many branches to load them all. Search by name to find the rest") }
                } else if (shown.isEmpty()) {
                    val isPlain = state.words.isEmpty() && state.view == BranchView.All
                    item { EmptyNotice(Glyph.Branch, if (isPlain) "No branches" else "No matching branches") }
                }
            }
        }
    }
    state.draft?.let { NewBranchSheet(it, state.progress, onPerform) }
}

@Composable
private fun ColumnScope.Filters(
    state: BranchesUiState,
    onPerform: (BranchesAction) -> Unit,
) {
    var isSearching by rememberSaveable { mutableStateOf(state.words.isNotEmpty()) }
    ListBar {
        FilterBar {
            ViewMenu(
                state.view,
                BranchView.entries.map { MenuChoice(it, it.label) },
                "Branch views",
                onChange = { onPerform(BranchesAction.Show(it)) },
            )
        }
        WordsButton(onClick = { isSearching = true })
    }
    if (isSearching) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        SearchBar(
            state.words,
            hint = "Search branches",
            onChange = { onPerform(BranchesAction.Search(it)) },
            onClose = {
                onPerform(BranchesAction.Search(""))
                isSearching = false
            },
            glyph = Glyph.Filter,
        )
    }
}
