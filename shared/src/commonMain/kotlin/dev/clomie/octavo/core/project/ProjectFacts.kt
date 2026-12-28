package dev.clomie.octavo.core.project

import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.label.LabelChip
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.EditableFact
import dev.clomie.octavo.core.pick.FactEditor
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.pickFact

/** 題名の下に並べる、入っている Project。1 つの Project を 1 行にし、値の一覧は、押してから見せる */
fun projectFacts(
    projects: ItemProjects,
    choices: Choices<ProjectTarget>,
    onPerform: (ItemProjectsAction) -> Unit,
): List<EditableFact> = projects.entries.map { entryFact(it, onPerform) } + addProjectFact(projects, choices, onPerform)

private fun entryFact(
    entry: ProjectEntry,
    onPerform: (ItemProjectsAction) -> Unit,
) = EditableFact(
    Glyph.Table,
    entry.project.title,
    hasLine = true,
    FactEditor(isSingle = true) { onClose, modifier ->
        EntryMenu(
            entry,
            onPerform = { onPerform(ItemProjectsAction.Change(it)) },
            onClose,
            modifier,
            opensProject = true,
        )
    },
    showsName = true,
    key = entry.project.id,
) {
    if (entry.isArchived) {
        Text("Archived", style = OctavoTheme.type.body, color = OctavoTheme.colors.faint)
    } else {
        entry.status?.options?.forEach { LabelChip(it.name, it.color) }
    }
}

/** 「Add」から選ぶ、まだ入っていない Project。外すと値が消えるため、選び直して外せるようにはしない */
private fun addProjectFact(
    projects: ItemProjects,
    choices: Choices<ProjectTarget>,
    onPerform: (ItemProjectsAction) -> Unit,
): EditableFact {
    val joined = projects.entries.map { it.project.id }
    return pickFact(
        Glyph.Table,
        "Project",
        hasLine = false,
        Pick(
            picked = emptyList(),
            choices.copy(items = choices.items.filter { it.id !in joined }),
            onFind = { onPerform(ItemProjectsAction.Find(it)) },
            onPick = { onPerform(ItemProjectsAction.Add(it)) },
            isSingle = true,
        ),
        item = {
            Text(
                it.title,
                style = OctavoTheme.type.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${it.ref.owner} #${it.ref.number}",
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
                maxLines = 1,
            )
        },
    )
}
