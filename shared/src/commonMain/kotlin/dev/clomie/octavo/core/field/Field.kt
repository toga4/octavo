package dev.clomie.octavo.core.field

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue

/** 優先度や見積もりのような、利用者が決めた項目。organization が Issue に決めるものと、Project に作るものがある */
data class Field(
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
