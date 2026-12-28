package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.label.LabelColor
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Issue の項目を読み、値を変える */
class IssueFieldApi(
    private val gitHub: GitHubClient,
) {
    /** [ref] に付けられる項目。項目を使えないリポジトリや、読む権限が無いときは、空にする */
    suspend fun load(ref: IssueRef): IssueFields =
        optional {
            gitHub
                .graphql<FieldsData>(FIELDS_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.repo)
                    put("number", ref.number)
                }.readable
                .repository
                .toFields()
        } ?: IssueFields()

    /** [value] が null なら外す */
    suspend fun set(
        issueId: String,
        field: IssueField,
        value: FieldValue?,
    ) = gitHub.mutate("setIssueFieldValue") {
        put("issueId", issueId)
        putJsonArray("issueFields") {
            addJsonObject {
                put("fieldId", field.id)
                when (value) {
                    null -> put("delete", true)
                    is FieldValue.Text -> put("textValue", value.text)
                    is FieldValue.Number -> put("numberValue", value.number)
                    is FieldValue.Date -> put("dateValue", "${value.date}")
                    is FieldValue.Selected -> putOptions(field, value)
                }
            }
        }
    }

    private fun JsonObjectBuilder.putOptions(
        field: IssueField,
        value: FieldValue.Selected,
    ) {
        val isMultiple = (field.kind as? IssueField.Kind.Select)?.isMultiple == true
        if (isMultiple) {
            putJsonArray("multiSelectOptionIds") { value.options.forEach { add(it.id) } }
        } else {
            put("singleSelectOptionId", value.options.single().id)
        }
    }

    private companion object {
        const val OPTION = "id name color description"
        const val FIELD = "... on Node { id } ... on IssueFieldCommon { name }"

        /** 値の型は種類ごとに違い、同じ名前のままでは 1 つの問い合わせに書けないため、別の名前で受け取る */
        const val FIELDS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                issueFields(first: 100) {
                  ${Nodes.PAGE_INFO}
                  nodes {
                    __typename $FIELD
                    ... on IssueFieldSingleSelect { options { $OPTION } }
                    ... on IssueFieldMultiSelect { options { $OPTION } }
                  }
                }
                issue(number: ${'$'}number) {
                  viewerCanSetFields
                  issueFieldValues(first: 100) {
                    ${Nodes.PAGE_INFO}
                    nodes {
                      ... on IssueFieldTextValue { text: value field { $FIELD } }
                      ... on IssueFieldNumberValue { number: value field { $FIELD } }
                      ... on IssueFieldDateValue { date: value field { $FIELD } }
                      ... on IssueFieldSingleSelectValue { optionId optionName: name color field { $FIELD } }
                      ... on IssueFieldMultiSelectValue { options { $OPTION } field { $FIELD } }
                    }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class FieldsData(
    val repository: FieldsRepository,
)

@Serializable
private class FieldsRepository(
    private val issueFields: Nodes<FieldNode>? = null,
    private val issue: FieldsIssue,
) {
    fun toFields(): IssueFields {
        val values = issue.issueFieldValues?.firstPage().orEmpty()
        return IssueFields(
            // organization が作れる項目の数は、1 ページに収まる
            issueFields?.firstPage().orEmpty().mapNotNull { node ->
                node.toField()?.let { field -> field.copy(value = values.find { it.isOf(field) }?.toValue()) }
            },
            canSet = issue.viewerCanSetFields == true,
        )
    }
}

@Serializable
private class FieldsIssue(
    val viewerCanSetFields: Boolean? = null,
    val issueFieldValues: Nodes<FieldValueNode>? = null,
)

@Serializable
private class FieldNode(
    @SerialName("__typename") private val type: String? = null,
    val id: String,
    private val name: String,
    private val options: List<OptionNode>? = null,
) {
    /** 知らない種類の項目は、値を正しく見せられないため、null にする */
    fun toField(): IssueField? {
        val kind =
            when (type) {
                "IssueFieldText" -> IssueField.Kind.Text
                "IssueFieldNumber" -> IssueField.Kind.Number
                "IssueFieldDate" -> IssueField.Kind.Date
                "IssueFieldSingleSelect" -> IssueField.Kind.Select(toOptions(), isMultiple = false)
                "IssueFieldMultiSelect" -> IssueField.Kind.Select(toOptions(), isMultiple = true)
                else -> return null
            }
        return IssueField(id, name, kind)
    }

    private fun toOptions() = options.orEmpty().map { it.toOption() }
}

@Serializable
private class OptionNode(
    private val id: String,
    private val name: String,
    private val color: String,
    private val description: String? = null,
) {
    fun toOption() = FieldOption(id, name, LabelColor.named(color), description?.ifBlank { null })
}

@Serializable
private class FieldValueNode(
    private val field: FieldNode? = null,
    private val text: String? = null,
    private val number: Double? = null,
    private val date: String? = null,
    private val optionId: String? = null,
    private val optionName: String? = null,
    private val color: String? = null,
    private val options: List<OptionNode>? = null,
) {
    fun isOf(field: IssueField): Boolean = this.field?.id == field.id

    fun toValue(): FieldValue? =
        when {
            text != null -> {
                FieldValue.Text(text)
            }

            number != null -> {
                FieldValue.Number(number)
            }

            date != null -> {
                FieldValue.Date(LocalDate.parse(date.substringBefore('T')))
            }

            // ID は届かないことがある。候補のどれかは分からなくても、名前は見せる
            optionName != null -> {
                FieldValue.Selected(listOf(FieldOption(optionId.orEmpty(), optionName, color?.let(LabelColor::named))))
            }

            else -> {
                options?.map { it.toOption() }?.ifEmpty { null }?.let(FieldValue::Selected)
            }
        }
}
