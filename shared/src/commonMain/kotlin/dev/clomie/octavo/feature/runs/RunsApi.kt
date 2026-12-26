package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.core.actions.RunNode
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.listing.ListPage
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.pick.ActorChoice
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.time.Duration
import kotlin.time.Instant

/** 一覧の 1 件 */
data class RunItem(
    val ref: RunRef,
    val workflow: String,
    val number: Int,
    val title: String,
    val state: RunState,
    /** 始めたできごとの、GitHub での名前 */
    val event: String,
    val branch: String?,
    val actor: Actor,
    val startedAt: Instant,
    /** 終わったか、承認を待って止まった時刻。動いていれば null */
    val stoppedAt: Instant?,
) {
    /** 動いた時間。順番を待っている間は、まだ動いていないため null */
    fun elapsed(now: Instant): Duration? =
        if (state == RunState.Queued) null else ((stoppedAt ?: now) - startedAt).coerceAtLeast(Duration.ZERO)
}

class RunsApi(
    private val gitHub: GitHubClient,
) {
    /** [filter] に合う実行の、[page] ページ目。新しいものから順に並ぶ */
    suspend fun page(
        repository: RepositoryRef,
        filter: RunFilter,
        page: Int,
    ): ListPage<RunItem> {
        val place = filter.workflow?.let { listOf("workflows", "${it.id}") }.orEmpty() + "runs"
        val paging =
            mapOf(
                "per_page" to "${PagedReader.PAGE_SIZE}",
                "page" to "$page",
                "exclude_pull_requests" to "true",
            )
        val runs = gitHub.get<RunsPage>(repository.actionsPath + place, filter.query + paging).runs
        return ListPage(runs.map { it.toItem(repository) }, hasMore = runs.size == PagedReader.PAGE_SIZE)
    }

    suspend fun workflows(repository: RepositoryRef): List<Workflow> =
        allPages { page ->
            gitHub
                .get<WorkflowsPage>(
                    repository.actionsPath + "workflows",
                    mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page"),
                ).workflows
        }.map { Workflow(it.id, it.name, it.path.substringAfterLast('/'), isActive = it.state == "active") }
            // 止めたワークフローを選ぶことは少ない
            .sortedByDescending { it.isActive }

    /** 名前が [word] に合うブランチ */
    suspend fun branches(
        repository: RepositoryRef,
        word: String,
    ): List<NameChoice> =
        gitHub
            .graphql<BranchesData>(BRANCHES_QUERY) { find(repository, word) }
            .complete()
            .repository.refs
            ?.firstPage()
            .orEmpty()
            .map { NameChoice(it.name) }

    /** ワークフローを動かせる人のうち、名前が [word] に合う人 */
    suspend fun people(
        repository: RepositoryRef,
        word: String,
    ): List<ActorChoice> =
        gitHub
            .graphql<PeopleData>(PEOPLE_QUERY) { find(repository, word) }
            .complete()
            .repository.assignableUsers
            .firstPage()
            .map { ActorChoice(it.toActor(), it.displayName) }

    private fun JsonObjectBuilder.find(
        repository: RepositoryRef,
        word: String,
    ) {
        put("owner", repository.owner)
        put("repo", repository.name)
        put("word", word)
    }

    private val RepositoryRef.actionsPath get() = listOf("repos", owner, name, "actions")

    private companion object {
        const val BRANCHES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}word: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                refs(refPrefix: "refs/heads/", first: 20, query: ${'$'}word) { ${Nodes.PAGE_INFO} nodes { name } }
              }
            }
        """
        const val PEOPLE_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}word: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                assignableUsers(first: 20, query: ${'$'}word) {
                  ${Nodes.PAGE_INFO} nodes { ${ActorNode.USER_FIELDS} }
                }
              }
            }
        """
    }
}

private fun RunNode.toItem(repository: RepositoryRef) =
    RunItem(
        ref = RunRef(repository, id),
        workflow = name.orEmpty(),
        number = number,
        title = title,
        state = state,
        event = event,
        branch = branch,
        actor = toActor(),
        startedAt = startedAt,
        stoppedAt = updatedAt.takeUnless { state == RunState.Queued || state == RunState.Running },
    )

@Serializable
private class RunsPage(
    @SerialName("workflow_runs") val runs: List<RunNode>,
)

@Serializable
private class WorkflowsPage(
    val workflows: List<WorkflowNode>,
)

@Serializable
private class WorkflowNode(
    val id: Long,
    val name: String,
    val path: String,
    val state: String,
)

@Serializable
private class BranchesData(
    val repository: BranchesRepository,
)

@Serializable
private class BranchesRepository(
    val refs: Nodes<RefNode>? = null,
)

@Serializable
private class RefNode(
    val name: String,
)

@Serializable
private class PeopleData(
    val repository: PeopleRepository,
)

@Serializable
private class PeopleRepository(
    val assignableUsers: Nodes<ActorNode>,
)
