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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.KeepItemVisible
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ToggleChip
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.post.ActivityBar
import dev.clomie.octavo.core.post.CommentField
import dev.clomie.octavo.core.post.CommentsFilter
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberArrival
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkAction
import dev.clomie.octavo.core.talk.TalkItem
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.talk.isTargetOf
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.core.timeline.arranged
import dev.clomie.octavo.core.timeline.rowsWith
import dev.clomie.octavo.core.timeline.timelineItems
import kotlin.time.Instant

/** アクティビティのタブの絞り込み。どちらも選んでいなければ、会話のほかに、コミットなどの出来事も並べる */
internal enum class TalkFilter { Comments, Unresolved }

/** アクティビティのタブの、見ている位置と絞り込み */
@Stable
internal class PullActivityState(
    val lazy: LazyListState,
    filter: MutableState<TalkFilter?>,
) {
    var filter by filter
        private set

    /** 選んでいる [filter] をもう一度押すと、絞り込みをやめる */
    fun toggle(filter: TalkFilter) = show(filter.takeIf { it != this.filter })

    fun show(filter: TalkFilter?) {
        this.filter = filter
        keepTop()
    }

    /** 並べるものか順を変えたときは、先頭から見せる */
    fun keepTop() = lazy.requestScrollToItem(0)

    /** 最後に書き込みがあった会話を見せる */
    suspend fun showNewest(order: ActivityOrder) =
        lazy.animateScrollToItem(if (order == ActivityOrder.NewestFirst) 0 else lazy.layoutInfo.totalItemsCount - 1)

    companion object {
        /** 一覧の中での、初めの会話の番号。前に、絞り込みの行を置く */
        const val FIRST = 1
    }
}

@Composable
internal fun rememberPullActivityState(): PullActivityState {
    val lazy = rememberLazyListState()
    val filter = rememberSaveable { mutableStateOf<TalkFilter?>(null) }
    return remember(lazy, filter) { PullActivityState(lazy, filter) }
}

/**
 * 新しい文を送るときに呼ぶ関数を返す。文が加わると、その会話を見せる。
 *
 * 絞り込んでいないときの会話は、返信しても元の所に残るため、送らない。
 */
@Composable
internal fun PullActivityState.rememberSending(
    talks: TalkUiState,
    order: ActivityOrder,
    writing: Writing,
): () -> Unit {
    val newest =
        talks.talks
            .orEmpty()
            .flatMap { it.posts }
            .maxByOrNull { it.createdAt }
    val onArrive = rememberArrival(newest?.reactions?.subjectId) { showNewest(order) }
    return { if (filter != null || writing.to == Recipient.Whole) onArrive() }
}

/** アクティビティのタブ。会話と、コミットやラベルの付け外しなどの出来事を並べる。その下に、コメントを書く欄を置く */
@Composable
internal fun PullActivity(
    activity: PullActivityState,
    ref: PullRequestRef,
    talks: TalkUiState,
    timeline: TimelineUiState,
    timelineActions: TimelineActions,
    writing: Writing,
    onOpenDiff: (DiffPlace) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val filter = activity.filter
    val shown =
        talks
            .of(filter)
            .orEmpty()
            .asReversed()
            .arranged(timeline.order)
    // 返信のたびにコミットとの前後が変わらないように、会話は、書き始めた日時の所に置く
    val rows =
        remember(timeline, talks.talks) {
            timeline.rowsWith(talks.talks.orEmpty(), idOf = { it.id }, startOf = { it.posts.first().createdAt })
        }
    val isTarget = { talk: Talk -> talk.isTargetOf(writing.to) }
    val target = if (filter == null) rows.indexOf(isTarget) else shown.indexOfFirst(isTarget)
    KeepItemVisible(activity.lazy, if (target < 0) target else PullActivityState.FIRST + target)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = activity.lazy,
            contentPadding = PaddingValues(bottom = 12.dp),
            modifier = Modifier.weight(1f),
        ) {
            item(key = "filters", contentType = "filters") {
                ActivityBar(
                    timeline.order,
                    onArrange = { order ->
                        timelineActions.onArrange(order)
                        activity.keepTop()
                    },
                ) { TalkFilters(talks, filter, activity::toggle) }
            }
            val item: @Composable (Talk) -> Unit = { talk ->
                Column {
                    TalkItem(
                        talk,
                        onOpenDiff = { onOpenDiff(DiffPlace(it)) },
                        writing::start,
                        onPerform,
                        actions,
                        now,
                        Modifier.padding(horizontal = ScreenEdge),
                    )
                    HorizontalDivider(color = OctavoTheme.colors.line)
                }
            }
            if (filter == null) {
                val rowActions = timelineActions.openingCommits { onOpenDiff(DiffPlace(commit = it)) }
                timelineItems(rows, ref, now, rowActions, item)
            } else {
                items(shown, key = { it.id }, contentType = { "talk" }) { item(it) }
            }
        }
        if (writing.to == null) CommentField(onClick = { writing.start(Recipient.Whole) })
    }
}

private fun TalkUiState.of(filter: TalkFilter?): List<Talk>? =
    when (filter) {
        null -> null
        TalkFilter.Comments -> talks
        TalkFilter.Unresolved -> unresolved
    }

@Composable
private fun TalkFilters(
    talks: TalkUiState,
    filter: TalkFilter?,
    onToggle: (TalkFilter) -> Unit,
) {
    val colors = OctavoTheme.colors
    val unresolved = talks.unresolved?.size
    CommentsFilter(talks.talks?.size, filter == TalkFilter.Comments, onToggle = { onToggle(TalkFilter.Comments) })
    ToggleChip(
        "Unresolved",
        unresolved,
        filter == TalkFilter.Unresolved,
        onToggle = { onToggle(TalkFilter.Unresolved) },
        glyph = Glyph.Talk,
        glyphTint =
            when (unresolved) {
                null -> colors.subtle
                0 -> colors.added
                else -> colors.removed
            },
    )
}
