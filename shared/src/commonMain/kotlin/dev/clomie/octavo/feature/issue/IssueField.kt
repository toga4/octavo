package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.pick.Choice
import kotlinx.datetime.LocalDate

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

/** 選ぶ項目の候補 */
data class FieldOption(
    val id: String,
    val name: String,
    val color: LabelColor? = null,
    val description: String? = null,
) : Choice {
    override val key: String get() = id

    override fun matches(word: String): Boolean = name.contains(word, ignoreCase = true)
}

sealed interface FieldValue {
    data class Text(
        val text: String,
    ) : FieldValue

    data class Number(
        val number: Double,
    ) : FieldValue {
        /** 整数には、小数点を付けない */
        override fun toString(): String = if (number % 1.0 == 0.0) "${number.toLong()}" else "$number"
    }

    data class Date(
        val date: LocalDate,
    ) : FieldValue

    /** 選んだもの。1 つ以上ある */
    data class Selected(
        val options: List<FieldOption>,
    ) : FieldValue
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
