package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.github.SEARCH_LIMIT

/** [query] で探し、見つけたものを並べる。[noun] と [glyph] は、並べるものの名前とアイコンである */
@Composable
fun <T : Any, D> FoundRoute(
    viewModel: FoundViewModel<T, D>,
    query: String,
    noun: String,
    glyph: Glyph,
    modifier: Modifier = Modifier,
    row: @Composable (T, D?) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, query) { viewModel.search(query) }
    FoundList(state, viewModel::idOf, noun, glyph, viewModel::perform, modifier, row)
}

/** 見つけたものの一覧。[row] には、後から読む項目も渡す */
@Composable
fun <T : Any, D> FoundList(
    state: FoundUiState<T, D>,
    idOf: (T) -> String,
    noun: String,
    glyph: Glyph,
    onPerform: (FoundAction) -> Unit,
    modifier: Modifier = Modifier,
    row: @Composable (T, D?) -> Unit,
) {
    val list = state.found.list
    val rows = rememberLazyListState()
    val onRefresh = { onPerform(FoundAction.Refresh) }
    ShownEffect(rows) { ids ->
        val shown = list?.items.orEmpty().mapTo(mutableSetOf(), idOf)
        onPerform(FoundAction.Show(ids.filter { it in shown }))
    }
    Column(modifier.fillMaxSize()) {
        (state.progress.error ?: state.found.error)?.let { ErrorRow(it, onRefresh) }
        val isLoading = state.progress.isLoading || (list == null && state.progress.error == null)
        RefreshBox(isLoading, onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), rows) {
                if (list == null) return@LazyColumn
                items(list.items, key = idOf) {
                    Column {
                        row(it, state.details[idOf(it)])
                        HorizontalDivider(color = OctavoTheme.colors.line)
                    }
                }
                moreRow(list, onReadMore = { onPerform(FoundAction.ReadMore) })
                if (state.found.isCut) {
                    item { Notice("GitHub returns up to $SEARCH_LIMIT results. Add words to see the rest") }
                } else if (list.items.isEmpty()) {
                    item { EmptyNotice(glyph, "No matching $noun") }
                }
            }
        }
    }
}
