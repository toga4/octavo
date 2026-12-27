package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineRows
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.core.timeline.arranged
import dev.clomie.octavo.core.timeline.rowsWith
import dev.clomie.octavo.core.timeline.timelineItems
import kotlin.time.Instant

/** アクティビティのタブに並べる会話 */
internal class TalkListing(
    /** 出来事と、その間に挟んだ会話。絞り込んでいれば null */
    val rows: TimelineRows<Talk>?,
    /** 並べる順の会話 */
    val talks: List<Talk>,
) {
    /** 一覧の中での、[predicate] に合う会話の番号。無ければ負 */
    fun indexOf(predicate: (Talk) -> Boolean): Int {
        val index = rows?.indexOf(predicate) ?: talks.indexOfFirst(predicate)
        return if (index < 0) index else PullActivityState.FIRST + index
    }
}

@Composable
internal fun rememberTalkListing(
    filter: TalkFilter?,
    talks: TalkUiState,
    timeline: TimelineUiState,
): TalkListing =
    remember(filter, talks.talks, talks.unresolved, timeline) {
        val shown =
            when (filter) {
                // 返信のたびにコミットとの前後が変わらないように、会話は、書き始めた日時の所に置く
                null -> {
                    val rows =
                        timeline.rowsWith(
                            talks.talks.orEmpty(),
                            idOf = { it.id },
                            startOf = { it.posts.first().createdAt },
                        )
                    return@remember TalkListing(rows, rows.posts)
                }

                TalkFilter.Comments -> {
                    talks.talks
                }

                TalkFilter.Unresolved -> {
                    talks.unresolved
                }
            }
        TalkListing(rows = null, shown.orEmpty().asReversed().arranged(timeline.order))
    }

/** 会話を並べる。絞り込んでいなければ、その間に出来事も並べる */
internal fun LazyListScope.talkItems(
    listing: TalkListing,
    current: ItemRef,
    now: Instant,
    actions: TimelineActions,
    talk: @Composable (Talk) -> Unit,
) {
    if (listing.rows == null) {
        items(listing.talks, key = { it.id }, contentType = { "talk" }) { talk(it) }
    } else {
        timelineItems(listing.rows, current, now, actions, talk)
    }
}
