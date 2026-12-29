package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.HomeButtons
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.Logo
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.rememberTabPagerState

/** 一覧の種類 */
class ItemTab<T, I : ListedItem>(
    val value: T,
    val label: String,
    /** 絞る前の一覧。まだ読んでいなければ null */
    val items: List<I>?,
)

/** PR か Issue の一覧。見出しの [tabs] で種類を切り替え、[filter] で選んだリポジトリだけを見せる */
@Composable
fun <T, I : ListedItem> ItemList(
    tabs: List<ItemTab<T, I>>,
    initialTab: T,
    /** 並べるものの名前とアイコン */
    noun: String,
    glyph: Glyph,
    filter: RepositoryFilter,
    isLoading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onChangeFilter: ((RepositoryFilter) -> RepositoryFilter) -> Unit,
    home: HomeActions,
    modifier: Modifier = Modifier,
    /** 絞るボタンの左に置くボタン */
    action: @Composable () -> Unit = {},
    /** 画面に見えている行の ID が変わった */
    onShow: (List<String>) -> Unit = {},
    row: @Composable (T, I) -> Unit,
) {
    val state = rememberTabPagerState(tabs.map { it.value }, initialTab)
    // 種類を切り替えて戻ったときに、見ていた位置を保つ
    val listStates = tabs.associate { it.value to rememberLazyListState() }
    val shown = tabs.associate { tab -> tab.value to tab.items?.filter { filter.shows(it.ref.repository) } }
    val owners = tabs.flatMap { it.items.orEmpty() }.map { it.place }.owners(filter)
    ShownEffect(listStates.getValue(state.selected)) { ids ->
        val items = shown.getValue(state.selected).orEmpty()
        onShow(ids.filter { id -> items.any { it.id == id } })
    }
    Column(modifier.fillMaxSize()) {
        ListBar(
            Modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ).padding(start = ScreenEdge, end = 4.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Logo(20.dp)
            TabStrip(
                tabs = tabs.map { TabItem(it.value, it.label, shown.getValue(it.value)?.size) },
                state = state,
                modifier = Modifier.weight(1f),
            )
            Row {
                val items = tabs.first { it.value == state.selected }.items
                action()
                FilterButton(owners, filter, items.orEmpty().map { it.place }, onChangeFilter)
                HomeButtons(home)
            }
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        if (filter.scopes.isNotEmpty()) {
            FilterChips(owners, filter, onRemove = { scope -> onChangeFilter { it.remove(scope) } })
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        error?.let { ErrorRow(it, onRefresh) }
        RefreshBox(isLoading, onRefresh, Modifier.weight(1f)) {
            TabPager(state, Modifier.fillMaxSize()) { tab ->
                val items = shown.getValue(tab)
                LazyColumn(state = listStates.getValue(tab), modifier = Modifier.fillMaxSize()) {
                    if (items?.isEmpty() == true) {
                        item(key = "empty") {
                            EmptyNotice(glyph, if (filter.scopes.isEmpty()) "No open $noun" else "No matching $noun")
                        }
                    }
                    items(items.orEmpty(), key = { it.id }) {
                        Column {
                            row(tab, it)
                            HorizontalDivider(color = OctavoTheme.colors.line)
                        }
                    }
                }
            }
        }
    }
}
