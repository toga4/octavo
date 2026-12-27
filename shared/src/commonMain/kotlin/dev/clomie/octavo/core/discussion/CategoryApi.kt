package dev.clomie.octavo.core.discussion

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

class CategoryApi(
    private val gitHub: GitHubClient,
) {
    /** [repository] のカテゴリ。1 つのリポジトリには 25 個までしか作れない */
    suspend fun all(repository: RepositoryRef): List<DiscussionCategory> = read(repository, isAssignable = false)

    /** [all] のうち、自分が Discussion を入れられるもの */
    suspend fun assignable(repository: RepositoryRef): List<DiscussionCategory> = read(repository, isAssignable = true)

    private suspend fun read(
        repository: RepositoryRef,
        isAssignable: Boolean,
    ): List<DiscussionCategory> =
        gitHub
            .graphql<CategoriesData>(CATEGORIES_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
                put("isAssignable", isAssignable)
            }.complete()
            .repository.discussionCategories
            .firstPage()
            .map { it.toCategory() }

    private companion object {
        const val CATEGORIES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}isAssignable: Boolean!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                discussionCategories(first: 100, filterByAssignable: ${'$'}isAssignable) {
                  ${Nodes.PAGE_INFO} nodes { ${CategoryNode.FIELDS} }
                }
              }
            }
        """
    }
}

@Serializable
private class CategoriesData(
    val repository: CategoriesRepository,
)

@Serializable
private class CategoriesRepository(
    val discussionCategories: Nodes<CategoryNode>,
)

/** GraphQL のカテゴリ。問い合わせには [FIELDS] を使う */
@Serializable
internal class CategoryNode(
    private val id: String,
    private val name: String,
    private val emojiHTML: String,
    private val isAnswerable: Boolean,
) {
    /** GitHub は、絵文字を `<div>` で囲んで返す */
    fun toCategory() = DiscussionCategory(id, name, emojiHTML.replace(Tag, "").trim(), isAnswerable)

    companion object {
        const val FIELDS = "id name emojiHTML isAnswerable"
        private val Tag = Regex("<[^>]*>")
    }
}
