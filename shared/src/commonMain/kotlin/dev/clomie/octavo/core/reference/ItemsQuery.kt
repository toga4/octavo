package dev.clomie.octavo.core.reference

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.markdown.MarkdownReference
import kotlinx.serialization.json.put

/**
 * [references] の Issue と PR を、1 度の問い合わせで読む。
 *
 * [fields] は、IssueOrPullRequest から読む項目である。消えたものと、見る権限の無いものは、結果に含めない。
 */
suspend inline fun <reified T : Any> GitHubClient.readItems(
    references: Collection<MarkdownReference>,
    fields: String,
): Map<MarkdownReference, T> {
    if (references.isEmpty()) return emptyMap()
    val query = ItemsQuery(references)
    val data =
        graphql<Map<String, Map<String, T?>?>>(query.text(fields)) {
            query.repositories.forEachIndexed { index, (owner, name) ->
                put("owner$index", owner)
                put("name$index", name)
            }
        }.readable
    return buildMap {
        for (reference in references) {
            data[query.aliasOf(reference.repository)]?.get("item${reference.number}")?.let { put(reference, it) }
        }
    }
}

/** 複数のリポジトリの Issue と PR を、まとめて読む問い合わせ */
@PublishedApi
internal class ItemsQuery(
    private val references: Collection<MarkdownReference>,
) {
    val repositories: List<RepositoryRef> = references.map { it.repository }.distinct()

    fun aliasOf(repository: RepositoryRef) = "repository${repositories.indexOf(repository)}"

    fun text(fields: String): String {
        val variables = repositories.indices.joinToString { "\$owner$it: String!, \$name$it: String!" }
        val items =
            repositories.withIndex().joinToString("\n") { (index, repository) ->
                val numbers = references.filter { it.repository == repository }.map { it.number }.distinct()
                val each = numbers.joinToString(" ") { "item$it: issueOrPullRequest(number: $it) { ...Item }" }
                "repository$index: repository(owner: \$owner$index, name: \$name$index) { $each }"
            }
        return "query($variables) {\n$items\n}\nfragment Item on IssueOrPullRequest { $fields }"
    }
}
