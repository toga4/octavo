package dev.clomie.octavo.feature.project

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.project.ProjectField
import dev.clomie.octavo.core.project.ProjectValue
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ProjectGroupsTest {
    private val todo = FieldOption("todo", "Todo")
    private val doing = FieldOption("doing", "In progress")
    private val done = FieldOption("done", "Done")
    private val status = ProjectField("status", "Status", ProjectField.Type.Select, listOf(todo, doing, done))
    private val points = ProjectField("points", "Points")
    private val sprint = ProjectField("sprint", "Sprint")
    private val people = ProjectField("people", "Assignees")

    private val items =
        listOf(
            item("a", status to selected(done), points to number(10.0)),
            item("b", points to number(2.0)),
            item("c", status to selected(todo)),
            item("d", status to selected(todo), points to number(2.5)),
        )

    @Test
    fun keepsOrderOfProjectWithoutSort() = assertEquals(listOf("a", "b", "c", "d"), sorted())

    /** 数は文字ではなく大きさで、選択肢は名前ではなく候補の順で比べる。値の無いものは、どちらの向きでも後ろに置く */
    @Test
    fun sortsByValue() {
        assertEquals(listOf("b", "d", "a", "c"), sorted(ProjectSort(points, isDescending = false)))
        assertEquals(listOf("a", "d", "b", "c"), sorted(ProjectSort(points, isDescending = true)))
        assertEquals(listOf("c", "d", "a", "b"), sorted(ProjectSort(status, isDescending = false)))
    }

    @Test
    fun prefersFirstSort() =
        assertEquals(
            listOf("d", "c", "a", "b"),
            sorted(ProjectSort(status, isDescending = false), ProjectSort(points, isDescending = true)),
        )

    @Test
    fun groupsInOrderOfOptions() {
        assertEquals(
            listOf("Todo" to listOf("c", "d"), "Done" to listOf("a"), "No Status" to listOf("b")),
            items.groupedBy(status, keepsEmpty = false).toNames(),
        )
        assertEquals(
            listOf("Todo", "In progress", "Done", "No Status"),
            items.groupedBy(status, keepsEmpty = true).map { it.name },
        )
        assertEquals(listOf(todo, done, null), items.groupedBy(status, keepsEmpty = false).map { it.option })
    }

    /** 名前が同じでも、一覧の中で見分けられる。見分けられないと、画面を描くときに落ちる */
    @Test
    fun separatesOptionsWithSameName() {
        val none = todo.copy(id = "none", name = "No Status")
        val field = status.copy(options = listOf(todo, todo.copy(id = "todo-2"), none))
        val groups = listOf(item("a")).groupedBy(field, keepsEmpty = true)

        assertEquals(listOf("Todo", "Todo", "No Status", "No Status"), groups.map { it.name })
        assertEquals(4, groups.distinctBy { it.id }.size)
    }

    /** 期間は、名前ではなく始まる日の順に並べる */
    @Test
    fun groupsByOtherValues() {
        val planned =
            listOf(
                item("a", sprint to iteration("Sprint 10", "2026-03-01"), people to person("hana-k")),
                item("b", sprint to iteration("Sprint 9", "2026-02-15"), people to person("aoi-s")),
                item("c", sprint to iteration("Sprint 10", "2026-03-01"), people to person("hana-k")),
            )

        assertEquals(
            listOf("Sprint 9" to listOf("b"), "Sprint 10" to listOf("a", "c")),
            planned.groupedBy(sprint, keepsEmpty = true).toNames(),
        )
        assertEquals(
            listOf("aoi-s" to listOf("b"), "hana-k" to listOf("a", "c")),
            planned.groupedBy(people, keepsEmpty = true).toNames(),
        )
    }

    private fun sorted(vararg sorts: ProjectSort) =
        items.arranged(ProjectView(1, "View 1", ProjectView.Layout.Table, sorts = sorts.toList())).map { it.id }

    private fun List<ProjectGroup>.toNames() = map { group -> group.name to group.items.map { it.id } }

    private fun item(
        id: String,
        vararg values: Pair<ProjectField, ProjectValue>,
    ) = ProjectItem(
        id,
        ProjectItem.Content.Draft(id, id),
        Instant.parse("2026-01-01T00:00:00Z"),
        values.associate { (field, value) -> field.id to value },
    )

    private fun selected(option: FieldOption) = ProjectValue.Plain(FieldValue.Selected(listOf(option)))

    private fun number(value: Double) = ProjectValue.Plain(FieldValue.Number(value))

    private fun iteration(
        title: String,
        start: String,
    ) = ProjectValue.Iteration(title, title, LocalDate.parse(start), days = 14)

    private fun person(name: String) = ProjectValue.People(listOf(Actor(name, avatarUrl = null, isPerson = true)))
}
