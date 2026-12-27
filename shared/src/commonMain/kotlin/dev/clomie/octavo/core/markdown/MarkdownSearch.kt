package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.Dp
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.find.CoverBottom
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.FindMoverSpace
import dev.clomie.octavo.core.find.FindScroll
import dev.clomie.octavo.core.find.Finder
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.find.Hit
import dev.clomie.octavo.core.find.ListItem
import dev.clomie.octavo.core.find.ShowFound
import dev.clomie.octavo.core.find.rememberFindControl
import dev.clomie.octavo.core.find.rememberFindScroll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn

/** 画面の本文の中の検索 */
@Stable
class MarkdownSearch internal constructor(
    /** 上のバーと右下のボタンに渡す操作 */
    val control: FindControl,
    /** 探す本文に渡す操作。見つけた言葉に色を付け、そこまで送る。数に入れない本文には、元の操作を渡す */
    val actions: MarkdownActions,
) {
    val isOpen: Boolean get() = control.finding.isOpen
}

/** 探す本文を並べた一覧 */
class SearchedList(
    val state: LazyListState,
    /** [FindableItem.key] の項目の、一覧の中での番号。無ければ負 */
    val indexOf: (key: Any) -> Int,
)

/**
 * [items] の本文の中を探す。
 *
 * 参照の題名や、描けなかった数式のように、見せる文字を画面の側だけが知っている所がある。
 * そのため、ほかの検索と違い、ViewModel ではなく画面の側で探す。
 */
@Composable
fun rememberMarkdownSearch(
    items: List<FindableItem>,
    hint: String,
    actions: MarkdownActions,
    /** 本文を一覧に並べていなければ null */
    list: SearchedList? = null,
    /** まだ読んでいない本文がある */
    hasMore: Boolean = false,
    /** 一覧に並べていない本文の、下の端で隠れる高さ */
    covered: Dp = FindMoverSpace,
): MarkdownSearch {
    val finding = rememberSaveable(stateSaver = FindingSaver) { mutableStateOf(Finding<MarkdownPlace>()) }
    val scroll = rememberFindScroll()
    val scope = rememberCoroutineScope()
    val currentList by rememberUpdatedState(list)
    val searcher = remember(actions) { Searcher(scope, actions, finding, scroll, list = { currentList }) }
    val colors = OctavoTheme.colors
    val currentItems by rememberUpdatedState(items)
    if (finding.value.isOpen) {
        LaunchedEffect(searcher, colors) { searcher.follow({ currentItems }, colors) }
    }
    if (list == null) {
        CoverBottom(scroll, covered)
    } else {
        ShowFound(finding.value, scroll, list.state) {
            val item =
                finding.value.shown
                    ?.place
                    ?.item
            item?.let { ListItem(list.indexOf(it), it) }?.takeIf { it.index >= 0 }
        }
    }
    val control = rememberFindControl(finding.value, hint, hasMore, searcher.finder::perform)
    return remember(control, searcher) { MarkdownSearch(control, searcher.actions) }
}

/** 見えている文を集めて探す */
private class Searcher(
    scope: CoroutineScope,
    private val source: MarkdownActions,
    finding: MutableState<Finding<MarkdownPlace>>,
    scroll: FindScroll,
    private val list: () -> SearchedList?,
) {
    private val find = MarkdownFind(finding, scroll)

    /** 本文に渡す操作 */
    val actions = source.with(find)

    /** 見えている文。まだ集めていなければ null */
    private val texts = MutableStateFlow<List<FindableText>?>(null)
    val finder =
        Finder(
            scope,
            source.computation,
            find = { word -> texts.filterNotNull().first().flatMap { it.search(word) } },
            current = finding::value,
            update = { change -> finding.value = change(finding.value) },
            firstOf = ::firstVisible,
        )

    /** 見えている文を集め、題名や数式の結果が届いて変わるたびに探し直す */
    suspend fun follow(
        items: () -> List<FindableItem>,
        colors: OctavoColors,
    ) = snapshotFlow { items().texts(source, colors) }
        .distinctUntilChanged { before, after -> before.isSameAs(after) }
        .flowOn(source.computation)
        .collect {
            texts.value = it
            finder.refresh()
        }

    /** 見えている最初の文か、その後ろにある、最初の 1 つ */
    private fun firstVisible(hits: List<Hit<MarkdownPlace>>): Int =
        hits.indexOfFirst(isVisibleOrBelow(hits)).coerceAtLeast(0)

    private fun isVisibleOrBelow(hits: List<Hit<MarkdownPlace>>): (Hit<MarkdownPlace>) -> Boolean {
        val all = texts.value.orEmpty()
        val visible = find.visible()
        val first = all.indexOfFirst { text -> visible.any { it === text.place.spans } }
        if (first >= 0) {
            val rest = all.drop(first).mapTo(mutableSetOf()) { it.place }
            return { it.place in rest }
        }
        // 出来事だけが見えているときのように、見えている文が無ければ、一覧の項目の順で決める
        val list = list() ?: return { true }
        val below =
            hits
                .mapTo(mutableSetOf()) { it.place.item }
                .filterTo(mutableSetOf()) { list.indexOf(it) >= list.state.firstVisibleItemIndex }
        return { it.place.item in below }
    }
}

private fun List<FindableText>.isSameAs(others: List<FindableText>): Boolean =
    size == others.size && zip(others).all { (mine, other) -> mine.isSameAs(other) }

/** 別の画面から戻ったときに、同じ言葉で探し直し、同じ番号の所を見せる */
private val FindingSaver =
    listSaver<Finding<MarkdownPlace>, Any?>(
        save = { listOf(it.word, it.current, it.serial) },
        restore = { (word, current, serial) ->
            Finding(word as String?, current = current as Int, serial = serial as Int)
        },
    )
