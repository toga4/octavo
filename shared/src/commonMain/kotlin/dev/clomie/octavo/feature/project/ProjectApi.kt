package dev.clomie.octavo.feature.project

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

class ProjectApi(
    private val gitHub: GitHubClient,
) {
    /** [asksScopes] なら、読む許可が無いときに、利用者に足してもらう */
    suspend fun load(
        ref: ProjectRef,
        asksScopes: Boolean,
    ): Project {
        val read = suspend { load(ref) }
        return if (asksScopes) gitHub.askingScopes(read) else read()
    }

    private suspend fun load(ref: ProjectRef): Project =
        gitHub
            .graphql<OwnerData>(PROJECT_QUERY) {
                put("login", ref.owner)
                put("number", ref.number)
            }.complete()
            .repositoryOwner.projectV2
            .toProject()
            .also { gitHub.titles.remember(ref.url, it.title) }

    /** 一覧などで読んだ、[ref] の題名 */
    fun knownTitle(ref: ProjectRef): String? = gitHub.titles[ref.url]

    /**
     * Project [id] の項目のうち、[filter] に合うものの、[after] の次のページ。Project で並べた順に返す。
     *
     * GitHub は、しまった項目を返さない。
     */
    suspend fun items(
        id: String,
        filter: String,
        after: String?,
    ): Nodes<ProjectItem> =
        gitHub
            .graphql<ItemsData>(ITEMS_QUERY) {
                put("id", id)
                put("query", filter)
                put("after", after)
            }.complete()
            .node.items
            .map { it.toItem() }
            .also { page -> gitHub.titles.remember(page.firstPage().mapNotNull { it.content.opened }) }

    /** Project [id] の最後に、下書きを足す */
    suspend fun createDraft(
        id: String,
        title: String,
        body: String,
    ): ProjectItem =
        gitHub
            .mutate<CreatedDraft>("addProjectV2DraftIssue", "projectItem { ${ItemNode.FIELDS} }") {
                put("projectId", id)
                put("title", title)
                put("body", body)
            }.projectItem
            .toItem()

    private companion object {
        const val PROJECT_QUERY = """
            query(${'$'}login: String!, ${'$'}number: Int!) {
              repositoryOwner(login: ${'$'}login) {
                ... on ProjectV2Owner { projectV2(number: ${'$'}number) { ${ProjectNode.FIELDS} } }
              }
            }
        """
        const val ITEMS_QUERY = """
            query(${'$'}id: ID!, ${'$'}query: String!, ${'$'}after: String) {
              node(id: ${'$'}id) {
                ... on ProjectV2 {
                  items(first: 100, after: ${'$'}after, query: ${'$'}query) {
                    ${Nodes.PAGE_INFO} nodes { ${ItemNode.FIELDS} }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class OwnerData(
    val repositoryOwner: OwnerNode,
)

@Serializable
private class OwnerNode(
    val projectV2: ProjectNode,
)

@Serializable
private class ItemsData(
    val node: ItemsNode,
)

@Serializable
private class ItemsNode(
    val items: Nodes<ItemNode>,
)

@Serializable
private class CreatedDraft(
    val projectItem: ItemNode,
)
