package dev.clomie.octavo.feature.projects

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.ItemRow
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.listing.moreRow
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ProjectsRoute(
    viewModel: ProjectsViewModel,
    onOpen: (ProjectRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    ProjectsScreen(
        state,
        viewModel::showClosed,
        onRefresh = { viewModel.refresh(byUser = true) },
        viewModel::readMore,
        onOpen,
        modifier,
    )
}

/** 利用者・organization・リポジトリの Project の一覧 */
@Composable
fun ProjectsScreen(
    state: ProjectsUiState,
    onChangeState: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onReadMore: () -> Unit,
    onOpen: (ProjectRef) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = Column(modifier.fillMaxSize()) {
    val list = state.list
    ListBar {
        FilterBar {
            MenuFilter(
                state.isClosed,
                default = false,
                listOf(MenuChoice(false, "Open"), MenuChoice(true, "Closed")),
                name = "State",
                onChange = onChangeState,
                defaultLabel = "Open",
            )
        }
    }
    HorizontalDivider(color = OctavoTheme.colors.line)
    state.progress.error?.let { ErrorRow(it, onRefresh) }
    val isLoading = state.progress.isLoading || (list == null && state.progress.error == null)
    RefreshBox(isLoading, onRefresh, Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (list == null) return@LazyColumn
            items(list.items, key = { it.id }) { project ->
                Column {
                    ProjectRow(project, now, onClick = { onOpen(project.ref) })
                    HorizontalDivider(color = OctavoTheme.colors.line)
                }
            }
            moreRow(list, onReadMore)
            if (list.items.isEmpty()) {
                item { EmptyNotice(Glyph.Table, if (state.isClosed) "No closed projects" else "No open projects") }
            }
        }
    }
}

@Composable
private fun ProjectRow(
    project: ProjectSummary,
    now: Instant,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    ItemRow(
        look =
            StateLook(
                if (project.isClosed) "Closed" else "Open",
                Glyph.Table,
                if (project.isClosed) colors.done else colors.added,
            ),
        title = project.title,
        label = "#${project.ref.number}",
        time = project.updatedAt,
        now = now,
        onClick = onClick,
    ) {
        CountMark(Glyph.Issue, "Items: ${project.itemCount}", "${project.itemCount}")
        if (!project.isPublic) CountMark(Glyph.Lock, "Private", "Private")
        project.description?.let {
            Text(
                it,
                style = OctavoTheme.type.meta,
                color = colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}
