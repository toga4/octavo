package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.anchor.rememberAnchorState
import dev.clomie.octavo.core.artifact.sampleArtifacts
import dev.clomie.octavo.core.attribute.Assignee
import dev.clomie.octavo.core.attribute.AttributeChoices
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.attribute.IssueType
import dev.clomie.octavo.core.attribute.Milestone
import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.item.LockReason
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.project.sampleProjects
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.ActivityKind
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineEntry
import dev.clomie.octavo.core.timeline.TimelineSamples
import dev.clomie.octavo.core.timeline.timelineOf
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import dev.clomie.octavo.core.issue.IssueStatus.Stage as Step

class IssueScreens {
    private val priorities =
        listOf("High" to "RED", "Medium" to "YELLOW", "Low" to "GRAY").map { (name, color) ->
            FieldOption(name, name, LabelColor.named(color))
        }

    @Test
    fun open() = render("issue-open", issue)

    @Test
    fun light() = render("issue-light", issue, darkTheme = false)

    /** 題名・本文・コメントのうち、本文とコメントの中を探している */
    @Test
    fun finding() = render("issue-find", issue, interact = ::find)

    @Test
    fun findingLight() = render("issue-find-light", issue, darkTheme = false, interact = ::find)

    private fun find(stage: Stage) {
        stage.tap("Find in issue")
        stage.type("見出し")
    }

    @Test
    fun menu() =
        render("issue-menu", issue) {
            tap("In progress", isFirst = true)
        }

    @Test
    fun pickingLabels() =
        render("issue-pick-labels", issue) {
            tap("Choose labels")
        }

    @Test
    fun pickingOriginal() =
        render("issue-pick-original", issue) {
            tap("In progress", isFirst = true)
            tap("Duplicate")
        }

    @Test
    fun duplicate() = render("issue-duplicate", issue.copy(status = statuses.last(), duplicateOf = originals.first()))

    /** 本文を読み、コメントを読んでいる途中 */
    @Test
    fun readingComments() = render("issue-reading", issue.copy(subIssues = emptyList()), timeline = IssueTimeline())

    /** 値の無い属性は行を並べず、「Add」から選ぶ */
    @Test
    fun withoutAttributes() = render("issue-without-attributes", empty)

    @Test
    fun adding() =
        render("issue-adding", empty) {
            tap("Add")
        }

    @Test
    fun artifacts() = render("issue-artifacts", issue.copy(artifacts = sampleArtifacts(issue.ref)))

    /** 閉じるのを待っている Issue は赤くする。同じ関係が多ければ、初めの数件だけを並べる */
    @Test
    fun relations() =
        render(
            "issue-relations",
            issue.copy(blockedBy = originals.drop(2), blocking = List(6) { originals[1].copy(id = "$it") }),
        )

    /** 1 つ目の sub-issue を長押しし、2 つ目の下まで引いている */
    @Test
    fun movingSubIssue() =
        render("issue-moving", empty) {
            down(SUB_ISSUE_X, SUB_ISSUE_Y)
            advance(LONG_PRESS_MILLIS)
            for (distance in 1..MOVED) {
                move(SUB_ISSUE_X, SUB_ISSUE_Y + distance)
                advance(1)
            }
            advance(LONG_PRESS_MILLIS)
        }

    /** 固定してロックした Issue には、日時の右に印を付ける。作者の名前が長くても、日付と印は省かない */
    @Test
    fun pinnedAndLocked() =
        render(
            "issue-locked",
            issue.copy(
                body = issue.body.copy(author = longNamed, createdAt = now - 300.days),
                controls = issue.controls.copy(isPinned = true, isLocked = true, lockReason = LockReason.Resolved),
            ),
        )

    /** 時刻を押すと、詳しい日時を見せる。名前の長い人のコメントでも、日付とボタンは省かない */
    @Test
    fun exactTime() =
        render(
            "issue-time",
            issue.copy(subIssues = emptyList()),
            timeline =
                shownTimeline.copy(
                    list =
                        PagedList(
                            listOf(
                                post("2", longNamed, 9.days, "件数で形が変わると、読みにくくなります。").copy(isPending = true),
                                post("1", me, 300.days, "結果が 1 件だけのファイルにも、見出しを付けますか?")
                                    .copy(author = longNamed),
                            ).map { TimelineEntry.Said(it) },
                            nextPage = null,
                        ),
                ),
        ) { tap("on Jan 1") }

