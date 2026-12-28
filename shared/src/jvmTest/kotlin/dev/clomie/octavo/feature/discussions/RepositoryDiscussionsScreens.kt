package dev.clomie.octavo.feature.discussions

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.discussion.DiscussionStatus
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemListing
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.QueryResult
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.query.QueryScope
import dev.clomie.octavo.core.query.QueryTarget
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class RepositoryDiscussionsScreens {
    @Test
    fun loaded() = render("repository-discussions", items)

    @Test
    fun light() = render("repository-discussions-light", items, darkTheme = false)

    /** 閉じたものは、理由を印で見分ける */
    @Test
    fun all() = render("repository-discussions-all", items + closed, ItemFilter(ItemState.All))

    @Test
    fun choosingState() = render("repository-discussions-states", items) { tap("Open", isFirst = true) }

    @Test
    fun choosingCategory() = render("repository-discussions-categories", items) { tap("Category") }

    @Test
    fun empty() =
        render("repository-discussions-empty", emptyList(), ItemFilter(ItemState.Unanswered, category = questions))

    /** 書いている間は、一覧を隠す。カテゴリを選ぶまで、作るボタンを押せない */
    @Test
    fun writing() = render("repository-discussions-new", items, draft = draft)

    @Test
    fun choosing() = render("repository-discussions-new-ready", items, draft = draft.copy(category = ideas.id))

    private fun render(
        name: String,
        items: List<DiscussionItem>,
        filter: ItemFilter = ItemFilter(),
        /** 書いている Discussion */
        draft: DiscussionDraft? = null,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        RepositoryDiscussionsScreen(
            RepositoryDiscussionsUiState(
                ItemListing(
                    filter,
                    QueryResult(PagedList(items, nextPage = null)),
                    categories = Choices(listOf(announcements, ideas, polls, questions), isSearching = false),
                    scope = QueryScope(QueryTarget.Discussions),
                ),
            ),
            NewDiscussionUiState(
                draft ?: DiscussionDraft(REPOSITORY),
                categories = listOf(ideas, polls, questions, announcements),
            ),
            isWriting = draft != null,
            onPerform = {},
            onRefresh = {},
            onPerformNewDiscussion = {},
            onWrite = {},
            onOpen = {},
            now = now,
        )
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val announcements = DiscussionCategory("news", "Announcements", "📣", isAnswerable = false)
    private val ideas = DiscussionCategory("ideas", "Ideas", "💡", isAnswerable = false)
    private val polls = DiscussionCategory("polls", "Polls", "🗳️", isAnswerable = false)
    private val questions = DiscussionCategory("qa", "Q&A", "🙏", isAnswerable = true)
    private val draft = DiscussionDraft(REPOSITORY, "差分の色を、色の見分けにくい人にも分かるようにしたい", "赤と緑の代わりに、線の太さでも分けられますか？")
    private val look = Label("1", "見た目", LabelColor.parse("a2eeef"))

    private val items =
        listOf(
            item(57, "行番号が、折り返した行でずれないようにするには？", "hana-k", questions, 5.hours, 4, 2, true, listOf(look)),
            item(61, "差分の色を、色の見分けにくい人にも分かるようにしたい", "nagi-s", ideas, 9.hours, 12, 6),
            item(60, "通知を、曜日と時刻で止められますか？", "ren-m", questions, 1.days, comments = 1),
            item(48, "行番号は、初めから見せるほうがよい？", "hana-k", polls, 3.days, 7, 3),
        )

    private val closed =
        listOf(
            item(44, "差分を、横に並べて見られますか？", "ren-m", questions, 9.days, 2, 4, true, closedAs = CloseReason.Resolved),
            item(31, "0.4 で、配色を選べるようにしました", "toga4", announcements, 20.days, 9, closedAs = CloseReason.Outdated),
            item(29, "通知を止めたい", "nagi-s", ideas, 30.days, closedAs = CloseReason.Duplicate),
        )

    private fun item(
        number: Int,
        title: String,
        author: String,
        category: DiscussionCategory,
        age: Duration,
        upvotes: Int = 1,
        comments: Int = 0,
        isAnswered: Boolean = false,
        labels: List<Label> = emptyList(),
        closedAs: CloseReason? = null,
    ) = DiscussionItem(
        "$number",
        DiscussionRef("toga4", "octavo", number),
        Actor("toga4", avatarUrl = null, isPerson = true),
        title,
        Actor(author, avatarUrl = null, isPerson = true),
        category,
        DiscussionStatus(closedAs, isAnswered, category.isAnswerable),
        upvotes,
        comments,
        now - age,
        labels,
    )

    private companion object {
        val REPOSITORY = RepositoryRef("toga4", "octavo")
    }
}
