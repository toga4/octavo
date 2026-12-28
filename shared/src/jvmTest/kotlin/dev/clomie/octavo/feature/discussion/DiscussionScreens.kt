package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.ArrangedList
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class DiscussionScreens {
    /** 答えに選ばれた返事を、本文のすぐ下にも見せる */
    @Test
    fun answered() = render("discussion-answered", state(answered))

    @Test
    fun light() = render("discussion-light", state(answered), darkTheme = false)

    @Test
    fun poll() =
        render(
            "discussion-poll",
            state(
                answered.copy(
                    title = "行番号は、初めから見せるほうがよい？",
                    category = polls,
                    answer = null,
                    poll =
                        Poll(
                            "行番号の初めの見せ方",
                            listOf(
                                PollOption("on", "見せる", 14, isMine = true),
                                PollOption("off", "隠す", 5, isMine = false),
                            ),
                            canVote = false,
                        ),
                    commentCount = 0,
                ),
                emptyList(),
            ),
        )

    @Test
    fun closed() = render("discussion-closed", state(answered.copy(closedAs = CloseReason.Outdated, answer = null)))

    /** 返事を書いている */
    @Test
    fun replying() = render("discussion-reply", state(answered.copy(answer = null))) { tap("Reply") }

    /** 自分が立てたものなので、閉じる・答えに選ぶ・消すことができる */
    @Test
    fun closing() = render("discussion-menu", state(own)) { tap("Answered") }

    @Test
    fun choosingAnswer() = render("discussion-more", state(own.copy(answer = null))) { press(x = 390f, y = 465f) }

    @Test
    fun choosingCategory() = render("discussion-category", state(own)) { tap("Choose category") }

    /** 選んだだけでは送らず、ボタンを押せるようにする */
    @Test
    fun voting() =
        render(
            "discussion-voting",
            state(
                own.copy(
                    title = "行番号は、初めから見せるほうがよい？",
                    category = polls,
                    answer = null,
                    poll =
                        Poll(
                            "行番号の初めの見せ方",
                            listOf(
                                PollOption("on", "見せる", 13, isMine = false),
                                PollOption("off", "隠す", 5, isMine = false),
                            ),
                            canVote = true,
                        ),
                ),
                emptyList(),
            ),
        ) { tap("見せる") }

    /** リンクが指す返事の位置で開く */
    @Test
    fun linked() = render("discussion-linked", state(answered), anchor = ItemAnchor("discussioncomment-left"))

    /** 本文の下に見せる答えは、コメントの一覧にある元の文と同じなので、数に入れない */
    @Test
    fun finding() =
        render("discussion-find", state(answered)) {
            tap("Find in discussion")
            type("桁の数")
        }

    /** 一覧から開いて、まだ読み終えていない */
    @Test
    fun opening() =
        render(
            "discussion-opening",
            DiscussionUiState(
                answered.ref,
                comments = ArrangedList(ActivityOrder.OldestFirst),
                progress = Progress(isLoading = true),
                knownTitle = answered.title,
            ),
        )

    private fun render(
        name: String,
        state: DiscussionUiState,
        darkTheme: Boolean = true,
        anchor: ItemAnchor? = null,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        DiscussionScreen(
            state,
            onRefresh = {},
            onPerform = {},
            onBack = {},
            onOpenRepository = {},
            onOpenLabel = {},
            onShare = {},
            markdownActions(),
            anchor = rememberAnchorState(anchor),
            now = now,
        )
    }

    private fun state(
        discussion: Discussion,
        comments: List<DiscussionComment> = this.comments,
    ) = DiscussionUiState(
        discussion.ref,
        discussion,
        ArrangedList(ActivityOrder.OldestFirst, PagedList(comments, nextPage = null)),
        choices = DiscussionChoices(categories = Choices(listOf(ideas, polls, questions), isSearching = false)),
    )

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val ideas = DiscussionCategory("ideas", "Ideas", "💡", isAnswerable = false)
    private val polls = DiscussionCategory("polls", "Polls", "🗳️", isAnswerable = false)
    private val questions = DiscussionCategory("qa", "Q&A", "🙏", isAnswerable = true)

    private val best = post("best", "ren-m", 20.hours, "<p>桁の数に合わせて幅を決めると、ずれません。</p>", hearts = 3)

    private val comments =
        listOf(
            DiscussionComment(
                "first",
                post("first", "nagi-s", 2.days, "<p>どの画面で起きますか？</p>"),
                replies =
                    listOf(
                        DiscussionComment(
                            "own",
                            post("own", "hana-k", 1.days, "<p>差分の画面です。</p>", isMine = true),
                            canSetAnswer = true,
                            upvotes = Upvotes(1, isMine = false, canVote = true),
                        ),
                        DiscussionComment(
                            "best",
                            best,
                            isAnswer = true,
                            canSetAnswer = true,
                            upvotes = Upvotes(6, isMine = true, canVote = true),
                        ),
                    ),
            ),
            DiscussionComment(
                "gone",
                post = null,
                replies = listOf(DiscussionComment("left", post("left", "nagi-s", 5.hours, "<p>こちらでも試しました。</p>"))),
            ),
        )

    private val answered =
        Discussion(
            id = "discussion",
            ref = DiscussionRef("toga4", "octavo", 57),
            title = "行番号が、折り返した行でずれないようにするには？",
            body =
                post(
                    "discussion",
                    "hana-k",
                    3.days,
                    "<p>長い行を折り返すと、<code>1000</code> 行を超えた所から、行番号が 1 文字分ずれます。</p>" +
                        "<p>幅を決めているのはどこでしょうか？</p>",
                    isMine = true,
                    hearts = 2,
                ),
            category = questions,
            labels = listOf(Label("look", "見た目", LabelColor.parse("a2eeef"))),
            answer = DiscussionComment("best", best, isAnswer = true),
            upvotes = Upvotes(4, isMine = false, canVote = true),
            commentCount = 2,
        )
    private val own =
        answered.copy(
            permissions =
                DiscussionPermissions(
                    canSetCategory = true,
                    canSetLabels = true,
                    canClose = true,
                    canDelete = true,
                ),
        )

    private fun post(
        id: String,
        author: String,
        age: Duration,
        html: String,
        isMine: Boolean = false,
        hearts: Int = 0,
    ) = Post(
        Actor(author, avatarUrl = null, isPerson = true),
        now - age,
        readMarkdown(html),
        Reactions(
            id,
            listOf(Reaction(ReactionKind.Heart, hearts, isMine = false)).filter { it.count > 0 },
            canReact = true,
        ),
        editableBody = EditableBody(EditableBody.Kind.DiscussionComment, id).takeIf { isMine },
        deletable = DeletableComment(DeletableComment.Kind.Discussion, id).takeIf { isMine },
        isMine = isMine,
        anchor = "discussioncomment-$id",
    )
}