    @Test
    fun more() = render("issue-more", issue) { tap("More") }

    /** 押すと何が起きるかを見せ、もう一度押して消す */
    @Test
    fun deleting() =
        render("issue-delete", issue) {
            tap("More")
            tap("Delete issue")
        }

    @Test
    fun choosingTarget() =
        render("issue-transfer", issue) {
            tap("More")
            tap("Transfer issue")
        }

    @Test
    fun transferring() =
        render("issue-transfer-confirm", issue) {
            tap("More")
            tap("Transfer issue")
            tap("toga4/sample-api")
        }

    @Test
    fun locking() =
        render("issue-lock", issue) {
            tap("More")
            tap("Lock conversation")
        }

    /** PR の本文でつながったものには鍵を付ける */
    @Test
    fun linkingPull() =
        render("issue-adding-pull", issue) {
            tap("Add")
            tap("Pull requests")
        }

    @Test
    fun fields() = render("issue-fields", withFields)

    @Test
    fun projects() = render("issue-projects", withProjects)

    @Test
    fun openingProject() = render("issue-project-menu", withProjects) { tap("Choose 差分の見せ方") }

    @Test
    fun openingProjectLight() =
        render("issue-project-menu-light", withProjects, darkTheme = false) { tap("Choose 差分の見せ方") }

    @Test
    fun choosingSprint() =
        render("issue-project-sprint", withProjects) {
            tap("Choose 差分の見せ方")
            tap("Sprint")
        }

    @Test
    fun removingFromProject() =
        render("issue-project-remove", withProjects) {
            tap("Choose 差分の見せ方")
            tap("Remove from project")
        }

    @Test
    fun choosingProject() =
        render("issue-project-add", issue) {
            tap("Add")
            tap("Project")
        }

    @Test
    fun writingNumber() = render("issue-field-number", withFields) { tap("Choose estimate") }

    @Test
    fun choosingDate() = render("issue-field-date", withFields) { tap("Choose start date") }

    @Test
    fun choosingDateLight() =
        render("issue-field-date-light", withFields, darkTheme = false) { tap("Choose start date") }

    @Test
    fun addingType() =
        render("issue-adding-type", empty) {
            tap("Add")
            tap("Type")
        }

    /** 古い順に、出来事の間にコメントを挟む */
    @Test
    fun timeline() =
        render(
            "issue-timeline",
            issue.copy(parent = null, pulls = emptyList(), subIssues = emptyList()),
            timeline =
                IssueTimeline(
                    ActivityOrder.OldestFirst,
                    PagedList(
                        timelineOf(TimelineSamples.inIssue, comments, idOf = { it.id }, startOf = { it.createdAt }),
                        nextPage = null,
                    ),
                ),
        )

    /** リンクが指す出来事とコメントの位置で開く */
    @Test
    fun linked() {
        val entries =
            timelineOf(TimelineSamples.inIssue, comments, idOf = { it.id }, startOf = { it.createdAt })
        val timeline = IssueTimeline(ActivityOrder.OldestFirst, PagedList(entries, nextPage = null))
        val renamed = TimelineSamples.inIssue.first { it.changes.single().kind == ActivityKind.Renamed }
        render("issue-linked-event", issue, timeline = timeline, anchor = ItemAnchor(renamed.id))
        render("issue-linked", issue, timeline = timeline, anchor = ItemAnchor("issuecomment-${comments.last().id}"))
    }

    /** 担当者・ラベル・親・PR・sub-issue・コメントが無く、変えることもできない Issue */
    @Test
    fun plain() =
        render(
            "issue-plain",
            issue.copy(
                body = issue.body.copy(editableBody = null, reactions = Reactions("0", emptyList(), canReact = false)),
                status = IssueStatus.of("CLOSED", "NOT_PLANNED"),
                statusChoices = emptyList(),
                attributes = Attributes(),
                parent = null,
                pulls = emptyList(),
                subIssues = emptyList(),
            ),
            timeline = IssueTimeline(list = PagedList(emptyList(), nextPage = null)),
        )

    /** 一覧から開いて、まだ読み終えていない */
    @Test
    fun opening() = render("issue-opening", null, title = "長い行が読みにくい")

