package dev.clomie.octavo.feature.project

import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ProjectOwnerNode
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.project.ProjectField
import dev.clomie.octavo.core.project.ProjectFieldIdNode
import dev.clomie.octavo.core.project.ProjectFieldNode
import dev.clomie.octavo.core.project.ProjectValueNode
import dev.clomie.octavo.core.project.toValues
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
internal class ProjectNode(
    private val id: String,
    private val number: Int,
    private val title: String,
    private val closed: Boolean,
    private val viewerCanUpdate: Boolean,
    private val owner: ProjectOwnerNode,
    private val fields: Nodes<ProjectFieldNode>,
    private val views: Nodes<ViewNode>,
) {
    fun toProject(): Project {
        // 1 つの Project に作れる項目の数は、1 ページに収まる
        val known = fields.firstPage().map { it.toField() }.associateBy { it.id }
        val periods = known.values.filter { it.type in PERIODS }
        return Project(
            id,
            owner.toRef(number),
            title,
            closed,
            viewerCanUpdate,
            known.values.toList(),
            views.firstPage().map { it.toView(known, periods) },
        )
    }

    companion object {
        private val PERIODS = setOf(ProjectField.Type.Date, ProjectField.Type.Iteration)
        const val FIELDS =
            "id number title closed viewerCanUpdate owner { ${ProjectOwnerNode.FIELDS} } " +
                "fields(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ProjectFieldNode.FIELDS} } } " +
                "views(first: 50) { ${Nodes.PAGE_INFO} nodes { ${ViewNode.FIELDS} } }"
    }
}

@Serializable
internal class ViewNode(
    private val number: Int,
    private val name: String,
    private val layout: String,
    private val filter: String? = null,
    private val fields: Nodes<ProjectFieldIdNode>? = null,
    private val groupByFields: Nodes<ProjectFieldIdNode>? = null,
    private val verticalGroupByFields: Nodes<ProjectFieldIdNode>? = null,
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
        private const val PAGE = "{ ${Nodes.PAGE_INFO} nodes { ${ProjectFieldIdNode.FIELDS} } }"
        const val FIELDS =
            "number name layout filter fields(first: 50) $PAGE groupByFields(first: 5) $PAGE " +
                "verticalGroupByFields(first: 5) $PAGE " +
                "sortByFields(first: 5) { ${Nodes.PAGE_INFO} nodes { direction field { ${ProjectFieldIdNode.FIELDS} } } }"
    }
}

@Serializable
internal class SortNode(
    val direction: String,
    val field: ProjectFieldIdNode,
)

@Serializable
internal class ItemNode(
    private val id: String,
    private val updatedAt: Instant,
    private val content: ContentNode? = null,
    private val fieldValues: Nodes<ProjectValueNode>,
) {
    fun toItem() =
        ProjectItem(
            id,
            content?.toContent() ?: ProjectItem.Content.Hidden,
            updatedAt,
            fieldValues.firstPage().toValues(),
        )

    companion object {
        const val FIELDS =
            "id updatedAt content { ${ContentNode.FIELDS} } " +
                "fieldValues(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ProjectValueNode.FIELDS} } }"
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
        if (number == null || repository == null) return ProjectItem.Content.Draft(id, title)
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
