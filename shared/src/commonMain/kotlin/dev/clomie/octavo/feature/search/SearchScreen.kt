package dev.clomie.octavo.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.SearchField
import dev.clomie.octavo.core.design.Segment
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TopBar
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.query.QueryHighlight
import dev.clomie.octavo.core.query.QueryScope
import dev.clomie.octavo.core.query.QuerySuggestions
import dev.clomie.octavo.core.query.UnsupportedNotice
import dev.clomie.octavo.core.query.withoutUnfinished
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.time.Clock

@Composable
fun SearchRoute(
    viewModel: SearchViewModel,
    /** 初めに見せる種類 */
    kind: SearchKind,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (SearchKind, SearchRequest) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SearchScreen(state, kind, viewModel::perform, onBack, modifier, content = content)
}

/**
 * GitHub の全体か、1 つのリポジトリの中を検索する。
 *
 * 言葉を書くまでは、前に検索した言葉を並べる。探した後は、見ている種類で見つけたものを [content] で描く。
 * 書いている間は、見ている種類で使える条件を、キーボードの上に並べる。
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    kind: SearchKind,
    onPerform: (SearchAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()),
    content: @Composable (SearchKind, SearchRequest) -> Unit,
) {
    val field = rememberTextFieldState(state.words)
    var selected by rememberSaveable { mutableStateOf(kind) }
    var isWriting by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val request = state.request
    val onSearch = { words: String ->
        // キーボードで、見つけたものを隠さない
        if (words.withoutUnfinished().isNotBlank()) focus.clearFocus()
        onPerform(SearchAction.Search(words))
    }
    val currentOnPerform by rememberUpdatedState(onPerform)
    val isEmpty = field.text.isEmpty()
    LaunchedEffect(Unit) {
        // 端末がアプリを終了させた後に開き直すと、欄に書いた言葉だけが戻る
        if (request == null && !isEmpty) currentOnPerform(SearchAction.Search(field.text.toString()))
    }
    LaunchedEffect(isEmpty) {
        // 書き直している間に、前の言葉で見つけたものを見せない
        if (isEmpty && request != null) currentOnPerform(SearchAction.Search(""))
    }
    // 範囲を変えると、並べる種類が変わる。見ていた種類が残っていれば、そのまま見せる
    val shown = selected.takeIf { it in state.kinds } ?: state.kinds.first()
    val scope = QueryScope(shown.target, state.scope)
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        SearchHeader(field, scope, onSearch, onBack, Modifier.onFocusChanged { isWriting = it.hasFocus })
        state.repository?.let { repository ->
            SegmentedChoice(
                listOf(Segment(true, repository.name, Glyph.Repository), Segment(false, "All of GitHub")),
                state.isInRepository,
                onSelect = { onPerform(SearchAction.SetScope(it)) },
                Modifier.padding(horizontal = ScreenEdge, vertical = 4.dp),
            )
        }
        FoundTabs(state.kinds, shown, onSelect = { selected = it }, Modifier.weight(1f)) { tab ->
            if (request == null || isEmpty) {
                state.progress.error?.let { ErrorRow(it, onRetry = null) }
                RecentList(
                    state.recent,
                    onSelect = {
                        field.setTextAndPlaceCursorAtEnd(it)
                        onSearch(it)
                    },
                    onForget = { onPerform(SearchAction.Forget(it)) },
                )
            } else {
                UnsupportedNotice(request.words, QueryScope(tab.target, state.scope))
                content(tab, request)
            }
        }
        if (isWriting) {
            QuerySuggestions(
                field,
                scope,
                state.values,
                today,
                onFind = { values, word -> onPerform(SearchAction.FindValues(values, word)) },
            )
        }
    }
}

/** 戻るボタンと検索欄 */
@Composable
private fun SearchHeader(
    field: TextFieldState,
    scope: QueryScope,
    onSearch: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    // 見つけたものを開いて戻ってきたときは、キーボードで一覧を隠さない
    LaunchedEffect(Unit) { if (field.text.isEmpty()) focus.requestFocus() }
    TopBar(
        onBack,
        buttons = {
            if (field.text.isNotEmpty()) {
                GlyphButton(
                    Glyph.Close,
                    "Clear",
                    onClick = {
                        field.clearText()
                        focus.requestFocus()
                    },
                )
            }
        },
    ) {
        SearchField(
            field,
            hint = "Search ${scope.repository ?: "GitHub"}",
            modifier.weight(1f).focusRequester(focus),
            onSearch = { onSearch(field.text.toString()) },
            look = QueryHighlight(scope, OctavoTheme.colors),
        )
    }
}

/** 探すものの種類のタブ */
@Composable
private fun FoundTabs(
    kinds: List<SearchKind>,
    selected: SearchKind,
    onSelect: (SearchKind) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (SearchKind) -> Unit,
) = Column(modifier) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    key(kinds) {
        val tabs = rememberTabPagerState(kinds, selected)
        LaunchedEffect(tabs.settled) { currentOnSelect(tabs.settled) }
        TabStrip(
            tabs = kinds.map { TabItem(it, it.label, count = null) },
            state = tabs,
            modifier = Modifier.padding(horizontal = ScreenEdge),
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
        TabPager(tabs, Modifier.weight(1f)) { Column { content(it) } }
    }
}

/** 前に検索した言葉。押すと、もう一度探す */
@Composable
private fun RecentList(
    words: List<String>,
    onSelect: (String) -> Unit,
    onForget: (String) -> Unit,
) = LazyColumn(Modifier.fillMaxSize()) {
    items(words, key = { it }) { word ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .animateItem()
                    .clickable(role = Role.Button) { onSelect(word) }
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(start = ScreenEdge, end = 4.dp),
        ) {
            GlyphIcon(Glyph.History, null, size = 15.dp, tint = OctavoTheme.colors.subtle)
            Text(
                word,
                style = OctavoTheme.type.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            GlyphButton(
                Glyph.Close,
                "Remove $word",
                onClick = { onForget(word) },
                glyphSize = 14.dp,
                tint = OctavoTheme.colors.subtle,
            )
        }
    }
}
