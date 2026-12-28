package dev.clomie.octavo.feature.projects

import dev.clomie.octavo.core.github.CountNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ProjectOwnerNode
import dev.clomie.octavo.core.github.ProjectRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Titled
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** 一覧の 1 件 */
data class ProjectSummary(
    val id: String,
    val ref: ProjectRef,
    override val title: String,
    val description: String?,
    val isClosed: Boolean,
    val isPublic: Boolean,
    val itemCount: Int,
    val updatedAt: Instant,
) : Titled {
    override val url get() = ref.url
}

/** Project の一覧を持つもの */
sealed interface ProjectPlace {
    /** 利用者か organization */
    data class Owner(
        val login: String,
    ) : ProjectPlace

    data class Repository(
        val ref: RepositoryRef,
    ) : ProjectPlace
}

class ProjectsApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [place] の Project のうち、[after] の次のページ。最後に変わったものから順に並べる。
     *
     * [asksScopes] なら、読む許可が無いときに、利用者に足してもらう。
     */
    suspend fun page(
        place: ProjectPlace,
        isClosed: Boolean,
        after: String?,
        asksScopes: Boolean,
    ): Nodes<ProjectSummary> {
        val read = suspend { page(place, isClosed, after) }
        return if (asksScopes) gitHub.askingScopes(read) else read()
    }

    private suspend fun page(
        place: ProjectPlace,
        isClosed: Boolean,
        after: String?,
    ): Nodes<ProjectSummary> {
        val variables: JsonObjectBuilder.() -> Unit = {
            put("query", if (isClosed) "is:closed" else "is:open")
            put("after", after)
        }
        val response =
            when (place) {
                is ProjectPlace.Owner -> {
                    gitHub.graphql<PlaceData>(OWNER_QUERY) {
                        variables()
                        put("login", place.login)
                    }
                }

                is ProjectPlace.Repository -> {
                    gitHub.graphql<PlaceData>(REPOSITORY_QUERY) {
                        variables()
                        put("owner", place.ref.owner)
                        put("repo", place.ref.name)
                    }
                }
            }
        return response
            .complete()
            .place.projectsV2
            .map { it.toSummary() }
            .also { gitHub.titles.remember(it.firstPage()) }
    }

    private companion object {
        const val PROJECTS = """
            projectsV2(first: 50, after: ${'$'}after, query: ${'$'}query, orderBy: {field: UPDATED_AT, direction: DESC}) {
              ${Nodes.PAGE_INFO}
              nodes {
                id number title shortDescription closed public updatedAt items { totalCount }
                owner { ${ProjectOwnerNode.FIELDS} }
              }
            }
        """
        const val OWNER_QUERY = """
            query(${'$'}login: String!, ${'$'}query: String!, ${'$'}after: String) {
              place: repositoryOwner(login: ${'$'}login) { ... on ProjectV2Owner { $PROJECTS } }
            }
        """
        const val REPOSITORY_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}query: String!, ${'$'}after: String) {
              place: repository(owner: ${'$'}owner, name: ${'$'}repo) { $PROJECTS }
            }
        """
    }
}

@Serializable
private class PlaceData(
    val place: PlaceNode,
)

@Serializable
private class PlaceNode(
    val projectsV2: Nodes<SummaryNode>,
)

@Serializable
private class SummaryNode(
    private val id: String,
    private val number: Int,
    private val title: String,
    private val shortDescription: String? = null,
    private val closed: Boolean,
    private val public: Boolean,
    private val updatedAt: Instant,
    private val items: CountNode,
    private val owner: ProjectOwnerNode,
) {
    fun toSummary() =
        ProjectSummary(
            id,
            owner.toRef(number),
            title,
            shortDescription?.ifBlank { null },
            closed,
            public,
            items.totalCount,
            updatedAt,
        )
}
