package dev.clomie.octavo.feature.project

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.project.ProjectField
import kotlin.time.Instant

/** view の見せ方に従った、項目の一覧。[onShowColumn] には、board で見ている列を渡す */
@Composable
internal fun ProjectItemList(
    state: ProjectUiState,
    onRefresh: () -> Unit,
    onShowColumn: (Pair<ProjectField, FieldOption>?) -> Unit,
    onPerform: (ProjectAction) -> Unit,
    onOpen: (ItemRef) -> Unit,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val view = state.view
    val list = @Composable { items: List<ProjectItem> ->
        RefreshBox(state.isReading, onRefresh, Modifier.fillMaxSize()) {
            GroupList(items.toGroups(view?.groupBy), state, onPerform, onOpen, now)
        }
    }
    val items = remember(state.items, view) { view?.let { state.items?.items?.arranged(it) }.orEmpty() }
    val column = view?.columnBy?.takeIf { view.layout == ProjectView.Layout.Board }
    val currentOnShowColumn by rememberUpdatedState(onShowColumn)
    LaunchedEffect(column) { if (column == null) currentOnShowColumn(null) }
    Box(modifier) {
        if (column == null || state.items == null) {
            list(items)
        } else {
            key(view.number) {
                Columns(
                    items.groupedBy(column, keepsEmpty = true),
                    onShow = { group -> onShowColumn(group.option?.let { column to it }) },
                ) { list(it.items) }
            }
        }
    }
}

/** board の列を、左右のスライドで 1 つずつ切り替える。初めは、項目のある列を見せる */
@Composable
private fun Columns(
    columns: List<ProjectGroup>,
    onShow: (ProjectGroup) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (ProjectGroup) -> Unit,
) {
    if (columns.isEmpty()) return EmptyNotice(Glyph.Table, "No items")
    val ids = columns.map { it.id }
    val tabs =
        rememberTabPagerState(
            remember(ids) { ids },
            initial = (columns.find { it.items.isNotEmpty() } ?: columns.first()).id,
        )
    val shown = columns.find { it.id == tabs.settled }
    val currentOnShow by rememberUpdatedState(onShow)
    LaunchedEffect(shown?.id) { shown?.let { currentOnShow(it) } }
    Column(modifier) {
        TabStrip(
            columns.map { TabItem(it.id, it.name, it.items.size) },
            tabs,
            Modifier.padding(horizontal = ScreenEdge),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        TabPager(tabs, Modifier.weight(1f)) { id -> columns.find { it.id == id }?.let { content(it) } }
    }
}

/** [field] で区切らない一覧は、名前の無い 1 つのまとまりにする */
private fun List<ProjectItem>.toGroups(field: ProjectField?): List<ProjectGroup> =
    if (field == null) listOf(ProjectGroup("all", "", items = this)) else groupedBy(field, keepsEmpty = false)

/** 1 つの一覧。[groups] の名前を見出しにする */
@Composable
private fun GroupList(
    groups: List<ProjectGroup>,
    state: ProjectUiState,
    onPerform: (ProjectAction) -> Unit,
    onOpen: (ItemRef) -> Unit,
    now: Instant,
) {
    val project = state.project ?: return
    val read = state.items ?: return
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { group ->
            if (group.name.isNotEmpty()) {
                stickyHeader(key = "group ${group.id}") { ListHeading(group.name, group.items.size) }
            }
            items(group.items, key = { it.id }) { item ->
                Column {
                    ProjectItemRow(item, project, state.view, now, onPerform, onOpen)
                    HorizontalDivider(color = OctavoTheme.colors.line)
                }
            }
        }
        if (!read.isComplete) {
            item(key = "more") { LoadingRow() }
        } else if (groups.all { it.items.isEmpty() }) {
            val isFiltered = !state.view?.filter.isNullOrEmpty()
            item(key = "empty") { EmptyNotice(Glyph.Table, if (isFiltered) "No matching items" else "No items") }
        }
    }
}
