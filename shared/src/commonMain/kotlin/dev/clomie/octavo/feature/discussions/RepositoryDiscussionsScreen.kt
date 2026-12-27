package dev.clomie.octavo.feature.discussions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.discussion.CategoryName
import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionStatus
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.listing.AuthorMark
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.FilteredList
import dev.clomie.octavo.core.listing.ItemRow
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.ListingAction
import dev.clomie.octavo.core.post.NewItemLayout
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun RepositoryDiscussionsRoute(
    viewModel: RepositoryDiscussionsViewModel,
    newDiscussionViewModel: NewDiscussionViewModel,
    onOpen: (DiscussionRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val newDiscussion by newDiscussionViewModel.state.collectAsStateWithLifecycle()
    var isWriting by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    RepositoryDiscussionsScreen(
        state,
        newDiscussion,
        isWriting,
        viewModel::perform,
        onRefresh = { viewModel.refresh(byUser = true) },
        newDiscussionViewModel::perform,
        onWrite = { isWriting = it },
        onOpen,
        modifier,
    )
}

/** 1 つのリポジトリの Discussion を、条件で絞って並べる */
@Composable
fun RepositoryDiscussionsScreen(
    state: RepositoryDiscussionsUiState,
    newDiscussion: NewDiscussionUiState,
    /** 新しい Discussion を書いている */
    isWriting: Boolean,
    onPerform: (ListingAction) -> Unit,
    onRefresh: () -> Unit,
    onPerformNewDiscussion: (NewDiscussionAction) -> Unit,
    onWrite: (Boolean) -> Unit,
    onOpen: (DiscussionRef) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = NewItemLayout(
    newDiscussion.created,
    isWriting,
    onWrite,
    onOpen = {
        onPerformNewDiscussion(NewDiscussionAction.Opened)
        onOpen(it)
    },
    editor = { size, inner ->
        NewDiscussionEditor(newDiscussion, size, onPerformNewDiscussion, onClose = { onWrite(false) }, inner)
    },
    modifier,
) {
    FilteredList(
        state.listing,
        state.progress,
        noun = "discussions",
        glyph = Glyph.Talk,
        states = DiscussionStates,
        onPerform,
        onRefresh,
        action = { GlyphButton(Glyph.Add, "New discussion", onClick = { onWrite(true) }, strokeWidth = 2.2f) },
    ) { item -> DiscussionRow(item, now, onClick = { onOpen(item.ref) }) }
}

@Composable
private fun DiscussionRow(
    item: DiscussionItem,
    now: Instant,
    onClick: () -> Unit,
) = ItemRow(
    look = item.status.look(OctavoTheme.colors),
    title = item.title,
    label = "#${item.ref.number}",
    time = item.updatedAt,
    now = now,
    onClick = onClick,
    labels = item.labels,
) {
    // 場所が足りないときは、違う数に見えないように、後ろの数ではなく、カテゴリの名前を省く
    CategoryName(
        item.category,
        Modifier.weight(1f, fill = false),
        OctavoTheme.type.meta,
        OctavoTheme.colors.subtle,
    )
    AuthorMark(item.author)
    // 書いた人は、初めから自分の Discussion に賛成している
    if (item.upvotes > 1) CountMark(Glyph.ArrowUp, "Upvotes: ${item.upvotes}", "${item.upvotes}")
    if (item.comments > 0) CountMark(Glyph.Talk, "Comments: ${item.comments}", "${item.comments}")
}

private val DiscussionStates =
    listOf(
        choice(ItemState.Open, "Open", DiscussionStatus(null, isAnswered = false, isAnswerable = false)),
        choice(ItemState.Unanswered, "Unanswered", DiscussionStatus(null, isAnswered = false, isAnswerable = true)),
        choice(ItemState.Answered, "Answered", DiscussionStatus(null, isAnswered = true, isAnswerable = true)),
        choice(
            ItemState.Closed,
            "Closed",
            DiscussionStatus(CloseReason.Resolved, isAnswered = false, isAnswerable = false),
        ),
        MenuChoice(ItemState.All, "All", startsGroup = true),
    )

private fun choice(
    value: ItemState,
    label: String,
    status: DiscussionStatus,
) = MenuChoice(value, label) {
    val look = status.look(OctavoTheme.colors)
    GlyphIcon(look.glyph, null, size = 15.dp, tint = look.color, strokeWidth = 2.4f)
}
