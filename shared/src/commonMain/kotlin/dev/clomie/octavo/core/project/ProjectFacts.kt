package dev.clomie.octavo.core.project

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuButton
import dev.clomie.octavo.core.design.MenuRow
import dev.clomie.octavo.core.design.MenuRowHeight
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.field.fieldFact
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
    onPerform: (ProjectAction) -> Unit,
): List<EditableFact> = projects.entries.map { entryFact(it, onPerform) } + addProjectFact(projects, choices, onPerform)

private fun entryFact(
    entry: ProjectEntry,
    onPerform: (ProjectAction) -> Unit,
) = EditableFact(
    Glyph.Table,
    entry.project.title,
    hasLine = true,
    FactEditor(isSingle = true) { onClose, modifier -> EntryMenu(entry, onPerform, onClose, modifier) },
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
    onPerform: (ProjectAction) -> Unit,
): EditableFact {
    val joined = projects.entries.map { it.project.id }
    return pickFact(
        Glyph.Table,
        "Project",
        hasLine = false,
        Pick(
            picked = emptyList(),
            choices.copy(items = choices.items.filter { it.id !in joined }),
            onFind = { onPerform(ProjectAction.Find(it)) },
            onPick = { onPerform(ProjectAction.Add(it)) },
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

/** Project の行から開くメニュー。値を選ぶと、続けて、その値の候補か入力欄を同じ所に開く */
@Composable
internal fun EntryMenu(
    entry: ProjectEntry,
    onPerform: (ProjectAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val facts =
        entry.fields.map { field ->
            fieldFact(field, entry.canSetFields) { onPerform(ProjectAction.SetField(entry, field, it)) }
        }
    var chosen by remember { mutableStateOf<String?>(null) }
    var isRemoving by remember { mutableStateOf(false) }
    val editor = facts.find { it.key == chosen }?.editor
    when {
        editor != null -> {
            editor.body(onClose, modifier)
        }

        isRemoving -> {
            RemoveConfirmation(
                onRemove = {
                    onClose()
                    onPerform(ProjectAction.Remove(entry))
                },
                modifier,
            )
        }

        else -> {
            Column(modifier) {
                Column(Modifier.heightIn(max = FieldsHeight).verticalScroll(rememberScrollState())) {
                    facts.forEach { FieldRow(it, onChoose = { chosen = it.key }) }
                }
                if (facts.isNotEmpty()) HorizontalDivider(color = OctavoTheme.colors.line)
                EntryButtons(entry, onPerform, onRemove = { isRemoving = true }, onClose)
            }
        }
    }
}

@Composable
private fun FieldRow(
    fact: EditableFact,
    onChoose: () -> Unit,
) = MenuRow(if (fact.editor == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onChoose)) {
    GlyphIcon(fact.glyph, null, tint = OctavoTheme.colors.subtle)
    Text(fact.name, style = OctavoTheme.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f).padding(vertical = 6.dp),
        content = fact.content,
    )
}

@Composable
private fun EntryButtons(
    entry: ProjectEntry,
    onPerform: (ProjectAction) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    MenuButton(
        "Open project",
        Glyph.Table,
        onClick = {
            onClose()
            uriHandler.openUri(entry.project.ref.url)
        },
    )
    if (!entry.project.canUpdate || entry.id == null) return
    MenuButton(
        if (entry.isArchived) "Restore" else "Archive",
        if (entry.isArchived) Glyph.Undo else Glyph.Package,
        onClick = {
            onClose()
            onPerform(ProjectAction.SetArchived(entry, !entry.isArchived))
        },
    )
    MenuButton("Remove from project", Glyph.Trash, onRemove, isDangerous = true)
}

/** 値は元に戻せないため、もう一度押すまで外さない */
@Composable
private fun RemoveConfirmation(
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    Text(
        "Its values in this project will be lost",
        style = OctavoTheme.type.body,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    )
    HorizontalDivider(color = OctavoTheme.colors.line)
    MenuButton("Remove from project", Glyph.Trash, onRemove, isDangerous = true)
}

/** 項目の多い Project でも、下のボタンを画面に残す。続きがあることが分かるように、最後の行を途中で切る */
private val FieldsHeight = MenuRowHeight * 7.5f
