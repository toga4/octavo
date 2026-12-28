package dev.clomie.octavo.feature.project

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.ListHeading
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.project.ProjectField
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ProjectRoute(
    viewModel: ProjectViewModel,
    onBack: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    ProjectScreen(
        state,
        viewModel::show,
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack,
        onOpen,
        onShare,
        modifier,
    )
}

/** 1 つの Project。table と roadmap は一覧で、board は 1 列ずつ見せる */
@Composable
fun ProjectScreen(
    state: ProjectUiState,
    onShowView: (ProjectView) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = Column(modifier.fillMaxSize().safeDrawingPadding()) {
    val title = state.project?.title.orEmpty()
    NamedBar(title, onBack, note = "#${state.ref.number}") {
        ShareButton(SharedLink(state.ref.url, title), onShare)
    }
    val view = state.view
    if (state.project != null && view != null) {
        ViewBar(state.project.views, view, onShowView)
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
    state.progress.error?.let { ErrorRow(it, onRefresh) }
    val list = @Composable { groups: List<ProjectGroup>, listed: Modifier ->
        RefreshBox(state.isReading, onRefresh, listed) {
            GroupList(groups, view, state.items, onOpen, now)
        }
    }
    val items = remember(state.items, view) { view?.let { state.items?.items?.arranged(it) }.orEmpty() }
    val column = view?.columnBy?.takeIf { view.layout == ProjectView.Layout.Board }
    if (column == null || state.items == null) {
        list(items.toGroups(view?.groupBy), Modifier.weight(1f))
    } else {
        key(view.number) {
            Columns(items.groupedBy(column, keepsEmpty = true), Modifier.weight(1f)) {
                list(it.items.toGroups(view.groupBy), Modifier)
            }
        }
    }
}

/** view を選ぶボタンと、その view が絞っている条件 */
@Composable
private fun ViewBar(
    views: List<ProjectView>,
    view: ProjectView,
    onShow: (ProjectView) -> Unit,
) = ListBar {
    FilterBar {
        MenuFilter(
            view.number,
            default = views.first().number,
            views.map { choice ->
                MenuChoice(choice.number, choice.name) { GlyphIcon(choice.layout.glyph, null, size = 15.dp) }
            },
            name = "View",
            onChange = { number -> onShow(views.first { it.number == number }) },
            defaultLabel = views.first().name,
            description = "Switch view",
        )
        if (view.filter.isNotEmpty()) {
            Text(
                view.filter,
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 7.dp),
            )
        }
    }
}

private val ProjectView.Layout.glyph: Glyph
    get() =
        when (this) {
            ProjectView.Layout.Table -> Glyph.Table
            ProjectView.Layout.Board -> Glyph.Columns
            ProjectView.Layout.Roadmap -> Glyph.Clock
        }

/** board の列を、左右のスライドで 1 つずつ切り替える。初めは、項目のある列を見せる */
@Composable
private fun Columns(
    columns: List<ProjectGroup>,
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

@Composable
private fun GroupList(
    groups: List<ProjectGroup>,
    view: ProjectView?,
    read: ProjectItems?,
    onOpen: (ItemRef) -> Unit,
    now: Instant,
) = LazyColumn(Modifier.fillMaxSize()) {
    if (read == null) return@LazyColumn
    groups.forEach { group ->
        if (group.name.isNotEmpty()) {
            stickyHeader(key = "group ${group.id}") { ListHeading(group.name, group.items.size) }
        }
        items(group.items, key = { it.id }) { item ->
            Column {
                ProjectItemRow(item, view, now, onOpen)
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
        }
    }
    if (!read.isComplete) {
        item(key = "more") { LoadingRow() }
    } else if (groups.all { it.items.isEmpty() }) {
        item(key = "empty") {
            EmptyNotice(Glyph.Table, if (view?.filter.isNullOrEmpty()) "No items" else "No matching items")
        }
    }
}
