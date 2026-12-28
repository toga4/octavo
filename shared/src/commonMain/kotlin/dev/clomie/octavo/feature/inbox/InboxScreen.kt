package dev.clomie.octavo.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.HomeButtons
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.ListBarScope
import dev.clomie.octavo.core.design.Logo
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.FilterButton
import dev.clomie.octavo.core.listing.FilterChips
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.listing.Notice
import dev.clomie.octavo.core.listing.ShownEffect
import dev.clomie.octavo.core.listing.ViewMenu
import dev.clomie.octavo.core.listing.moreRow
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun InboxRoute(
    viewModel: InboxViewModel,
    home: HomeActions,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.sendLeaving() }
    InboxScreen(state, viewModel::perform, onRefresh = { viewModel.refresh(byUser = true) }, home, modifier)
}

/** 通知の一覧。押すと、指すものを開いて既読にする */
@Composable
fun InboxScreen(
    state: InboxUiState,
    onPerform: (InboxAction) -> Unit,
    onRefresh: () -> Unit,
    home: HomeActions,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val uriHandler = LocalUriHandler.current
    val inboxRows = rememberLazyListState()
    val doneRows = rememberLazyListState()
    val rows = if (state.isDone) doneRows else inboxRows
    val selected = state.selectedItems
    ShownEffect(rows) { ids -> onPerform(InboxAction.Show(ids)) }
    Column(modifier.fillMaxSize()) {
        val insets =
            Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
        if (selected.isEmpty()) {
            ListBar(insets.padding(start = ScreenEdge, end = 4.dp)) {
                Logo(20.dp)
                InboxFilters(state, onChange = { onPerform(InboxAction.Filter(it)) })
                HomeButtons(home)
            }
        } else {
            SelectionHeader(selected.size, onPerform, insets)
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        RepositoryChips(state, onChange = { onPerform(InboxAction.Filter(it)) })
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), rows) {
                rows(state, now, uriHandler::openUri, onPerform)
                if (state.isDone) endOfDone(state, onPerform) else endOf(state)
            }
        }
        if (selected.isNotEmpty()) {
            SelectionActions(selected, onPerform)
        } else if (state.leaving.isNotEmpty()) {
            UndoBar(state.leaving.size, onUndo = { onPerform(InboxAction.Undo) })
        }
    }
}

private fun LazyListScope.rows(
    state: InboxUiState,
    now: Instant,
    onOpen: (url: String) -> Unit,
    onPerform: (InboxAction) -> Unit,
) {
    val selected = state.selectedItems
    items(state.items, key = { it.id }) { item ->
        Column(Modifier.animateItem()) {
            val detail = state.details[item.id]
            InboxRow(
                item,
                detail,
                state.latest[item.id],
                now,
                isSelected = if (selected.isEmpty()) null else item in selected,
                state.swipes.takeIf { !state.isDone },
                onOpen = {
                    if (item.isUnread) onPerform(InboxAction.MarkRead(setOf(item.id)))
                    onOpen(detail?.url ?: item.subject.url)
                },
                onPerform,
            )
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}

/** 完了にした通知の終わり。最後まで読むまでは、続きを読む */
private fun LazyListScope.endOfDone(
    state: InboxUiState,
    onPerform: (InboxAction) -> Unit,
) {
    moreRow(state.done, onReadMore = { onPerform(InboxAction.ReadMore) })
    if (state.done.nextPage == null && state.items.isEmpty()) {
        item(key = "empty") {
            val isPlain = state.filter == InboxFilter(InboxBox.Done)
            EmptyNotice(Glyph.Inbox, if (isPlain) "No done notifications" else "No matching notifications")
        }
    }
}

/** 一覧の終わりに出す文 */
private fun LazyListScope.endOf(state: InboxUiState) {
    if (state.inbox != null && state.items.isEmpty()) {
        item(key = "empty") {
            val isPlain = state.filter == InboxFilter()
            EmptyNotice(Glyph.Inbox, if (isPlain) "No notifications" else "No matching notifications")
        }
    }
    if (state.inbox?.isCut == true) {
        item(key = "cut") {
            Notice("Showing the newest ${state.inbox.items.size}. Mark some as done to see the rest")
        }
    }
}

@Composable
private fun ListBarScope.InboxFilters(
    state: InboxUiState,
    onChange: (InboxFilter) -> Unit,
) {
    val filter = state.filter
    FilterBar {
        ViewMenu(
            filter.box,
            InboxBox.entries.map { MenuChoice(it, it.label) },
            "Filter by status",
            onChange = { onChange(filter.copy(box = it)) },
        )
        MenuFilter(
            filter.reason,
            state.reasons.map { MenuChoice(it, reasonLabel(it)) },
            name = "Reason",
            onChange = { onChange(filter.copy(reason = it)) },
        )
    }
    FilterButton(
        state.owners,
        filter.repositories,
        state.shown.map { it.place },
        onChange = { change -> onChange(filter.copy(repositories = change(filter.repositories))) },
    )
}

/** 選んだ organization とリポジトリの行 */
@Composable
private fun RepositoryChips(
    state: InboxUiState,
    onChange: (InboxFilter) -> Unit,
) {
    val filter = state.filter
    if (filter.repositories.scopes.isEmpty()) return
    FilterChips(
        state.owners,
        filter.repositories,
        onRemove = { onChange(filter.copy(repositories = filter.repositories.remove(it))) },
    )
    HorizontalDivider(color = OctavoTheme.colors.line)
}

/** 消した通知を戻すボタン。少しの間だけ出す */
@Composable
private fun UndoBar(
    count: Int,
    onUndo: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(Modifier.background(colors.surface)) {
        HorizontalDivider(color = colors.line)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = ScreenEdge)) {
            GlyphIcon(Glyph.Check, null, size = 14.dp, tint = colors.added, strokeWidth = 3f)
            Text(
                "$count marked as done",
                style = OctavoTheme.type.body,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .clickable(role = Role.Button, onClick = onUndo)
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 14.dp),
            ) {
                GlyphIcon(Glyph.Undo, null, size = 15.dp, strokeWidth = 2.4f)
                Text("Undo", style = OctavoTheme.type.label)
            }
        }
    }
}
