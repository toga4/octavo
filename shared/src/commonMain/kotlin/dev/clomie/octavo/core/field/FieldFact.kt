package dev.clomie.octavo.core.field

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
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toFullDateText
import dev.clomie.octavo.core.time.toPeriodText

/** 題名の下かメニューに並べる、[field] の行。[canSet] が false なら、値を見せるだけにする */
fun fieldFact(
    field: Field,
    canSet: Boolean,
    /** null なら、値を外す */
    onSet: (FieldValue?) -> Unit,
): EditableFact =
    when (val kind = field.kind) {
        is Field.Kind.Select -> {
            selectFact(field, kind, onSet, canSet)
        }

        Field.Kind.Date -> {
            writtenFact(field, Glyph.Clock, canSet) { onClose, modifier -> DateEditor(field, onSet, onClose, modifier) }
        }

        Field.Kind.Number -> {
            writtenFact(field, Glyph.Numbers, canSet) { onClose, modifier ->
                NumberEditor(field, onSet, onClose, modifier)
            }
        }

        Field.Kind.Text -> {
            writtenFact(field, Glyph.Letters, canSet) { onClose, modifier ->
                TextEditor(field, onSet, onClose, modifier)
            }
        }
    }

/** 文・数・日付の項目 */
private fun writtenFact(
    field: Field,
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
) { field.value?.let { FactValue(it.toText(LocalDatePattern.current)) } }

private fun selectFact(
    field: Field,
    kind: Field.Kind.Select,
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
        item = { ChipChoice(it.name, it.color, it.note(LocalDatePattern.current), Modifier.weight(1f)) },
        showsName = true,
        key = field.id,
    ) { selected.forEach { if (it.color == null) FactValue(it.name) else LabelChip(it.name, it.color) } }
}

/** [option] を選んでいれば外し、選んでいなければ足す。1 つも残らなければ、項目の値を外す */
private fun List<FieldOption>.toggle(option: FieldOption): FieldValue? {
    val others = filterNot { it.id == option.id }
    val next = if (others.size < size) others else others + option
    return next.ifEmpty { null }?.let(FieldValue::Selected)
}

private fun FieldOption.note(pattern: DatePattern): String? = description ?: period?.toPeriodText(pattern)

private fun FieldValue.toText(pattern: DatePattern): String =
    when (this) {
        is FieldValue.Text -> text
        is FieldValue.Number -> toString()
        is FieldValue.Date -> date.toFullDateText(pattern)
        is FieldValue.Selected -> options.joinToString { it.name }
    }
