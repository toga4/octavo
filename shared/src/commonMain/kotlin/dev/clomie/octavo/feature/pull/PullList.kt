package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.KeepItemVisible
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.post.CommentsHeader
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkItem
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.talk.isTargetOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** 見せる会話の範囲 */
internal enum class TalkRange { All, Unresolved }

/** 概要の画面の、見ている位置と、見せる会話の範囲 */
@Stable
internal class PullListState(
    val lazy: LazyListState,
    range: MutableState<TalkRange>,
    private val scope: CoroutineScope,
) {
    var range by range
        private set

    /** 会話の途中まで送っていれば、範囲を切り替えたときに、会話の先頭へ戻す */
    fun select(range: TalkRange) {
        this.range = range
        if (lazy.firstVisibleItemIndex >= HEADER) lazy.requestScrollToItem(HEADER)
    }

    fun showTop() {
        scope.launch { lazy.animateScrollToItem(0) }
    }

    fun showAllTalks() {
        range = TalkRange.All
        scope.launch { showTalks() }
    }

    fun showUnresolvedTalks() {
        range = TalkRange.Unresolved
        scope.launch { showTalks() }
    }

    suspend fun showTalks() = lazy.animateScrollToItem(HEADER)

    companion object {
        /** 一覧の中での、会話の見出しの番号。前には、題名から本文までを 1 つの項目にして置く */
        const val HEADER = 1
    }
}

@Composable
internal fun rememberPullListState(): PullListState {
    val lazy = rememberLazyListState()
    val range = rememberSaveable { mutableStateOf(TalkRange.All) }
    val scope = rememberCoroutineScope()
    return remember(lazy, range, scope) { PullListState(lazy, range, scope) }
}

/** 題名から本文まで ([top]) の下に、会話を続けて並べる */
@Composable
internal fun PullList(
    list: PullListState,
    pull: Pull?,
    talks: TalkUiState,
    writing: Writing,
    onOpenDiff: (DiffPosition) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    top: @Composable (Pull) -> Unit,
) {
    val shown = talks.of(list.range).orEmpty()
    val target = shown.indexOfFirst { it.isTargetOf(writing.to) }
    KeepItemVisible(list.lazy, if (target < 0) target else PullListState.HEADER + 1 + target)
    LazyColumn(state = list.lazy, contentPadding = PaddingValues(bottom = 12.dp), modifier = Modifier.fillMaxSize()) {
        if (pull == null) return@LazyColumn
        item(key = "top", contentType = "top") { top(pull) }
        stickyHeader(key = "talks", contentType = "talks") {
            CommentsHeader(onWrite = { writing.start(Recipient.Whole) }) { TalkTabs(talks, list) }
        }
        items(shown, key = { it.id }, contentType = { "talk" }) { talk ->
            Column {
                TalkItem(
                    talk,
                    onOpenDiff,
                    writing::start,
                    onPerform,
                    actions,
                    now,
                    Modifier.padding(horizontal = 14.dp),
                )
                HorizontalDivider(color = OctavoTheme.colors.line)
            }
        }
    }
}

private fun TalkUiState.of(range: TalkRange): List<Talk>? =
    when (range) {
        TalkRange.All -> talks
        TalkRange.Unresolved -> unresolved
    }

@Composable
private fun TalkTabs(
    talks: TalkUiState,
    list: PullListState,
) {
    val colors = OctavoTheme.colors
    val unresolved = talks.unresolved?.size
    val tint =
        when (unresolved) {
            null -> colors.subtle
            0 -> colors.added
            else -> colors.removed
        }
    TabStrip(
        tabs =
            listOf(
                TabItem(TalkRange.All, "すべて", talks.talks?.size, Glyph.Talk, colors.subtle),
                TabItem(TalkRange.Unresolved, "未解決", unresolved, Glyph.Talk, tint),
            ),
        selected = list.range,
        onSelect = list::select,
    )
}
