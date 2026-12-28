package dev.clomie.octavo.feature.project

import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.Titled
import dev.clomie.octavo.core.project.ProjectEntry
import dev.clomie.octavo.core.project.ProjectField
import dev.clomie.octavo.core.project.ProjectTarget
import dev.clomie.octavo.core.project.ProjectValue
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import kotlin.time.Instant

data class Project(
    val id: String,
    val ref: ProjectRef,
    val title: String,
    val isClosed: Boolean,
    /** 項目を足し、値を変えられる */
    val canUpdate: Boolean = false,
    /** 作ってある項目 */
    val fields: List<ProjectField> = emptyList(),
    /** 並べた順 */
    val views: List<ProjectView>,
) {
    /** 値を変えるための、[item] の形 */
    internal fun entryOf(item: ProjectItem) =
        ProjectEntry(item.id, ProjectTarget(id, ref, title, canUpdate), definitions = fields, values = item.values)
}

/** Project に作ってある、項目の見せ方 */
data class ProjectView(
    val number: Int,
    val name: String,
    val layout: Layout,
    /** GitHub の検索と同じ書き方の、絞る条件。無ければ空 */
    val filter: String = "",
    /** 題名のほかに見せる値 */
    val fields: List<ProjectField> = emptyList(),
    /** 一覧を見出しで区切る値 */
    val groupBy: ProjectField? = null,
    /** board の列を分ける値 */
    val columnBy: ProjectField? = null,
    /** 前にあるものほど優先する */
    val sorts: List<ProjectSort> = emptyList(),
) {
    enum class Layout { Table, Board, Roadmap }
}

data class ProjectSort(
    val field: ProjectField,
    val isDescending: Boolean,
)

/** Project に入っている 1 件 */
data class ProjectItem(
    val id: String,
    val content: Content,
    val updatedAt: Instant,
    /** [ProjectField.id] ごとの値。付けていないものは含まない */
    val values: Map<String, ProjectValue> = emptyMap(),
) {
    sealed interface Content {
        /** 押すと画面で開くもの。無ければ null */
        val opened: Titled? get() = null

        data class Issue(
            val issue: RelatedIssue,
        ) : Content {
            override val opened get() = issue
        }

        data class Pull(
            val pull: RelatedPull,
        ) : Content {
            override val opened get() = pull
        }

        /** Project の中だけにある下書き */
        data class Draft(
            val id: String,
            val title: String,
        ) : Content

        /** 見る権限の無い PR か Issue */
        data object Hidden : Content
    }
}
