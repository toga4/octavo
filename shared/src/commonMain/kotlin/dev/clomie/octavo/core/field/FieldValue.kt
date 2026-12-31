package dev.clomie.octavo.core.field

import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.pick.Choice
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange

/** 選ぶ項目の候補 */
data class FieldOption(
    val id: String,
    val name: String,
    val color: LabelColor? = null,
    val description: String? = null,
    /** 決まった長さで区切った期間なら、その始まりと終わり */
    val period: LocalDateRange? = null,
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
