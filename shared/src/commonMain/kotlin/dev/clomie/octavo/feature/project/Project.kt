package dev.clomie.octavo.feature.project

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.time.Instant

data class Project(
    val id: String,
    val ref: ProjectRef,
    val title: String,
    val isClosed: Boolean,
    /** 並べた順 */
    val views: List<ProjectView>,
)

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

/** 項目に付ける値の種類 */
data class ProjectField(
    val id: String,
    val name: String,
    /** 値の候補を、Project で決めた順に並べたもの。候補の無い種類では空 */
    val options: List<FieldOption> = emptyList(),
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
        data class Issue(
            val issue: RelatedIssue,
        ) : Content

        data class Pull(
            val pull: RelatedPull,
        ) : Content

        /** Project の中だけにある下書き */
        data class Draft(
            val title: String,
        ) : Content

        /** 見る権限の無い PR か Issue */
        data object Hidden : Content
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
