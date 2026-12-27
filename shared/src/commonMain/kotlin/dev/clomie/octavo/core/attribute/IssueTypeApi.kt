package dev.clomie.octavo.core.attribute

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.pick.Choice
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** Bug や Feature のような、Issue の種類 */
data class IssueType(
    val id: String,
    val name: String,
    val color: LabelColor?,
    val description: String? = null,
) : Choice {
    override val key get() = id

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}

@Serializable
class IssueTypeNode(
    private val id: String,
    private val name: String,
    private val color: String,
    private val description: String? = null,
) {
    fun toIssueType() = IssueType(id, name, Colors[color]?.let(LabelColor::parse), description?.ifBlank { null })

    companion object {
        const val FIELDS = "id name color description"

        /** GitHub は色を名前で返す。Web が明るい画面で使う色と合わせる */
        private val Colors =
            mapOf(
                "GRAY" to "59636e",
                "BLUE" to "0969da",
                "GREEN" to "1a7f37",
                "YELLOW" to "9a6700",
                "ORANGE" to "bc4c00",
                "RED" to "d1242f",
                "PINK" to "bf3989",
                "PURPLE" to "8250df",
            )
    }
}

class IssueTypeApi(
    private val gitHub: GitHubClient,
) {
    /** [repository] の Issue に付けられる種類 */
    suspend fun all(repository: RepositoryRef): List<IssueType> =
        gitHub
            .graphql<TypesData>(TYPES_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
            }.complete()
            .repository.issueTypes
            // organization が作れる種類は 25 個までである
            ?.firstPage()
            .orEmpty()
            .map { it.toIssueType() }

    /** Issue [issueId] の種類を [type] にする。null なら外す */
    suspend fun set(
        issueId: String,
        type: IssueType?,
    ) = gitHub.mutate("updateIssueIssueType") {
        put("issueId", issueId)
        put("issueTypeId", type?.id)
    }

    private companion object {
        const val TYPES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                issueTypes(first: 100) { ${Nodes.PAGE_INFO} nodes { ${IssueTypeNode.FIELDS} } }
              }
            }
        """
    }
}

@Serializable
private class TypesData(
    val repository: TypesRepository,
)

@Serializable
private class TypesRepository(
    val issueTypes: Nodes<IssueTypeNode>? = null,
)
