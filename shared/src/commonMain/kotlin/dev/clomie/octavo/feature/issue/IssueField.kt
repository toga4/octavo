package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue

/** organization が決める、優先度や見積もりのような、Issue の項目 */
data class IssueField(
    val id: String,
    val name: String,
    val kind: Kind,
    /** 付けていなければ null */
    val value: FieldValue? = null,
) {
    sealed interface Kind {
        data object Text : Kind

        data object Number : Kind

        data object Date : Kind

        data class Select(
            val options: List<FieldOption>,
            /** いくつでも選べる */
            val isMultiple: Boolean,
        ) : Kind
    }
}

/** Issue に付けられる項目と、変えられるか */
data class IssueFields(
    val items: List<IssueField> = emptyList(),
    val canSet: Boolean = false,
) {
    /** [field] の値を [value] にしたもの */
    fun set(
        field: IssueField,
        value: FieldValue?,
    ) = copy(items = items.map { if (it.id == field.id) it.copy(value = value) else it })
}
