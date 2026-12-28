package dev.clomie.octavo.feature.project

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.project.ProjectField
import dev.clomie.octavo.core.project.ProjectValue
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class ProjectScreens {
    @Test
    fun table() = render("project-table", 1)

    @Test
    fun tableLight() = render("project-table-light", 1, darkTheme = false)

    /** 列を 1 つずつ見せる。項目の無い列も並べる */
    @Test
    fun board() = render("project-board", 2)

    @Test
    fun boardNext() = render("project-board-next", 2) { tap("In progress 2") }

    @Test
    fun roadmap() = render("project-roadmap", 3)

    @Test
    fun choosingView() = render("project-views", 1) { tap("Backlog") }

    /** 初めの列が空なら、項目のある列から見せる */
    @Test
    fun boardWithEmptyColumn() = render("project-board-skipped", 2, shown = items.take(2))

    /** view が絞っているときは、合うものが無いことを伝える */
    @Test
    fun empty() = render("project-empty", 1, shown = emptyList())

    @Test
    fun choosingValue() = render("project-item-menu", 1) { press(x = 390f, y = 330f) }

    /** 下書きは、外すと消えることを確かめる */
    @Test
    fun deletingDraft() =
        render("project-item-delete", 1) {
            tap("Item actions", isFirst = true)
            tap("Delete draft")
        }

    /** 変えられない Project では、項目のメニューと、下書きを足すボタンを見せない */
    @Test
    fun readOnly() = render("project-read-only", 1, project = project.copy(canUpdate = false))

    @Test
    fun writingDraft() = render("project-draft-new", 2, newDraft = "色の名前を決める")

    @Test
    fun editingDraft() =
        render(
            "project-draft-edit",
            1,
            opened =
                OpenedSource(
                    EditableBody(EditableBody.Kind.ProjectDraft, "draft"),
                    SourceText("色を見分けにくい人の意見を聞く", "- 差分の赤と緑\n- 状態の印"),
                ),
        )

    @Test
    fun refreshing() = render("project-refreshing", 1, progress = Progress(isLoading = true))

    /** すべてを読み終えるまで、続きがあることを示す */
    @Test
    fun reading() = render("project-reading", 1, isComplete = false)

    private fun render(
        name: String,
        view: Int,
        project: Project = this.project,
        shown: List<ProjectItem> = items,
        isComplete: Boolean = true,
        progress: Progress = Progress(),
        /** 書いている下書きの題名 */
        newDraft: String? = null,
        opened: OpenedSource? = null,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        ProjectScreen(
            ProjectUiState(project.ref, project, view, ProjectItems(shown, isComplete), opened, progress = progress),
            NewDraftUiState(ProjectDraft(project.ref, newDraft.orEmpty())),
            isWriting = newDraft != null,
            onPerform = {},
            onPerformNewDraft = {},
            onWrite = {},
            onRefresh = {},
            onBack = {},
            onOpen = {},
            onShare = {},
            now = now,
        )
    }

    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val todo = FieldOption("todo", "Todo", LabelColor.named("GREEN"))
    private val doing = FieldOption("doing", "In progress", LabelColor.named("YELLOW"))
    private val done = FieldOption("done", "Done", LabelColor.named("PURPLE"))
    private val high = FieldOption("high", "High", LabelColor.named("RED"))
    private val status = ProjectField("status", "Status", ProjectField.Type.Select, listOf(todo, doing, done))
    private val priority = ProjectField("priority", "Priority", ProjectField.Type.Select, listOf(high))
    private val points = ProjectField("points", "Points", ProjectField.Type.Number)
    private val sprint = ProjectField("sprint", "Sprint", ProjectField.Type.Iteration)
    private val due = ProjectField("due", "Due", ProjectField.Type.Date)
    private val people = ProjectField("people", "Assignees")
    private val labels = ProjectField("labels", "Labels")
    private val fields = listOf(people, status, priority, points, sprint, labels)
    private val project =
        Project(
            "project",
            ProjectRef("toga4", isOrganization = false, 4),
            "差分の見せ方",
            isClosed = false,
            canUpdate = true,
            fields = fields + due,
            views =
                listOf(
                    ProjectView(1, "Backlog", ProjectView.Layout.Table, "is:open", fields, groupBy = status),
                    ProjectView(2, "Board", ProjectView.Layout.Board, fields = fields, columnBy = status),
                    ProjectView(
                        3,
                        "Roadmap",
                        ProjectView.Layout.Roadmap,
                        fields = listOf(due, sprint, status),
                        sorts = listOf(ProjectSort(due, isDescending = false)),
                    ),
                ),
        )
    private val items =
        listOf(
            item(
                "a",
                issue(57, "行番号の幅を、桁の数に合わせる"),
                3.hours,
                status to doing,
                priority to high,
                points to 3.0,
                people to "hana-k",
                due to 20,
            ),
            item(
                "b",
                pull(42, "長い行の見せ方を選べるようにする", PullState.Draft),
                5.hours,
                status to doing,
                labels to "見た目",
                people to "toga4",
            ),
            item(
                "c",
                ProjectItem.Content.Draft("draft", "色を見分けにくい人の意見を聞く"),
                1.days,
                status to todo,
                points to 1.5,
                due to 14,
            ),
            item("d", ProjectItem.Content.Hidden, 2.days, status to todo),
            item("e", issue(51, "行番号を、押しやすい大きさにする"), 4.days),
        )

    private fun item(
        id: String,
        content: ProjectItem.Content,
        age: Duration,
        vararg values: Pair<ProjectField, Any>,
    ) = ProjectItem(
        id,
        content,
        now - age,
        values.associate { (field, value) -> field.id to value.toValue(field) } + sprintOf(id),
    )

    /** 期間は、1 件だけに付ける */
    private fun sprintOf(id: String): Map<String, ProjectValue> =
        mapOf(sprint.id to ProjectValue.Iteration("s", "Sprint 2", LocalDate(2026, 1, 5), 14)).filter { id == "a" }

    private fun Any.toValue(field: ProjectField): ProjectValue =
        when {
            this is FieldOption -> ProjectValue.Plain(FieldValue.Selected(listOf(this)))
            this is Double -> ProjectValue.Plain(FieldValue.Number(this))
            this is Int -> ProjectValue.Plain(FieldValue.Date(LocalDate(2026, 1, this)))
            field == people -> ProjectValue.People(listOf(Actor("$this", avatarUrl = null, isPerson = true)))
            else -> ProjectValue.Labels(listOf(Label("$this", "$this", LabelColor.parse("a2eeef"))))
        }

    private fun issue(
        number: Int,
        title: String,
    ) = ProjectItem.Content.Issue(
        RelatedIssue("$number", IssueRef("toga4", "octavo", number), title, IssueStatus.of("OPEN", null)),
    )

    private fun pull(
        number: Int,
        title: String,
        state: PullState,
    ) = ProjectItem.Content.Pull(RelatedPull("$number", PullRequestRef("toga4", "octavo", number), title, state))
}
