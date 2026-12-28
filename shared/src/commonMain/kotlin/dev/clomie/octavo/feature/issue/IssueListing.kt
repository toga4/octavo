package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.AnchorTarget
import dev.clomie.octavo.core.anchor.rememberSeekingIn
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.timeline.TimelineRows

/** 本文の下に並べるものと、見ている位置 */
internal class IssueListing(
    val lazy: LazyListState,
    /** コメントと出来事 */
    val rows: TimelineRows<Post>,
    /** 出来事を隠し、コメントだけを並べる */
    val showsComments: Boolean,
    val onToggleComments: () -> Unit,
    /** リンクが指すものを探している。見つけるまで、題名だけを見せる */
    val isSeeking: Boolean,
) {
    /** まだ中身を見せない。読み込みの印は、題名に重ならないように下に置く */
    fun showsOnlyTitle(state: IssueUiState): Boolean = state.showsOnlyTitle || (state.issue != null && isSeeking)
}

/** [anchor] が指すものは、[onReadMore] で続きを読みながら探す */
@Composable
internal fun rememberIssueListing(
    state: IssueUiState,
    anchor: AnchorState,
    onReadMore: () -> Unit,
): IssueListing {
    val lazy = rememberLazyListState()
    val rows = remember(state.timeline) { state.timeline.rows() }
    var showsComments by rememberSaveable { mutableStateOf(false) }
    val hasFailed = state.progress.error != null
    val isSeeking =
        anchor.rememberSeekingIn(
            state.timeline.list,
            lazy,
            target = anchor.sought?.let { state.targetOf(it, rows) },
            hasFailed,
            onReadMore,
            onFind = { showsComments = false },
            isResolving = state.issue == null,
        )
    return IssueListing(
        lazy,
        rows,
        // リンクが指すものを探す間は、隠している出来事も並べる
        showsComments = showsComments && (anchor.sought == null || hasFailed),
        onToggleComments = { showsComments = !showsComments },
        isSeeking,
    )
}

/** 一覧の中での、[anchor] が指すコメントか出来事。無ければ null */
private fun IssueUiState.targetOf(
    anchor: ItemAnchor,
    rows: TimelineRows<Post>,
): AnchorTarget? {
    val target = rows.targetOf(anchor) { listOf(it) } ?: return null
    return issue?.let { target.copy(index = it.commentsHeader + 1 + target.index) }
}
