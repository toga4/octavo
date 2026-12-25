package dev.clomie.octavo.feature.issues

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.editor.rememberEditorSize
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
    onOpenSettings: () -> Unit,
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
        onOpenSettings,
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
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: IssuesTab = IssuesTab.Assigned,
    now: Instant = Clock.System.now(),
) {
    // 長い文を書けるように、初めから広げる
    val editorSize = if (isWriting) rememberEditorSize(isExpanded = true) else null
    // 入力欄を広げている間は一覧を隠し、戻したときに見ていた位置を保つ
    val list = rememberSaveableStateHolder()
    // 送っている間に入力欄を閉じても、作り終えたら開く
    val created = newIssue.created
    val currentOnCreate by rememberUpdatedState { ref: IssueRef ->
        onWrite(false)
        onPerformNewIssue(NewIssueAction.Opened)
        onOpenIssue(ref)
    }
    LaunchedEffect(created) { if (created != null) currentOnCreate(created) }
    Column(modifier) {
        if (editorSize?.isExpanded != true) {
            list.SaveableStateProvider("list") {
                ItemList(
                    tabs = IssuesTab.entries.map { ItemTab(it, it.label, state.lists?.of(it)) },
                    initialTab = initialTab,
                    filter = state.filter,
                    isLoading = state.progress.isLoading,
                    error = state.error,
                    onRefresh = onRefresh,
                    onChangeFilter = onChangeFilter,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.weight(1f),
                    action = {
                        GlyphButton(Glyph.Add, "Issue を作る", onClick = { onWrite(true) }, strokeWidth = 2.2f)
                    },
                ) { _, item ->
                    IssueRow(item, state.statuses[item.id], now, onClick = { onOpenIssue(item.ref) })
                }
            }
        }
        if (editorSize != null) {
            val sides = if (editorSize.isExpanded) WindowInsetsSides.Top + Horizontal else Horizontal
            NewIssueEditor(
                newIssue,
                editorSize,
                onPerformNewIssue,
                onClose = { onWrite(false) },
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(sides)),
            )
        }
    }
}

private val Horizontal = WindowInsetsSides.Horizontal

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
