package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldOptionNode
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.label.LabelNode
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal class ProjectFieldNode(
    private val id: String,
    private val name: String,
    private val dataType: String,
    private val options: List<FieldOptionNode>? = null,
    private val multiSelectOptions: List<FieldOptionNode>? = null,
    private val configuration: Configuration? = null,
) {
    fun toField() =
        ProjectField(
            id,
            name,
            typeOf(dataType),
            (options ?: multiSelectOptions).orEmpty().map { it.toOption() },
            configuration?.iterations.orEmpty().map { it.toIteration() },
        )

    private fun typeOf(dataType: String) =
        when (dataType) {
            "TEXT" -> ProjectField.Type.Text
            "NUMBER" -> ProjectField.Type.Number
            "DATE" -> ProjectField.Type.Date
            "SINGLE_SELECT" -> ProjectField.Type.Select
            "MULTI_SELECT" -> ProjectField.Type.MultiSelect
            "ITERATION" -> ProjectField.Type.Iteration
            else -> ProjectField.Type.Other
        }

    @Serializable
    class Configuration(
        val iterations: List<IterationNode>,
    )

    @Serializable
    class IterationNode(
        private val id: String,
        private val title: String,
        private val startDate: LocalDate,
        private val duration: Int,
    ) {
        fun toIteration() = ProjectValue.Iteration(id, title, startDate, duration)
    }

    companion object {
        const val FIELDS =
            "... on ProjectV2FieldCommon { id name dataType } " +
                "... on ProjectV2SingleSelectField { options { ${FieldOptionNode.FIELDS} } } " +
                "... on ProjectV2MultiSelectField { multiSelectOptions { ${FieldOptionNode.FIELDS} } } " +
                "... on ProjectV2IterationField { configuration { iterations { id title startDate duration } } }"
    }
}

@Serializable
internal class ProjectFieldIdNode(
    val id: String,
    @SerialName("dataType") val type: String,
) {
    companion object {
        const val FIELDS = "... on ProjectV2FieldCommon { id dataType }"
    }
}

/** 値の型は種類ごとに違うため、別の名前で受け取る */
@Serializable
internal class ProjectValueNode(
    @SerialName("field") private val owner: ProjectFieldIdNode? = null,
    /** organization が決める Issue の項目では、値がもう 1 つ内側にある */
    @SerialName("issueFieldValue") private val inner: ProjectValueNode? = null,
    private val text: String? = null,
    private val number: Double? = null,
    private val date: String? = null,
    private val optionId: String? = null,
    private val optionName: String? = null,
    private val color: String? = null,
    private val options: List<FieldOptionNode>? = null,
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
        private const val FIELD = "field { ${ProjectFieldIdNode.FIELDS} }"
        private const val LABELS = "labels(first: 20) { ${Nodes.PAGE_INFO} nodes { ${LabelNode.NODE_FIELDS} } }"
        private const val USERS = "users(first: 10) { ${Nodes.PAGE_INFO} nodes { ${ActorNode.FIELDS} } }"
        private const val ISSUE_VALUE =
            "... on IssueFieldTextValue { text: value } ... on IssueFieldNumberValue { number: value } " +
                "... on IssueFieldDateValue { date: value } " +
                "... on IssueFieldSingleSelectValue { optionId optionName: name color } " +
                "... on IssueFieldMultiSelectValue { options { ${FieldOptionNode.FIELDS} } }"
        const val FIELDS =
            "... on ProjectV2ItemFieldTextValue { text $FIELD } " +
                "... on ProjectV2ItemFieldNumberValue { number $FIELD } " +
                "... on ProjectV2ItemFieldDateValue { date $FIELD } " +
                "... on ProjectV2ItemFieldSingleSelectValue { optionId optionName: name color $FIELD } " +
                "... on ProjectV2ItemFieldMultiSelectValue { options { ${FieldOptionNode.FIELDS} } $FIELD } " +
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

/** 項目の ID ごとの値。1 つの PR か Issue に付く値の数は、作れる項目の数より少なく、1 ページに収まる */
internal fun List<ProjectValueNode>.toValues(): Map<String, ProjectValue> =
    mapNotNull { node -> node.toValue()?.let { node.fieldId to it } }.toMap()
