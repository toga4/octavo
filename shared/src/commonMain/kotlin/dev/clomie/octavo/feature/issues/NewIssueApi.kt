package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

class NewIssueApi(
    private val gitHub: GitHubClient,
) {
    /** 利用者がかかわり、Issue を作れるリポジトリ。最後に push があったものから順に並べる */
    suspend fun repositories(): List<RepositoryRef> =
        page(after = null).all(::page).map { RepositoryRef(it.owner.toActor().name, it.name) }

    private suspend fun page(after: String?): Nodes<ChoiceNode> =
        gitHub
            .graphql<ViewerData>(REPOSITORIES_QUERY) { put("after", after) }
            .complete()
            .viewer.repositories

    /**
     * [repository] で選べる雛形。1 つも無ければ、[IssueTemplate.Blank] だけを返す。
     *
     * 質問に答える形の雛形 (issue forms) は、GitHub の API が返さない。
     */
    suspend fun templates(repository: RepositoryRef): List<IssueTemplate> {
        val node = repository(repository)
        val templates =
            node.issueTemplates.orEmpty().map {
                // GitHub の Web で書いた文の改行は CRLF になる
                IssueTemplate(it.name, it.title.orEmpty(), it.body.orEmpty().replace("\r\n", "\n"))
            }
        return if (node.isBlankIssuesEnabled || templates.isEmpty()) templates + IssueTemplate.Blank else templates
    }

    /** Issue を作り、その場所を返す。[template] を渡すと、雛形が決めるラベルと担当者を GitHub が付ける */
    suspend fun create(
        repository: RepositoryRef,
        template: IssueTemplate,
        title: String,
        body: String,
    ): IssueRef {
        val id = repository(repository).id
        val created =
            gitHub.mutate<CreatedNode>("createIssue", "issue { number }") {
                put("repositoryId", id)
                put("title", title)
                put("body", body)
                if (template != IssueTemplate.Blank) put("issueTemplate", template.name)
            }
        return IssueRef(repository.owner, repository.name, created.issue.number)
    }

    private suspend fun repository(ref: RepositoryRef): RepositoryNode =
        gitHub
            .graphql<RepositoryData>(REPOSITORY_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.name)
            }.complete()
            .repository

    private companion object {
        const val REPOSITORIES_QUERY = """
            query(${'$'}after: String) {
              viewer {
                repositories(
                  first: 100, after: ${'$'}after, isArchived: false, hasIssuesEnabled: true,
                  affiliations: [OWNER, COLLABORATOR, ORGANIZATION_MEMBER],
                  ownerAffiliations: [OWNER, COLLABORATOR, ORGANIZATION_MEMBER],
                  orderBy: {field: PUSHED_AT, direction: DESC}
                ) {
                  ${Nodes.PAGE_INFO}
                  nodes { name owner { ${ActorNode.FIELDS} } }
                }
              }
            }
        """
        const val REPOSITORY_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                id isBlankIssuesEnabled
                issueTemplates { name title body }
              }
            }
        """
    }
}

@Serializable
private class ViewerData(
    val viewer: ViewerNode,
)

@Serializable
private class ViewerNode(
    val repositories: Nodes<ChoiceNode>,
)

@Serializable
private class ChoiceNode(
    val name: String,
    val owner: ActorNode,
)

@Serializable
private class RepositoryData(
    val repository: RepositoryNode,
)

@Serializable
private class RepositoryNode(
    val id: String,
    val isBlankIssuesEnabled: Boolean,
    val issueTemplates: List<TemplateNode>? = null,
)

@Serializable
private class TemplateNode(
    val name: String,
    val title: String? = null,
    val body: String? = null,
)

@Serializable
private class CreatedNode(
    val issue: NumberNode,
)

@Serializable
private class NumberNode(
    val number: Int,
)
