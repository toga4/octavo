package dev.clomie.octavo.feature.summaries

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ChoiceLabel
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.listing.Notice
import dev.clomie.octavo.core.listing.PickFilter
import dev.clomie.octavo.core.listing.moreRow
import dev.clomie.octavo.core.repository.RepositorySummaryRow
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun SummariesRoute(
    viewModel: SummariesViewModel,
    /** 持ち主が全員同じ一覧での、その名前。行では省く */
    owner: String?,
    /** 非公開のリポジトリが並ぶことがある */
    hasPrivate: Boolean,
    onOpen: (RepositoryRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    SummariesScreen(
        state,
        owner,
        hasPrivate,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        onOpen,
        modifier,
    )
}

/** 1 人が持つか、star を付けたリポジトリの一覧 */
@Composable
fun SummariesScreen(
    state: SummariesUiState,
    owner: String?,
    hasPrivate: Boolean,
    onPerform: (SummariesAction) -> Unit,
    onRefresh: () -> Unit,
    onOpen: (RepositoryRef) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val list = state.list
    val filter = state.filter
    var isSearching by rememberSaveable { mutableStateOf(filter.words.isNotEmpty()) }

    fun search(words: String) = onPerform(SummariesAction.Filter(filter.copy(words = words)))
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SummaryFilterBar(state, hasPrivate, onPerform, Modifier.weight(1f))
            GlyphButton(
                Glyph.Search,
                "Search",
                onClick = { isSearching = true },
                glyphSize = 17.dp,
                tint = OctavoTheme.colors.subtle,
            )
        }
        if (isSearching) {
            HorizontalDivider(color = OctavoTheme.colors.line)
            SearchBar(
                filter.words,
                hint = "Search names and descriptions",
                onChange = ::search,
                onClose = {
                    search("")
                    isSearching = false
                },
            )
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        (state.progress.error ?: state.error)?.let { ErrorRow(it, onRefresh) }
        RefreshBox(state.isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (list != null) {
                    items(list.items, key = { "${it.ref}" }) { repository ->
                        Column {
                            RepositorySummaryRow(repository, owner, now, onClick = { onOpen(repository.ref) })
                            HorizontalDivider(color = OctavoTheme.colors.line)
                        }
                    }
                    moreRow(list, onReadMore = { onPerform(SummariesAction.ReadMore) })
                    if (state.isCut) {
                        item { Notice("Too many repositories to load them all. Filters may show the rest") }
                    } else if (list.items.isEmpty()) {
                        item {
                            val text = if (filter.isPlain) "No repositories" else "No matching repositories"
                            EmptyNotice(Glyph.Repository, text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryFilterBar(
    state: SummariesUiState,
    hasPrivate: Boolean,
    onPerform: (SummariesAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filter = state.filter

    fun change(next: SummaryFilter) = onPerform(SummariesAction.Filter(next))
    FilterBar(modifier) {
        MenuFilter(
            filter.kind,
            default = SummaryKind.All,
            SummaryKind.entries
                .filter { hasPrivate || it != SummaryKind.Private }
                .map { MenuChoice(it, it.label) },
            name = "Type",
            onChange = { change(filter.copy(kind = it)) },
        )
        PickFilter(
            filter.language,
            state.languages,
            name = "Language",
            label = { it.name },
            onFind = { onPerform(SummariesAction.FindLanguages(it)) },
            onChange = { change(filter.copy(language = it)) },
        ) { ChoiceLabel(it.name) }
        val default = state.orders.first()
        MenuFilter(
            filter.order,
            default = default,
            state.orders.map { MenuChoice(it, it.label) },
            name = "Sort",
            description = "Sort",
            onChange = { change(filter.copy(order = it)) },
            defaultLabel = default.label,
        )
    }
}
