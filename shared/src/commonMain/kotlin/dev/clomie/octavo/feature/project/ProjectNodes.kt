package dev.clomie.octavo.feature.project

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ProjectOwnerNode
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
internal class ProjectNode(
    private val id: String,
    private val number: Int,
    private val title: String,
    private val closed: Boolean,
    private val owner: ProjectOwnerNode,
    private val fields: Nodes<FieldNode>,
    private val views: Nodes<ViewNode>,
) {
    fun toProject(): Project {
        // 1 つの Project に作れる項目の数は、1 ページに収まる
        val nodes = fields.firstPage()
        val known = nodes.map { it.toField() }.associateBy { it.id }
        val periods = nodes.filter { it.isPeriod }.map { it.toField() }
        return Project(id, owner.toRef(number), title, closed, views.firstPage().map { it.toView(known, periods) })
    }

    companion object {
        const val FIELDS =
            "id number title closed owner { ${ProjectOwnerNode.FIELDS} } " +
                "fields(first: 100) { ${Nodes.PAGE_INFO} nodes { ${FieldNode.FIELDS} } } " +
                "views(first: 50) { ${Nodes.PAGE_INFO} nodes { ${ViewNode.FIELDS} } }"
    }
}

@Serializable
internal class FieldNode(
    private val id: String,
    private val name: String,
    private val dataType: String,
    private val options: List<OptionNode>? = null,
    private val multiSelectOptions: List<OptionNode>? = null,
) {
    /** roadmap で、項目の置き場所を決められる */
    val isPeriod: Boolean get() = dataType == "DATE" || dataType == "ITERATION"

    fun toField() = ProjectField(id, name, (options ?: multiSelectOptions).orEmpty().map { it.toOption() })

    companion object {
        const val FIELDS =
            "... on ProjectV2FieldCommon { id name dataType } " +
                "... on ProjectV2SingleSelectField { options { ${OptionNode.FIELDS} } } " +
                "... on ProjectV2MultiSelectField { multiSelectOptions { ${OptionNode.FIELDS} } }"
    }
}

@Serializable
internal class OptionNode(
    private val id: String,
    private val name: String,
    private val color: String,
    private val description: String? = null,
) {
    fun toOption() = FieldOption(id, name, LabelColor.named(color), description?.ifBlank { null })

    companion object {
        const val FIELDS = "id name color description"
    }
}

@Serializable
internal class FieldIdNode(
    val id: String,
    @SerialName("dataType") val type: String,
) {
    companion object {
        const val FIELDS = "... on ProjectV2FieldCommon { id dataType }"
    }
}

@Serializable
internal class ViewNode(
    private val number: Int,
    private val name: String,
    private val layout: String,
    private val filter: String? = null,
    private val fields: Nodes<FieldIdNode>? = null,
    private val groupByFields: Nodes<FieldIdNode>? = null,
    private val verticalGroupByFields: Nodes<FieldIdNode>? = null,
    private val sortByFields: Nodes<SortNode>? = null,
) {
    /**
     * [known] は Project の項目、[periods] はそのうちの日付と期間である。
     *
     * GitHub は、roadmap がどの日付で並べるかを返さない。そのため、roadmap にはすべての日付と期間を見せる。
     */
    fun toView(
        known: Map<String, ProjectField>,
        periods: List<ProjectField>,
    ): ProjectView {
        val layout =
            when (layout) {
                "BOARD_LAYOUT" -> ProjectView.Layout.Board
                "ROADMAP_LAYOUT" -> ProjectView.Layout.Roadmap
                else -> ProjectView.Layout.Table
            }
        val shown =
            fields
                ?.firstPage()
                .orEmpty()
                .filter { it.type != "TITLE" }
                .mapNotNull { known[it.id] }
        return ProjectView(
            number,
            name,
            layout,
            filter.orEmpty().trim(),
            if (layout == ProjectView.Layout.Roadmap) (periods + shown).distinct() else shown,
            groupBy = groupByFields?.firstPage()?.firstNotNullOfOrNull { known[it.id] },
            columnBy = verticalGroupByFields?.firstPage()?.firstNotNullOfOrNull { known[it.id] },
            sorts =
                sortByFields?.firstPage().orEmpty().mapNotNull { sort ->
                    known[sort.field.id]?.let { ProjectSort(it, isDescending = sort.direction == "DESC") }
                },
        )
    }

    companion object {
        private const val PAGE = "{ ${Nodes.PAGE_INFO} nodes { ${FieldIdNode.FIELDS} } }"
        const val FIELDS =
            "number name layout filter fields(first: 50) $PAGE groupByFields(first: 5) $PAGE " +
                "verticalGroupByFields(first: 5) $PAGE " +
                "sortByFields(first: 5) { ${Nodes.PAGE_INFO} nodes { direction field { ${FieldIdNode.FIELDS} } } }"
    }
}

@Serializable
internal class SortNode(
    val direction: String,
    val field: FieldIdNode,
)

@Serializable
internal class ItemNode(
    private val id: String,
    private val updatedAt: Instant,
    private val content: ContentNode? = null,
    private val fieldValues: Nodes<ValueNode>,
) {
    fun toItem() =
        ProjectItem(
            id,
            content?.toContent() ?: ProjectItem.Content.Hidden,
            updatedAt,
            // 1 つの項目に付く値の数は、作れる項目の数より少なく、1 ページに収まる
            fieldValues
                .firstPage()
                .mapNotNull { value -> value.toValue()?.let { value.fieldId to it } }
                .toMap(),
        )

    companion object {
        const val FIELDS =
            "id updatedAt content { ${ContentNode.FIELDS} } " +
                "fieldValues(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ValueNode.FIELDS} } }"
    }
}

