package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ProjectOwnerNode
import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.github.optional
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** PR か Issue が入っている Project を読み、足す・外す・値を変える */
class ProjectItemApi(
    private val gitHub: GitHubClient,
) {
    /**
     * 読めなくても、PR と Issue は見せられるため、空にする。
     *
     * 許可が無くても、画面を開いただけでは頼まない。利用者が Project を選ぼうとしたときに、[candidates] が頼む。
     */
    suspend fun load(ref: TrackedRef): ItemProjects =
        optional {
            try {
                gitHub
                    .graphql<EntriesData>(ENTRIES_QUERY) { put(ref) }
                    .readable.repository.issueOrPullRequest
                    .toProjects()
            } catch (_: GitHubException.MissingScope) {
                ItemProjects(needsAccess = true)
            }
        } ?: ItemProjects()

    /**
     * [ref] を入れられる Project のうち、題名が [word] に合うもの。リポジトリにつないだもの・持ち主のもの・自分のものの順に並べる。
     *
     * 読む許可が無ければ、利用者に足してもらい、読めた後に [onAccess] を呼ぶ。
     */
    suspend fun candidates(
        ref: TrackedRef,
        word: String,
        onAccess: () -> Unit,
    ): List<ProjectTarget> {
        var tries = 0
        val found =
            gitHub.askingScopes {
                tries++
                findCandidates(ref, word)
            }
        if (tries > 1) onAccess()
        return found
    }

    private suspend fun findCandidates(
        ref: TrackedRef,
        word: String,
    ): List<ProjectTarget> {
        val found =
            gitHub
                .graphql<CandidatesData>(CANDIDATES_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.repo)
                    put("query", "is:open $word".trim())
                }.complete()
        return listOfNotNull(found.repository, found.repository.owner, found.viewer)
            .flatMap { it.projectsV2?.firstPage().orEmpty() }
            .map { it.toTarget() }
            .filter { it.canUpdate }
            .distinctBy { it.id }
    }

    /** しまってある項目なら、GitHub は元の項目を戻す */
    suspend fun add(
        project: ProjectTarget,
        contentId: String,
    ) = gitHub.mutate("addProjectV2ItemById") {
        put("projectId", project.id)
        put("contentId", contentId)
    }

    /** 付けた値も消える */
    suspend fun remove(
        project: ProjectTarget,
        itemId: String,
    ) = gitHub.mutate("deleteProjectV2Item") { putItem(project, itemId) }

    suspend fun setArchived(
        project: ProjectTarget,
        itemId: String,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "archiveProjectV2Item" else "unarchiveProjectV2Item") { putItem(project, itemId) }

    /** [value] が null なら外す */
    suspend fun setField(
        project: ProjectTarget,
        itemId: String,
        field: ProjectField,
        value: FieldValue?,
    ) = gitHub.mutate(if (value == null) "clearProjectV2ItemFieldValue" else "updateProjectV2ItemFieldValue") {
        putItem(project, itemId)
        put("fieldId", field.id)
        if (value != null) putJsonObject("value") { putValue(field, value) }
    }

    private fun JsonObjectBuilder.putValue(
        field: ProjectField,
        value: FieldValue,
    ) {
        when (value) {
            is FieldValue.Text -> put("text", value.text)
            is FieldValue.Number -> put("number", value.number)
            is FieldValue.Date -> put("date", "${value.date}")
            is FieldValue.Selected -> putOptions(field, value.options.map { it.id })
        }
    }

    private fun JsonObjectBuilder.putOptions(
        field: ProjectField,
        ids: List<String>,
    ) {
        when (field.type) {
            ProjectField.Type.MultiSelect -> putJsonArray("multiSelectOptionIds") { ids.forEach { add(it) } }
            ProjectField.Type.Iteration -> put("iterationId", ids.single())
            else -> put("singleSelectOptionId", ids.single())
        }
    }

    private fun JsonObjectBuilder.putItem(
        project: ProjectTarget,
        itemId: String,
    ) {
        put("projectId", project.id)
        put("itemId", itemId)
    }

    private fun JsonObjectBuilder.put(ref: TrackedRef) {
        put("owner", ref.owner)
        put("repo", ref.repo)
        put("number", ref.number)
    }

    private companion object {
        const val TARGET = "id number title viewerCanUpdate owner { ${ProjectOwnerNode.FIELDS} }"
        const val ENTRY = """
            id isArchived
            project {
              $TARGET fields(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ProjectFieldNode.FIELDS} } }
            }
            fieldValues(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ProjectValueNode.FIELDS} } }
        """
        const val ENTRIES = "projectItems(first: 20) { ${Nodes.PAGE_INFO} nodes { $ENTRY } }"
        const val ENTRIES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                issueOrPullRequest(number: ${'$'}number) {
                  ... on Issue { $ENTRIES }
                  ... on PullRequest { $ENTRIES }
                }
              }
            }
        """
        const val FOUND = """
            projectsV2(
              first: 20, query: ${'$'}query, minPermissionLevel: WRITE, orderBy: {field: UPDATED_AT, direction: DESC}
            ) { ${Nodes.PAGE_INFO} nodes { $TARGET } }
        """
        const val CANDIDATES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}query: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) { $FOUND owner { ... on ProjectV2Owner { $FOUND } } }
              viewer { $FOUND }
            }
        """
    }
}

@Serializable
private class EntriesData(
    val repository: EntriesRepository,
)

@Serializable
private class EntriesRepository(
    val issueOrPullRequest: EntriesNode,
)

@Serializable
private class EntriesNode(
    private val projectItems: Nodes<EntryNode>? = null,
) {
    /** 20 を超える Project に入れることは無いとみなし、続きを読まない */
    fun toProjects() = ItemProjects(projectItems?.firstPage().orEmpty().map { it.toEntry() })
}

@Serializable
private class EntryNode(
    private val id: String,
    private val isArchived: Boolean,
    private val project: TargetNode,
    private val fieldValues: Nodes<ProjectValueNode>,
) {
    fun toEntry() =
        ProjectEntry(id, project.toTarget(), isArchived, project.toFields(), fieldValues.firstPage().toValues())
}

@Serializable
private class TargetNode(
    private val id: String,
    private val number: Int,
    private val title: String,
    private val viewerCanUpdate: Boolean,
    private val owner: ProjectOwnerNode,
    private val fields: Nodes<ProjectFieldNode>? = null,
) {
    fun toTarget() = ProjectTarget(id, owner.toRef(number), title, viewerCanUpdate)

    fun toFields() = fields?.firstPage().orEmpty().map { it.toField() }
}

@Serializable
private class CandidatesData(
    val repository: PlaceNode,
    val viewer: PlaceNode,
)

@Serializable
private class PlaceNode(
    val projectsV2: Nodes<TargetNode>? = null,
    /** リポジトリの持ち主 */
    val owner: PlaceNode? = null,
)
