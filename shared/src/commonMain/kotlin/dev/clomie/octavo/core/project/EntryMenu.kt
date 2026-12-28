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
import dev.clomie.octavo.core.pick.EditableFact

/** Project に入っている 1 件のメニュー。値を選ぶと、続けて、その値の候補か入力欄を同じ所に開く */
@Composable
internal fun EntryMenu(
    entry: ProjectEntry,
    onPerform: (EntryAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Project を開くボタンを置く */
    opensProject: Boolean = false,
    /** Project だけにある下書き。外すと、下書きそのものが消える */
    isDraft: Boolean = false,
) {
    val facts =
        entry.fields.map { field ->
            fieldFact(field, entry.canSetFields) { onPerform(EntryAction.SetField(entry, field, it)) }
        }
    var chosen by remember { mutableStateOf<String?>(null) }
    val removal = if (isDraft) Removal.Draft else Removal.Entry
    var isRemoving by remember { mutableStateOf(false) }
    val editor = facts.find { it.key == chosen }?.editor
    when {
        editor != null -> {
            editor.body(onClose, modifier)
        }

        isRemoving -> {
            RemoveConfirmation(
                removal,
                onRemove = {
                    onClose()
                    onPerform(EntryAction.Remove(entry))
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
                if (opensProject) OpenProjectButton(entry.project, onClose)
                EntryButtons(entry, removal, onPerform, onRemove = { isRemoving = true }, onClose)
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
private fun OpenProjectButton(
    project: ProjectTarget,
    onClose: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    MenuButton(
        "Open project",
        Glyph.Table,
        onClick = {
            onClose()
            uriHandler.openUri(project.ref.url)
        },
    )
}

@Composable
private fun EntryButtons(
    entry: ProjectEntry,
    removal: Removal,
    onPerform: (EntryAction) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    if (!entry.project.canUpdate || entry.id == null) return
    MenuButton(
        if (entry.isArchived) "Restore" else "Archive",
        if (entry.isArchived) Glyph.Undo else Glyph.Package,
        onClick = {
            onClose()
            onPerform(EntryAction.SetArchived(entry, !entry.isArchived))
        },
    )
    MenuButton(removal.label, Glyph.Trash, onRemove, isDangerous = true)
}

/** 元に戻せないため、もう一度押すまで外さない */
@Composable
private fun RemoveConfirmation(
    removal: Removal,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    Text(
        removal.message,
        style = OctavoTheme.type.body,
        color = OctavoTheme.colors.subtle,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    )
    HorizontalDivider(color = OctavoTheme.colors.line)
    MenuButton(removal.label, Glyph.Trash, onRemove, isDangerous = true)
}

/** 項目の多い Project でも、下のボタンを画面に残す。続きがあることが分かるように、最後の行を途中で切る */
private val FieldsHeight = MenuRowHeight * 7.5f

/** Project から外す操作の名前と、押すと何が起きるか */
private enum class Removal(
    val label: String,
    val message: String,
) {
    Entry("Remove from project", "Its values in this project will be lost"),
    Draft("Delete draft", "This draft can't be restored"),
}
