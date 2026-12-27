package dev.clomie.octavo.core.relation

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.issue.issueStatuses
import dev.clomie.octavo.core.query.toSearchGroup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 親の Issue や元の Issue のように、つなぐ Issue の候補を探す */
class RelatedIssueApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [ref] と同じリポジトリの、最近作った Issue と、題名か番号が [word] に合う Issue。新しい順に並べる。
     *
     * GitHub の検索は、日本語の言葉の一部では見つけられないことがある。そのため、最近の Issue も渡し、題名と照らせるようにする。
     */
    suspend fun candidates(
        ref: ItemRef,
        word: String,
    ): List<RelatedIssue> {
        val number = word.removePrefix("#").toIntOrNull()
        val response =
            gitHub.graphql<IssuesData>(CANDIDATES_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("search", "repo:${ref.owner}/${ref.repo} is:issue in:title ${word.toSearchGroup()}")
                put("hasWord", word.isNotEmpty())
                put("number", number ?: 0)
                put("hasNumber", number != null)
            }
        // 打った番号の Issue が無いときも、GitHub は読めない項目として返す
        response.errors.find { it.field != "issue" }?.let { throw GitHubException.Refused(it.message) }
        val nodes = response.readable.all.filter { it.number != ref.number }
        val statuses = gitHub.issueStatuses(nodes.map { it.id })
        return nodes.map { it.toRelated(statuses::get) }
    }

    private companion object {
        // 細かい状態は、1 回に 100 件まで読める。3 つの合計を、それより少なくする
        const val CANDIDATES_QUERY = """
            query(
              ${'$'}owner: String!, ${'$'}repo: String!,
              ${'$'}search: String!, ${'$'}hasWord: Boolean!, ${'$'}number: Int!, ${'$'}hasNumber: Boolean!
            ) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                issue(number: ${'$'}number) @include(if: ${'$'}hasNumber) { ${RelatedIssueNode.FIELDS} }
                issues(first: 50, orderBy: {field: CREATED_AT, direction: DESC}) {
                  ${Nodes.PAGE_INFO} nodes { ${RelatedIssueNode.FIELDS} }
                }
              }
              search(query: ${'$'}search, type: ISSUE_ADVANCED, first: 30) @include(if: ${'$'}hasWord) {
                ${Nodes.PAGE_INFO} nodes { ... on Issue { ${RelatedIssueNode.FIELDS} } }
              }
            }
        """
    }
}

@Serializable
private class IssuesData(
    private val repository: IssuesRepositoryNode,
    private val search: Nodes<RelatedIssueNode>? = null,
) {
    val all: List<RelatedIssueNode>
        get() {
            val found = repository.issues.firstPage() + search?.firstPage().orEmpty()
            return (listOfNotNull(repository.issue) + found.sortedByDescending { it.number }).distinctBy { it.id }
        }
}

@Serializable
private class IssuesRepositoryNode(
    val issue: RelatedIssueNode? = null,
    val issues: Nodes<RelatedIssueNode>,
)