/** PR と Issue の `state` は型が違い、同じ名前のままでは 1 つの問い合わせに書けないため、別の名前で受け取る */
@Serializable
internal class ContentNode(
    @SerialName("__typename") private val type: String,
    private val id: String,
    private val title: String,
    private val number: Int? = null,
    private val repository: RepositoryNameNode? = null,
    private val issueState: String? = null,
    private val stateReason: String? = null,
    private val pullState: String? = null,
    private val isDraft: Boolean = false,
) {
    fun toContent(): ProjectItem.Content {
        if (number == null || repository == null) return ProjectItem.Content.Draft(title)
        return if (type == "PullRequest") {
            val state = PullState.of(pullState.orEmpty(), isDraft)
            ProjectItem.Content.Pull(RelatedPull(id, repository.pull(number), title, state))
        } else {
            val status = IssueStatus.of(issueState.orEmpty(), stateReason)
            ProjectItem.Content.Issue(RelatedIssue(id, repository.issue(number), title, status))
        }
    }

    companion object {
        const val FIELDS =
            "__typename ... on DraftIssue { id title } " +
                "... on Issue { id number title issueState: state stateReason(enableDuplicate: true) " +
                "${RepositoryNameNode.FIELDS} } " +
                "... on PullRequest { id number title pullState: state isDraft ${RepositoryNameNode.FIELDS} }"
    }
}

/** 値の型は種類ごとに違うため、別の名前で受け取る */
@Serializable
internal class ValueNode(
    @SerialName("field") private val owner: FieldIdNode? = null,
    /** organization が決める Issue の項目では、値がもう 1 つ内側にある */
    @SerialName("issueFieldValue") private val inner: ValueNode? = null,
    private val text: String? = null,
    private val number: Double? = null,
    private val date: String? = null,
    private val optionId: String? = null,
    private val optionName: String? = null,
    private val color: String? = null,
    private val options: List<OptionNode>? = null,
    private val iterationId: String? = null,
    private val title: String? = null,
    private val startDate: LocalDate? = null,
    private val duration: Int? = null,
    private val labels: Nodes<LabelNode>? = null,
    private val users: Nodes<ActorNode>? = null,
    private val milestone: MilestoneNode? = null,
    private val repository: RepositoryNameNode? = null,
) {
    /** 知らない種類の値では空 */
    val fieldId: String get() = owner?.id.orEmpty()

    fun toValue(): ProjectValue? = inner?.toValue() ?: plain?.let(ProjectValue::Plain) ?: iteration ?: linked

    private val plain: FieldValue?
        get() =
            when {
                text != null -> FieldValue.Text(text)
                number != null -> FieldValue.Number(number)
                date != null -> FieldValue.Date(LocalDate.parse(date.substringBefore('T')))
                optionName != null -> FieldValue.Selected(listOf(option(optionName)))
                else -> options?.map { it.toOption() }?.ifEmpty { null }?.let(FieldValue::Selected)
            }

    private val iteration: ProjectValue?
        get() {
            if (iterationId == null || startDate == null || duration == null) return null
            return ProjectValue.Iteration(iterationId, title.orEmpty(), startDate, duration)
        }

    /** PR か Issue に付いているもの */
    private val linked: ProjectValue?
        get() =
            when {
                labels != null -> {
                    LabelNode.toLabels(labels).ifEmpty { null }?.let(ProjectValue::Labels)
                }

                users != null -> {
                    users
                        .firstPage()
                        .map { it.toActor() }
                        .ifEmpty { null }
                        ?.let(ProjectValue::People)
                }

                milestone != null -> {
                    ProjectValue.Name(milestone.title)
                }

                repository != null -> {
                    ProjectValue.Name("${repository.toRef()}")
                }

                else -> {
                    null
                }
            }

    private fun option(name: String) = FieldOption(optionId.orEmpty(), name, color?.let(LabelColor::named))

    companion object {
        private const val FIELD = "field { ${FieldIdNode.FIELDS} }"
        private const val LABELS = "labels(first: 20) { ${Nodes.PAGE_INFO} nodes { ${LabelNode.NODE_FIELDS} } }"
        private const val USERS = "users(first: 10) { ${Nodes.PAGE_INFO} nodes { ${ActorNode.FIELDS} } }"
        private const val ISSUE_VALUE =
            "... on IssueFieldTextValue { text: value } ... on IssueFieldNumberValue { number: value } " +
                "... on IssueFieldDateValue { date: value } " +
                "... on IssueFieldSingleSelectValue { optionId optionName: name color } " +
                "... on IssueFieldMultiSelectValue { options { ${OptionNode.FIELDS} } }"
        const val FIELDS =
            "... on ProjectV2ItemFieldTextValue { text $FIELD } " +
                "... on ProjectV2ItemFieldNumberValue { number $FIELD } " +
                "... on ProjectV2ItemFieldDateValue { date $FIELD } " +
                "... on ProjectV2ItemFieldSingleSelectValue { optionId optionName: name color $FIELD } " +
                "... on ProjectV2ItemFieldMultiSelectValue { options { ${OptionNode.FIELDS} } $FIELD } " +
                "... on ProjectV2ItemFieldIterationValue { iterationId title startDate duration $FIELD } " +
                "... on ProjectV2ItemFieldLabelValue { $LABELS $FIELD } " +
                "... on ProjectV2ItemFieldUserValue { $USERS $FIELD } " +
                "... on ProjectV2ItemFieldMilestoneValue { milestone { title } $FIELD } " +
                "... on ProjectV2ItemFieldRepositoryValue { ${RepositoryNameNode.FIELDS} $FIELD } " +
                "... on ProjectV2ItemIssueFieldValue { issueFieldValue { $ISSUE_VALUE } $FIELD }"
    }
}

@Serializable
internal class MilestoneNode(
    val title: String,
)
