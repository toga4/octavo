package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldValue

/** Issue に付けられる項目と、変えられるか */
data class IssueFields(
    val items: List<Field> = emptyList(),
    val canSet: Boolean = false,
) {
    /** [field] の値を [value] にしたもの */
    fun set(
        field: Field,
        value: FieldValue?,
    ) = copy(items = items.map { if (it.id == field.id) it.copy(value = value) else it })
}
