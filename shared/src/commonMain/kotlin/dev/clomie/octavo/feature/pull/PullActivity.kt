package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ToggleChip
import dev.clomie.octavo.core.diff.DiffPlace
import dev.clomie.octavo.core.find.FindControl
import dev.clomie.octavo.core.find.FindMover
import dev.clomie.octavo.core.find.findMoverSpaceAtEdge
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.SearchedList
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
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
    /** 会話の中を探す操作を、上のバーに渡す */
    holdFind: @Composable (FindControl) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) {
    val listing = rememberTalkListing(activity.filter, talks, timeline)
    KeepItemVisible(activity.lazy, listing.indexOf { it.isTargetOf(writing.to) })
    val search =
        rememberMarkdownSearch(
            listing.talks.map { talk -> FindableItem(talk.id, talk.posts.map { it.body }) },
            "Find in conversations",
            actions,
            SearchedList(activity.lazy) { key -> listing.indexOf { it.id == key } },
        )
    holdFind(search.control)
    val isFinding = search.isOpen && writing.to == null
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = activity.lazy,
                contentPadding = PaddingValues(bottom = if (isFinding) findMoverSpaceAtEdge() else 12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "filters", contentType = "filters") {
                    ActivityBar(
                        timeline.order,
                        onArrange = { order ->
                            timelineActions.onArrange(order)
                            activity.keepTop()
                        },
                    ) { TalkFilters(talks, activity.filter, activity::toggle) }
                }
                val rowActions = timelineActions.openingCommits { onOpenDiff(DiffPlace(commit = it)) }
                talkItems(listing, ref, now, rowActions) { talk ->
                    TalkRow(talk, onOpenDiff, writing, onPerform, search.actions, now)
                }
                val isReading = timeline.activities == null || talks.talks == null
                if (isReading && timeline.error == null && talks.progress.error == null) {
                    item(key = "loading") { LoadingRow() }
                }
            }
            if (isFinding) FindMover(search.control)
        }
        if (writing.to == null && !isFinding) CommentField(onClick = { writing.start(Recipient.Whole) })
    }
}

/** 1 つの会話と、次の項目との境 */
@Composable
private fun TalkRow(
    talk: Talk,
    onOpenDiff: (DiffPlace) -> Unit,
    writing: Writing,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    now: Instant,
) = Column {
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
