package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.time.toShortDateText
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** 項目に付ける値の種類 */
data class ProjectField(
    val id: String,
    val name: String,
    val type: Type = Type.Other,
    /** 値の候補を、Project で決めた順に並べたもの。候補の無い種類では空 */
    val options: List<FieldOption> = emptyList(),
    /** [Type.Iteration] で選べる、終わっていない期間 */
    val iterations: List<ProjectValue.Iteration> = emptyList(),
) {
    enum class Type {
        Text,
        Number,
        Date,
        Select,
        MultiSelect,
        Iteration,

        /** 題名やラベルのように、PR か Issue から決まるもの */
        Other,
    }

    /** 値を変えるための [Field]。Project で変えられない種類では null */
    fun toField(value: ProjectValue?): Field? {
        val kind =
            when (type) {
                Type.Text -> Field.Kind.Text
                Type.Number -> Field.Kind.Number
                Type.Date -> Field.Kind.Date
                Type.Select -> Field.Kind.Select(options, isMultiple = false)
                Type.MultiSelect -> Field.Kind.Select(options, isMultiple = true)
                Type.Iteration -> Field.Kind.Select(iterations.map { it.toOption() }, isMultiple = false)
                Type.Other -> return null
            }
        val current =
            when (value) {
                is ProjectValue.Plain -> value.value
                is ProjectValue.Iteration -> FieldValue.Selected(listOf(value.toOption()))
                else -> null
            }
        return Field(id, name, kind, current)
    }

    /** [toField] で作った項目に付けた [value] を、Project の値に戻す */
    fun toValue(value: FieldValue): ProjectValue? {
        if (type != Type.Iteration) return ProjectValue.Plain(value)
        val id = (value as? FieldValue.Selected)?.options?.firstOrNull()?.id
        return iterations.find { it.id == id }
    }
}

sealed interface ProjectValue {
    /** 文・数・日付・選択肢 */
    data class Plain(
        val value: FieldValue,
    ) : ProjectValue

    /** 決まった長さで区切った期間 */
    data class Iteration(
        val id: String,
        val title: String,
        val start: LocalDate,
        val days: Int,
    ) : ProjectValue {
        /** 最後の日 */
        val end: LocalDate get() = start.plus(DatePeriod(days = days - 1))

        /** 始まりと終わり */
        val period: String get() = "${start.toShortDateText()} – ${end.toShortDateText()}"

        internal fun toOption() = FieldOption(id, title, description = period)
    }

    data class Labels(
        val labels: List<Label>,
    ) : ProjectValue

    data class People(
        val people: List<Actor>,
    ) : ProjectValue

    /** マイルストーンやリポジトリの名前 */
    data class Name(
        val name: String,
    ) : ProjectValue
}
