package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.SEARCH_LIMIT
import dev.clomie.octavo.core.label.LabelFilter
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.task.Progress

/** リポジトリの PR か Issue を、条件で絞って並べる。[noun] は、一覧に並べるものの名前である */
@Composable
fun <T : ListedItem> FilteredList(
    listing: ItemListing<T>,
    progress: Progress,
    noun: String,
    /** 選べる状態 */
    states: List<MenuChoice<ItemState>>,
    onPerform: (ListingAction) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    /** 担当者でも絞れる */
    hasAssignee: Boolean = false,
    /** 絞り込みの右の端に置くボタン */
    action: @Composable () -> Unit = {},
    row: @Composable (T) -> Unit,
) {
    val filter = listing.filter
    val list = listing.list
    val rows = rememberLazyListState()
    var isSearching by rememberSaveable { mutableStateOf(filter.words.isNotEmpty()) }
    ShownEffect(rows) { ids ->
        onPerform(ListingAction.Show(ids.filter { id -> list?.items.orEmpty().any { it.id == id } }))
    }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ItemFilterBar(listing, states, hasAssignee, onPerform, Modifier.weight(1f))
            GlyphButton(
                Glyph.Search,
                "言葉で探す",
                onClick = { isSearching = true },
                glyphSize = 17.dp,
                tint = OctavoTheme.colors.subtle,
            )
            action()
        }
        if (isSearching) {
            HorizontalDivider(color = OctavoTheme.colors.line)
            SearchBar(
                filter.words,
                hint = "題名と本文の言葉",
                onChange = { onPerform(ListingAction.Filter(filter.copy(words = it))) },
                onClose = {
                    onPerform(ListingAction.Filter(filter.copy(words = "")))
                    isSearching = false
                },
            )
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        (progress.error ?: listing.error)?.let { ErrorRow(it, onRefresh) }
        RefreshBox(progress.isLoading || (list == null && progress.error == null), onRefresh, Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), rows) {
                if (list != null) {
                    items(list.items, key = { it.id }) {
                        Column {
                            row(it)
                            HorizontalDivider(color = OctavoTheme.colors.line)
                        }
                    }
                    moreRow(list, onReadMore = { onPerform(ListingAction.ReadMore) })
                    if (listing.isCut) {
                        item { Notice("GitHub が返すのは $SEARCH_LIMIT 件まで。条件で絞ると、残りも見られる") }
                    } else if (list.items.isEmpty()) {
                        item { Notice(if (filter == ItemFilter()) "開いている $noun が無い" else "条件に合う $noun が無い") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemFilterBar(
    listing: ItemListing<*>,
    states: List<MenuChoice<ItemState>>,
    hasAssignee: Boolean,
    onPerform: (ListingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filter = listing.filter

    fun change(next: ItemFilter) = onPerform(ListingAction.Filter(next))
    FilterBar(modifier) {
        MenuFilter(
            filter.state,
            default = ItemState.Open,
            states,
            name = "状態",
            onChange = { change(filter.copy(state = it)) },
            defaultLabel = states.first { it.value == ItemState.Open }.label,
        )
        PickFilter(
            filter.author,
            listing.people,
            name = "作成者",
            label = { it.actor.name },
            onFind = { onPerform(ListingAction.FindPeople(it)) },
            onChange = { change(filter.copy(author = it)) },
        ) {
            Avatar(it.actor)
            PersonLabel(it.actor, it.name, Modifier.weight(1f))
        }
        if (hasAssignee) {
            PickFilter(
                filter.assignee,
                listing.people,
                name = "担当者",
                label = { it.actor.name },
                onFind = { onPerform(ListingAction.FindPeople(it)) },
                onChange = { change(filter.copy(assignee = it)) },
            ) {
                Avatar(it.actor)
                PersonLabel(it.actor, it.name, Modifier.weight(1f))
            }
        }
        LabelFilter(
            filter.labels,
            listing.labels,
            onFind = { onPerform(ListingAction.FindLabels(it)) },
            onToggle = { change(filter.toggle(it)) },
        )
        MenuFilter(
            filter.order,
            default = ItemOrder.Updated,
            ItemOrder.entries.map { MenuChoice(it, it.label) },
            name = "並べる順",
            onChange = { change(filter.copy(order = it)) },
            defaultLabel = ItemOrder.Updated.label,
        )
    }
}

/** 一覧の行の代わりに見せる文 */
@Composable
private fun Notice(text: String) =
    Text(
        text,
        style = OctavoTheme.type.body,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
    )
