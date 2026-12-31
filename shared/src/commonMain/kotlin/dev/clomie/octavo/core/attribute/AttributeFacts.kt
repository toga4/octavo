package dev.clomie.octavo.core.attribute

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.FactValue
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.label.ChipChoice
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelChip
import dev.clomie.octavo.core.label.labelsFact
import dev.clomie.octavo.core.pick.EditableFact
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.pickFact
import dev.clomie.octavo.core.pick.singlePick
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toFullDateText
import kotlinx.datetime.LocalDate

/** 題名の下に並べる、担当者・ラベル・種類・Milestone */
fun attributeFacts(
    attributes: Attributes,
    choices: AttributeChoices,
    onPerform: (AttributeAction) -> Unit,
    onOpenLabel: (Label) -> Unit,
): List<EditableFact> =
    listOf(
        assigneesFact(attributes, choices, onPerform),
        labelsFact(attributes.labels, labelPick(attributes, choices, onPerform), onOpenLabel),
        typeFact(attributes, choices, onPerform),
        milestoneFact(attributes, choices, onPerform),
    )

private fun assigneesFact(
    attributes: Attributes,
    choices: AttributeChoices,
    onPerform: (AttributeAction) -> Unit,
): EditableFact {
    val assignees = attributes.assignees
    val pick =
        Pick(
            picked = assignees,
            choices = choices.assignees,
            onFind = { onPerform(AttributeAction.FindAssignees(it)) },
            onPick = { person ->
                onPerform(AttributeAction.SetAssignee(person, isOn = assignees.none { it.id == person.id }))
            },
        )
    return pickFact(
        Glyph.Person,
        "Assignees",
        hasLine = assignees.isNotEmpty(),
        pick.takeIf { attributes.canSetAssignees },
        item = {
            Avatar(it.actor, size = 22.dp)
            PersonLabel(it.actor, it.name, Modifier.weight(1f))
        },
    ) { assignees.forEach { AssigneeName(it) } }
}

@Composable
private fun AssigneeName(assignee: Assignee) =
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(assignee.actor, size = 20.dp)
        FactValue(assignee.actor.name)
    }

private fun labelPick(
    attributes: Attributes,
    choices: AttributeChoices,
    onPerform: (AttributeAction) -> Unit,
): Pick<Label>? {
    if (!attributes.canSetLabels) return null
    return Pick(
        picked = attributes.labels,
        choices = choices.labels,
        onFind = { onPerform(AttributeAction.FindLabels) },
        onPick = { label ->
            onPerform(AttributeAction.SetLabel(label, isOn = attributes.labels.none { it.id == label.id }))
        },
    )
}

private fun typeFact(
    attributes: Attributes,
    choices: AttributeChoices,
    onPerform: (AttributeAction) -> Unit,
): EditableFact {
    val type = attributes.type
    val pick =
        singlePick(
            type,
            choices.types,
            onFind = { onPerform(AttributeAction.FindTypes) },
            onSet = { onPerform(AttributeAction.SetType(it)) },
        )
    return pickFact(
        Glyph.Shapes,
        "Type",
        hasLine = type != null,
        pick.takeIf { attributes.canSetType },
        item = { ChipChoice(it.name, it.color, it.description, Modifier.weight(1f)) },
    ) { if (type != null) LabelChip(type.name, type.color) }
}

private fun milestoneFact(
    attributes: Attributes,
    choices: AttributeChoices,
    onPerform: (AttributeAction) -> Unit,
): EditableFact {
    val milestone = attributes.milestone
    val pick =
        singlePick(
            milestone,
            choices.milestones,
            onFind = { onPerform(AttributeAction.FindMilestones) },
            onSet = { onPerform(AttributeAction.SetMilestone(it)) },
        )
    return pickFact(
        Glyph.Milestone,
        "Milestone",
        hasLine = milestone != null,
        pick.takeIf { attributes.canSetMilestone },
        item = {
            Text(
                it.title,
                style = OctavoTheme.type.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            it.dueOn?.let { date -> DueText(date) }
        },
    ) {
        if (milestone != null) {
            FactValue(milestone.title)
            milestone.dueOn?.let { DueText(it) }
        }
    }
}

@Composable
private fun DueText(date: LocalDate) =
    Text(
        "Due ${date.toFullDateText(LocalDatePattern.current)}",
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
        maxLines = 1,
    )