    private fun render(
        name: String,
        issue: Issue?,
        darkTheme: Boolean = true,
        title: String? = null,
        timeline: IssueTimeline = shownTimeline,
        anchor: ItemAnchor? = null,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        IssueScreen(
            state =
                IssueUiState(
                    issue?.ref ?: IssueRef("toga4", "octavo", 38),
                    issue,
                    timeline,
                    progress = Progress(isLoading = issue == null),
                    knownTitle = title,
                    attributeChoices =
                        AttributeChoices(
                            labels = Choices(labels, isSearching = false),
                            types = Choices(types, isSearching = false),
                        ),
                    issueChoices = Choices(originals, isSearching = false),
                    pullChoices = Choices(pulls, isSearching = false),
                    targetChoices = Choices(targets, isSearching = false),
                ),
            timelineActions =
                TimelineActions(
                    onRetry = {},
                    onArrange = {},
                    onOpenItem = {},
                    onOpenLabel = {},
                    onOpenCode = {},
                ),
            onRefresh = {},
            onPerform = {},
            onBack = {},
            onOpenRepository = {},
            onOpen = {},
            onOpenArtifact = {},
            onShare = {},
            actions =
                markdownActions(),
            anchor = rememberAnchorState(anchor),
            now = now,
        )
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val ren = Actor("ren-m", avatarUrl = null, isPerson = true)
    private val me = Actor("toga4", avatarUrl = null, isPerson = true)
    private val longNamed = Actor("an-author-with-a-very-long-name-to-shorten", avatarUrl = null, isPerson = true)

    private val statuses =
        listOf(
            IssueStatus("1", "Draft", Step.Draft),
            IssueStatus("2", "Backlog", Step.Backlog),
            IssueStatus("3", "Todo", Step.Planned),
            IssueStatus("4", "In progress", Step.Started),
            IssueStatus("5", "In review", Step.Finishing),
            IssueStatus("6", "Done", Step.Completed),
            IssueStatus("7", "Not planned", Step.Dropped),
            IssueStatus("8", "Duplicate", Step.Duplicate),
        )

    private val originals =
        listOf(
            child(IssueRef("toga4", "octavo", 58), "検索の結果が、どのファイルのものか分からない", statuses[2]),
            child(IssueRef("toga4", "octavo", 60), "検索を速くする", statuses[3]),
            child(IssueRef("toga4", "octavo", 44), "検索の結果を並べ替えて、更新したファイルを上に出せるようにする", statuses[1]),
            child(IssueRef("toga4", "octavo", 39), "検索で、前に打った言葉を選べるようにする", statuses[5]),
        )

    private val labels =
        listOf(
            Label("1", "enhancement", LabelColor.parse("a2eeef"), "新しい機能"),
            Label("2", "ui", LabelColor.parse("d4c5f9")),
            Label("3", "bug", LabelColor.parse("d73a4a"), "動きが仕様と違う"),
            Label("4", "とても長い名前のラベルを付けたとき", LabelColor.parse("0e8a16"), "説明も長いため、途中から省いて 1 行に収める"),
        )

    /** organization が決めた項目。文の項目だけ、まだ値が無い */
    private val withProjects by lazy { issue.copy(projects = sampleProjects) }

    private val withFields get() =
        issue.copy(
            fields =
                IssueFields(
                    listOf(
                        Field(
                            "priority",
                            "Priority",
                            Field.Kind.Select(priorities, isMultiple = false),
                            FieldValue.Selected(priorities.take(1)),
                        ),
                        Field("estimate", "Estimate", Field.Kind.Number, FieldValue.Number(3.0)),
                        Field(
                            "start",
                            "Start date",
                            Field.Kind.Date,
                            FieldValue.Date(LocalDate(2026, 1, 20)),
                        ),
                        Field("team", "Team", Field.Kind.Text),
                    ),
                    canSet = true,
                ),
        )

    private val targets =
        listOf("sample-api", "design-notes").map { TransferTarget(it, RepositoryRef("toga4", it)) }

    private val pulls =
        listOf(
            RelatedPull(
                "81",
                PullRequestRef("toga4", "octavo", 81),
                "検索の結果に見出しを付ける",
                PullState.Open,
                isLinkedByText = true,
            ),
            RelatedPull("79", PullRequestRef("toga4", "octavo", 79), "検索の結果を、ファイルごとに読む", PullState.Draft),
            RelatedPull("74", PullRequestRef("toga4", "octavo", 74), "検索の入力欄を足す", PullState.Merged),
        )

    private val types =
        listOf(
            IssueType("1", "Task", LabelColor.parse("9a6700"), "まとまった作業の 1 つ"),
            IssueType("2", "Bug", LabelColor.parse("d1242f"), "動きが仕様と違う"),
            IssueType("3", "Feature", LabelColor.parse("0969da"), "新しい機能"),
        )

    private val issue =
        Issue(
            id = "issue",
            ref = IssueRef("toga4", "octavo", 77),
            title = "検索の結果を、開いたファイルごとにまとめる",
            body =
                post(
                    "0",
                    hana,
                    3.days,
                    "<p>同じファイルの結果が離れて並び、どのファイルに多いかが分からない。ファイルの見出しを付けて、結果をまとめる。</p>" +
                        "<ul>" +
                        task("見出しに、結果の数を出す", isDone = true) +
                        task("見出しを押すと、結果を畳む") +
                        task("並びは、差分のファイルと同じにする") +
                        "</ul>",
                    Reaction(ReactionKind.ThumbsUp, 2, isMine = true),
                ),
            status = statuses[3],
            statusChoices = statuses,
            duplicateOf = null,
            attributes =
                Attributes(
                    assignees = listOf(Assignee("me", me)),
                    canSetAssignees = true,
                    labels = labels.take(2),
                    canSetLabels = true,
                    milestone = Milestone("1", "検索を使いやすくする", LocalDate(2026, 1, 30)),
                    canSetMilestone = true,
                    type = types.last(),
                    canSetType = true,
                ),
            parent = child(IssueRef("toga4", "octavo", 26), "差分の画面から、語句を検索する", statuses[2]),
            pulls = pulls.take(1),
            canSetRelations = true,
            canSetPulls = true,
            canTransfer = true,
            canDelete = true,
            controls = ItemControls(isSubscribed = true, canSubscribe = true, canLock = true, canPin = true),
            subIssues =
                listOf(
                    child(IssueRef("toga4", "octavo", 82), "見出しの行を足す", statuses[5]),
                    child(IssueRef("toga4", "octavo", 83), "見出しで畳めるようにする", statuses[3]),
                    child(IssueRef("toga4", "sample-api", 9), "検索の API が、ファイルの順を返すようにする", statuses[1]),
                ),
        )

    private val comments =
        listOf(
            post("2", me, 2.hours, "付けます。件数で形が変わると、読みにくくなるためです。"),
            post("1", ren, 5.hours, "結果が 1 件だけのファイルにも、見出しを付けますか?"),
        )

    private val shownTimeline =
        IssueTimeline(list = PagedList(comments.map { TimelineEntry.Said(it) }, nextPage = null))

    /** 変えられるが、まだ値の無い Issue */
    private val empty =
        issue.copy(
            attributes =
                Attributes(canSetAssignees = true, canSetLabels = true, canSetMilestone = true, canSetType = true),
            parent = null,
            pulls = emptyList(),
        )

    private fun child(
        ref: IssueRef,
        title: String,
        status: IssueStatus,
    ) = RelatedIssue("${ref.number}", ref, title, status)

    private fun task(
        text: String,
        isDone: Boolean = false,
    ): String {
        val checked = if (isDone) " checked" else ""
        return """<li class="task-list-item"><input type="checkbox"$checked> $text</li>"""
    }

    private fun post(
        id: String,
        author: Actor,
        age: Duration,
        body: String,
        vararg reactions: Reaction,
    ) = Post(
        author,
        now - age,
        readMarkdown(body),
        Reactions(id, reactions.toList(), canReact = true),
        EditableBody(EditableBody.Kind.Comment, id),
        DeletableComment(DeletableComment.Kind.Whole, id).takeIf { author == me },
        isMine = author == me,
        anchor = "issuecomment-$id",
    )

    private companion object {
        /** 1 つ目の sub-issue の位置と、引く長さ */
        const val SUB_ISSUE_X = 120f
        const val SUB_ISSUE_Y = 385f
        const val MOVED = 40
        const val LONG_PRESS_MILLIS = 600L
    }
}
