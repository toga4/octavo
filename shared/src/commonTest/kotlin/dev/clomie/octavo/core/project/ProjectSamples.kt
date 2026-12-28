package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.label.LabelColor
import kotlinx.datetime.LocalDate

/** 2 つの Project に入っている見本。2 つ目は、しまってある */
internal val sampleProjects =
    ItemProjects(
        listOf(
            ProjectEntry(
                "item-1",
                ProjectTarget("project-1", ProjectRef("toga4", isOrganization = false, 4), "差分の見せ方", canUpdate = true),
                definitions =
                    listOf(
                        ProjectField("title", "Title"),
                        ProjectField(
                            "status",
                            "Status",
                            ProjectField.Type.Select,
                            listOf(
                                FieldOption("todo", "Todo", LabelColor.named("GREEN")),
                                FieldOption("doing", "In progress", LabelColor.named("YELLOW")),
                                FieldOption("done", "Done", LabelColor.named("PURPLE")),
                            ),
                        ),
                        ProjectField("points", "Points", ProjectField.Type.Number),
                        ProjectField("sprint", "Sprint", ProjectField.Type.Iteration, iterations = sprints),
                        ProjectField("due", "Due", ProjectField.Type.Date),
                    ),
                values =
                    mapOf(
                        "status" to
                            ProjectValue.Plain(
                                FieldValue.Selected(
                                    listOf(FieldOption("doing", "In progress", LabelColor.named("YELLOW"))),
                                ),
                            ),
                        "points" to ProjectValue.Plain(FieldValue.Number(3.0)),
                        "sprint" to sprints.first(),
                    ),
            ),
            ProjectEntry(
                "item-2",
                ProjectTarget("project-2", ProjectRef("nagi", isOrganization = true, 2), "次に出す版", canUpdate = true),
                isArchived = true,
            ),
        ),
    )

private val sprints
    get() =
        listOf(
            ProjectValue.Iteration("s1", "Sprint 1", LocalDate(2026, 1, 5), days = 14),
            ProjectValue.Iteration("s2", "Sprint 2", LocalDate(2026, 1, 19), days = 14),
        )
