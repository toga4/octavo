package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import dev.clomie.octavo.core.design.TitleBar
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.FindButton
import dev.clomie.octavo.core.item.ItemMenu
import dev.clomie.octavo.core.markdown.FindableItem
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownSearch
import dev.clomie.octavo.core.markdown.SearchedList
import dev.clomie.octavo.core.markdown.rememberMarkdownSearch
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.timeline.TimelineRows

/** 本文とコメントの中の検索 */
@Composable
internal fun rememberIssueSearch(
    state: IssueUiState,
    list: LazyListState,
    rows: TimelineRows<Post>,
    /** 出来事を隠し、コメントだけを並べている */
    showsComments: Boolean,
    actions: MarkdownActions,
): MarkdownSearch {
    val issue = state.issue
    val comments = state.timeline.comments
    val body = issue?.let { FindableItem(ISSUE, listOf(it.body.body)) }
    val indexOf = { key: Any ->
        val index = if (showsComments) comments.indexOfFirst { it.id == key } else rows.indexOf { it.id == key }
        when {
            key == ISSUE -> 0
            issue == null || index < 0 -> -1
            else -> issue.commentsHeader + 1 + index
        }
    }
    return rememberMarkdownSearch(
        listOfNotNull(body) + comments.map { FindableItem(it.id, listOf(it.body)) },
        "Find in issue",
        actions,
        SearchedList(list, indexOf),
        hasMore = state.timeline.list?.nextPage != null,
    )
}

/** 場所と、Issue の全体でできる操作。本文の中を探している間は、検索欄に替える */
@Composable
internal fun IssueBar(
    state: IssueUiState,
    search: MarkdownSearch,
    isFinding: Boolean,
    onBack: () -> Unit,
    /** 題名と本文を直す。直せなければ null */
    onEdit: (() -> Unit)?,
    onOpenRepository: () -> Unit,
    onShare: (SharedLink) -> Unit,
    onPerform: (IssueAction) -> Unit,
) {
    if (isFinding) {
        FindBar(search.control)
    } else {
        TitleBar(
            state.ref,
            state.issue?.title,
            onBack,
            onEdit,
            onOpenRepository,
            onShare,
            more = {
                state.issue?.let { issue -> ItemMenu(issue.controls, { onPerform(IssueAction.Control(it)) }) }
            },
        ) { if (state.issue != null) FindButton(search.control) }
    }
}
