package dev.clomie.octavo.feature.issue

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.FactValue
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.label.ChipChoice
import dev.clomie.octavo.core.label.LabelChip
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.EditableFact
import dev.clomie.octavo.core.pick.FactEditor
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.pickFact
import dev.clomie.octavo.core.pick.singlePick
import dev.clomie.octavo.core.time.toFullDateText

/** 題名の下に並べる、Issue の項目 */
internal fun fieldFacts(
    fields: IssueFields,
    onPerform: (IssueAction) -> Unit,
): List<EditableFact> =
    fields.items.map { field ->
        val onSet = { value: FieldValue? -> onPerform(IssueAction.SetField(field, value)) }
        when (val kind = field.kind) {
            is IssueField.Kind.Select -> {
                selectFact(field, kind, onSet, fields.canSet)
            }

            IssueField.Kind.Date -> {
                writtenFact(field, Glyph.Clock, fields.canSet) { onClose, modifier ->
                    DateEditor(field, onSet, onClose, modifier)
                }
            }

            IssueField.Kind.Number -> {
                writtenFact(field, Glyph.Numbers, fields.canSet) { onClose, modifier ->
                    NumberEditor(field, onSet, onClose, modifier)
                }
            }

            IssueField.Kind.Text -> {
                writtenFact(field, Glyph.Letters, fields.canSet) { onClose, modifier ->
                    TextEditor(field, onSet, onClose, modifier)
                }
            }
        }
    }

/** 文・数・日付の項目 */
private fun writtenFact(
    field: IssueField,
    glyph: Glyph,
    canSet: Boolean,
    editor: @Composable (onClose: () -> Unit, modifier: Modifier) -> Unit,
) = EditableFact(
    glyph,
    field.name,
    hasLine = field.value != null,
    FactEditor(isSingle = true, editor).takeIf { canSet },
    showsName = true,
    key = field.id,
) { field.value?.let { FactValue(it.toText()) } }

private fun selectFact(
    field: IssueField,
    kind: IssueField.Kind.Select,
    onSet: (FieldValue?) -> Unit,
    canSet: Boolean,
): EditableFact {
    val selected = (field.value as? FieldValue.Selected)?.options.orEmpty()
    val choices = Choices(kind.options, isSearching = false)
    val pick =
        if (kind.isMultiple) {
            Pick(selected, choices, onFind = {}, onPick = { onSet(selected.toggle(it)) })
        } else {
            singlePick(
                selected.firstOrNull(),
                choices,
                onFind = {},
                onSet = { option -> onSet(option?.let { FieldValue.Selected(listOf(it)) }) },
            )
        }
    return pickFact(
        Glyph.Bullets,
        field.name,
        hasLine = selected.isNotEmpty(),
        pick.takeIf { canSet },
        item = { ChipChoice(it.name, it.color, it.description, Modifier.weight(1f)) },
        showsName = true,
        key = field.id,
    ) { selected.forEach { LabelChip(it.name, it.color) } }
}

/** [option] を選んでいれば外し、選んでいなければ足す。1 つも残らなければ、項目の値を外す */
private fun List<FieldOption>.toggle(option: FieldOption): FieldValue? {
    val others = filterNot { it.id == option.id }
    val next = if (others.size < size) others else others + option
    return next.ifEmpty { null }?.let(FieldValue::Selected)
}

private fun FieldValue.toText(): String =
    when (this) {
        is FieldValue.Text -> text
        is FieldValue.Number -> toString()
        is FieldValue.Date -> date.toFullDateText()
        is FieldValue.Selected -> options.joinToString { it.name }
    }
