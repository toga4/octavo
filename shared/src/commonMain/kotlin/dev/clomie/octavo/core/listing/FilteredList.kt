package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.EmptyNotice
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.ListBarScope
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.SearchBar
import dev.clomie.octavo.core.discussion.CategoryName
import dev.clomie.octavo.core.github.SEARCH_LIMIT
import dev.clomie.octavo.core.label.LabelFilter
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.query.QueryHighlight
import dev.clomie.octavo.core.query.QuerySuggestions
import dev.clomie.octavo.core.query.QueryTarget
import dev.clomie.octavo.core.query.UnsupportedNotice
import dev.clomie.octavo.core.task.Progress

/** リポジトリの PR・Issue・Discussion を、条件で絞って並べる。[noun] と [glyph] は、一覧に並べるものの名前とアイコンである */
@Composable
fun <T : ListedItem> FilteredList(
    listing: ItemListing<T>,
    progress: Progress,
    noun: String,
    glyph: Glyph,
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
    val field = rememberTextFieldState(filter.words)
    var isWriting by remember { mutableStateOf(false) }
    ShownEffect(rows) { ids ->
        onPerform(ListingAction.Show(ids.filter { id -> list?.items.orEmpty().any { it.id == id } }))
    }
    Column(modifier.fillMaxSize()) {
        ListBar {
            ItemFilterBar(listing, states, hasAssignee, onPerform)
            GlyphButton(
                Glyph.Filter,
                "Filter by words",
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
                hint = "Search titles and descriptions",
                onChange = { onPerform(ListingAction.Filter(filter.copy(words = it))) },
                onClose = {
                    field.clearText()
                    onPerform(ListingAction.Filter(filter.copy(words = "")))
                    isSearching = false
                },
                Modifier.onFocusChanged { isWriting = it.hasFocus },
                glyph = Glyph.Filter,
                field = field,
                look = QueryHighlight(listing.scope, OctavoTheme.colors),
            )
        }
        HorizontalDivider(color = OctavoTheme.colors.line)
        (progress.error ?: listing.error)?.let { ErrorRow(it, onRefresh) }
        UnsupportedNotice(filter.words, listing.scope)
        RefreshBox(progress.isLoading || (list == null && progress.error == null), onRefresh, Modifier.weight(1f)) {
            FoundItems(listing, rows, noun, glyph, onReadMore = { onPerform(ListingAction.ReadMore) }, row)
        }
        if (isSearching && isWriting) {
            QuerySuggestions(
                field,
                listing.scope,
                listing.values,
                onFind = { values, word -> onPerform(ListingAction.FindValues(values, word)) },
            )
        }
    }
}

/** 見つけたものの行と、続きの行。まだ読んでいなければ空にする */
@Composable
private fun <T : ListedItem> FoundItems(
    listing: ItemListing<T>,
    rows: LazyListState,
    noun: String,
    glyph: Glyph,
    onReadMore: () -> Unit,
    row: @Composable (T) -> Unit,
) = LazyColumn(Modifier.fillMaxSize(), rows) {
    val list = listing.list ?: return@LazyColumn
    items(list.items, key = { it.id }) {
        Column {
            row(it)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
    moreRow(list, onReadMore)
    if (listing.isCut) {
        item { Notice("GitHub returns up to $SEARCH_LIMIT results. Add filters to see the rest") }
    } else if (list.items.isEmpty()) {
        item { EmptyNotice(glyph, if (listing.filter == ItemFilter()) "No open $noun" else "No matching $noun") }
    }
}

@Composable
private fun ListBarScope.ItemFilterBar(
    listing: ItemListing<*>,
    states: List<MenuChoice<ItemState>>,
    hasAssignee: Boolean,
    onPerform: (ListingAction) -> Unit,
) {
    val filter = listing.filter
    val isDiscussion = listing.scope.target == QueryTarget.Discussions

    fun change(next: ItemFilter) = onPerform(ListingAction.Filter(next))
    FilterBar {
        MenuFilter(
            filter.state,
            default = ItemState.Open,
            states,
            name = "State",
            onChange = { change(filter.copy(state = it)) },
            defaultLabel = states.first { it.value == ItemState.Open }.label,
        )
        if (isDiscussion) {
            PickFilter(
                filter.category,
                listing.categories,
                name = "Category",
                label = { it.name },
                onFind = { onPerform(ListingAction.FindCategories(it)) },
                onChange = { change(filter.copy(category = it)) },
            ) { CategoryName(it, Modifier.weight(1f), OctavoTheme.type.label) }
        }
        PersonFilter(filter.author, listing.people, "Author", onPerform) { change(filter.copy(author = it)) }
        if (hasAssignee) {
            PersonFilter(filter.assignee, listing.people, "Assignee", onPerform) { change(filter.copy(assignee = it)) }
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
            ItemOrder.entries.filter { it != ItemOrder.Upvotes || isDiscussion }.map { MenuChoice(it, it.label) },
            name = "Sort",
            description = "Sort",
            onChange = { change(filter.copy(order = it)) },
            defaultLabel = ItemOrder.Updated.label,
        )
    }
}

/** 書いた人や担当者を、かかわる人から 1 人選ぶ */
@Composable
private fun PersonFilter(
    value: ActorChoice?,
    people: Choices<ActorChoice>,
    name: String,
    onPerform: (ListingAction) -> Unit,
    onChange: (ActorChoice?) -> Unit,
) = PickFilter(
    value,
    people,
    name,
    label = { it.actor.name },
    onFind = { onPerform(ListingAction.FindPeople(it)) },
    onChange,
) {
    Avatar(it.actor)
    PersonLabel(it.actor, it.name, Modifier.weight(1f))
}
