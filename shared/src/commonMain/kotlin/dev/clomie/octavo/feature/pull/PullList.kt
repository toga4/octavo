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
import dev.clomie.octavo.core.post.rememberArrival
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkItem
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.talk.isTargetOf
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.core.timeline.rowsWith
import dev.clomie.octavo.core.timeline.timelineItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** 本文の下に見せるもの。[All] は、会話のほかに、コミットなどの出来事も含む */
internal enum class TalkRange { All, Comments, Unresolved }

/** 概要の画面の、見ている位置と、本文の下に見せるもの */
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

    fun showComments() {
        range = TalkRange.Comments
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

/**
 * 新しい文を送るときに呼ぶ関数を返す。文が加わると、いちばん上に来た会話を見せる。
 *
 * 「すべて」の会話は、返信しても元の所に残るため、送らない。
 */
@Composable
internal fun PullListState.rememberSending(
    talks: TalkUiState,
    writing: Writing,
): () -> Unit {
    val onArrive = rememberArrival(talks.talks.orEmpty().sumOf { it.posts.size }) { showTalks() }
    return { if (range != TalkRange.All || writing.to == Recipient.Whole) onArrive() }
}

/** 題名から本文まで ([top]) の下に、会話を続けて並べる */
@Composable
internal fun PullList(
    list: PullListState,
    pull: Pull?,
    talks: TalkUiState,
    timeline: TimelineUiState,
    timelineActions: TimelineActions,
    writing: Writing,
    onOpenDiff: (DiffPosition) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
    top: @Composable (Pull) -> Unit,
) {
    val shown = talks.of(list.range).orEmpty()
    // 返信のたびにコミットとの前後が変わらないように、会話は、書き始めた日時の所に置く
    val rows =
        remember(timeline, talks.talks) {
            timeline.rowsWith(talks.talks.orEmpty(), idOf = { it.id }, startOf = { it.posts.first().createdAt })
        }
    val isTarget = { talk: Talk -> talk.isTargetOf(writing.to) }
    val target = if (list.range == TalkRange.All) rows.indexOf(isTarget) else shown.indexOfFirst(isTarget)
    KeepItemVisible(list.lazy, if (target < 0) target else PullListState.HEADER + 1 + target)
    LazyColumn(state = list.lazy, contentPadding = PaddingValues(bottom = 12.dp), modifier = Modifier.fillMaxSize()) {
        if (pull == null) return@LazyColumn
        item(key = "top", contentType = "top") { top(pull) }
        stickyHeader(key = "talks", contentType = "talks") {
            CommentsHeader(onWrite = { writing.start(Recipient.Whole) }) { TalkTabs(talks, list) }
        }
        val item: @Composable (Talk) -> Unit = { talk ->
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
        if (list.range == TalkRange.All) {
            timelineItems(rows, pull.ref, now, timelineActions, item)
        } else {
            items(shown, key = { it.id }, contentType = { "talk" }) { item(it) }
        }
    }
}

private fun TalkUiState.of(range: TalkRange): List<Talk>? =
    when (range) {
        TalkRange.All -> null
        TalkRange.Comments -> talks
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
                TabItem(TalkRange.All, "すべて", count = null),
                TabItem(TalkRange.Comments, "コメント", talks.talks?.size, Glyph.Talk, colors.subtle),
                TabItem(TalkRange.Unresolved, "未解決", unresolved, Glyph.Talk, tint),
            ),
        selected = list.range,
        onSelect = list::select,
    )
}
