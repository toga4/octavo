package dev.clomie.octavo.feature.project

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.project.ProjectField
import dev.clomie.octavo.core.project.ProjectValue

/** 同じ値の項目をまとめたもの */
data class ProjectGroup(
    /** 1 つの一覧の中で重ならない値。選択肢の名前は、重なることがある */
    val id: String,
    /** 値の名前。値が無いものをまとめたときは、項目の名前から作る */
    val name: String,
    /** 選択肢でまとめたときの、その選択肢 */
    val option: FieldOption? = null,
    val items: List<ProjectItem>,
)

/** [view] の並べ方に従う。値の無いものは、どちらの向きでも後ろに置く。同じ値のものは、Project で並べた順のままにする */
internal fun List<ProjectItem>.arranged(view: ProjectView): List<ProjectItem> =
    // 後ろの条件から順に並べ替えると、前の条件が優先になる
    view.sorts.foldRight(this) { sort, items ->
        val (valued, others) = items.partition { sort.field.id in it.values }
        val keyed = valued.map { it to it.values.getValue(sort.field.id).toKey(sort.field) }
        val ascending = compareBy<Pair<ProjectItem, SortKey>> { it.second }
        keyed.sortedWith(if (sort.isDescending) ascending.reversed() else ascending).map { it.first } + others
    }

/**
 * [field] の値でまとめる。選択肢と期間は候補の順に、ほかの値は名前の順に並べ、値の無いものは最後に置く。
 *
 * [keepsEmpty] なら、項目が 1 つも無い選択肢も残す。
 */
internal fun List<ProjectItem>.groupedBy(
    field: ProjectField,
    keepsEmpty: Boolean,
): List<ProjectGroup> {
    val found = groupBy { it.values[field.id]?.toKey(field) }
    val known = field.options.mapIndexed { index, option -> SortKey(index.toDouble(), option.name) to option }.toMap()
    val keys = found.keys.filterNotNull() + if (keepsEmpty) known.keys else emptySet()
    val groups =
        keys.distinct().sorted().map { ProjectGroup("${it.order} ${it.text}", it.text, known[it], found[it].orEmpty()) }
    val others = found[null] ?: return groups
    return groups + ProjectGroup("none", "No ${field.name}", items = others)
}

/** 数で比べ、同じなら文で比べる */
private data class SortKey(
    val order: Double,
    val text: String,
) : Comparable<SortKey> {
    override fun compareTo(other: SortKey): Int =
        compareValuesBy(this, other, { it.order }, { it.text.lowercase() }, { it.text })
}

private fun ProjectValue.toKey(field: ProjectField): SortKey =
    when (this) {
        is ProjectValue.Plain -> value.toKey(field)
        is ProjectValue.Iteration -> SortKey(start.toEpochDays().toDouble(), title)
        is ProjectValue.Labels -> SortKey(0.0, labels.joinToString { it.name })
        is ProjectValue.People -> SortKey(0.0, people.joinToString { it.name })
        is ProjectValue.Name -> SortKey(0.0, name)
    }

private fun FieldValue.toKey(field: ProjectField): SortKey =
    when (this) {
        is FieldValue.Text -> {
            SortKey(0.0, text)
        }

        is FieldValue.Number -> {
            SortKey(number, "$this")
        }

        is FieldValue.Date -> {
            SortKey(date.toEpochDays().toDouble(), "$date")
        }

        // 消した選択肢が値に残っていても、候補の後ろに並べる
        is FieldValue.Selected -> {
            val index = field.options.indexOfFirst { it.id == options.first().id }
            SortKey(
                if (index < 0) field.options.size.toDouble() else index.toDouble(),
                options.joinToString { it.name },
            )
        }
    }
