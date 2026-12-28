package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.pick.Choice

/** PR か Issue を入れられる Project */
data class ProjectTarget(
    val id: String,
    val ref: ProjectRef,
    val title: String,
    /** 項目を足し、値を変えられる */
    val canUpdate: Boolean,
) : Choice {
    override val key: String get() = id

    override fun matches(word: String): Boolean = title.contains(word, ignoreCase = true) || word == "${ref.number}"
}

/** PR か Issue が入っている Project と、そこで付けた値 */
data class ProjectEntry(
    /** Project の項目の ID。足している途中は null */
    val id: String?,
    val project: ProjectTarget,
    /** Project の一覧から外して、しまってある */
    val isArchived: Boolean = false,
    /** Project に作ってある項目 */
    val definitions: List<ProjectField> = emptyList(),
    /** [ProjectField.id] ごとの値。付けていないものは含まない */
    val values: Map<String, ProjectValue> = emptyMap(),
) {
    /** しまった項目の値は、GitHub が変えさせない */
    val canSetFields: Boolean get() = id != null && project.canUpdate && !isArchived

    /** Project で値を変えられる項目 */
    val fields: List<Field> get() = definitions.mapNotNull { it.toField(values[it.id]) }

    /** 進み具合。board の列にも使う、Project に初めからある項目 */
    val status: FieldValue.Selected?
        get() = fields.find { it.name == "Status" }?.value as? FieldValue.Selected

    /** [field] の値を [value] にしたもの。null なら外す */
    fun set(
        field: Field,
        value: FieldValue?,
    ): ProjectEntry {
        val definition = definitions.find { it.id == field.id }
        val next = value?.let { definition?.toValue(it) }
        return copy(values = if (next == null) values - field.id else values + (field.id to next))
    }
}

/** PR か Issue が入っているすべての Project */
data class ItemProjects(
    val entries: List<ProjectEntry> = emptyList(),
    /** Project を読む許可が無い。前の版でログインしていた */
    val needsAccess: Boolean = false,
) {
    /** [entry] を [change] したもの。null にすると外す */
    fun change(
        entry: ProjectEntry,
        change: (ProjectEntry) -> ProjectEntry?,
    ) = copy(
        entries =
            entries.mapNotNull { other ->
                if (other.project.id == entry.project.id) change(other) else other
            },
    )

    /** 1 つの Project に、同じ PR か Issue は 1 つしか入らない */
    fun add(project: ProjectTarget) =
        if (entries.any { it.project.id == project.id }) this else copy(entries = entries + ProjectEntry(null, project))
}
