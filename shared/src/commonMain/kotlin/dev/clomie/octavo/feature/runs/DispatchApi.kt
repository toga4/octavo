package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.core.code.BRANCH_PREFIX
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.post
import dev.clomie.octavo.core.pick.NameChoice
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** あるブランチで、手動で実行できるワークフロー */
data class ManualWorkflows(
    val branch: String,
    val items: List<ManualWorkflow>,
)

class DispatchApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    /**
     * [branch] のワークフローのファイルを読む。null なら、既定のブランチを読む。
     *
     * GitHub の API は、手動で実行できるかと入力欄を返さない。
     */
    suspend fun workflows(
        repository: RepositoryRef,
        branch: String?,
    ): ManualWorkflows {
        val data =
            gitHub
                .graphql<FilesData>(FILES_QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("at", "${branch?.let { BRANCH_PREFIX + it } ?: "HEAD"}:.github/workflows")
                }.complete()
                .repository
        val files = data.`object`?.entries.orEmpty()
        val items =
            withContext(computation) {
                files.mapNotNull { file -> file.`object`?.text?.let { readManualWorkflow(file.name, it) } }
            }
        return ManualWorkflows(
            branch ?: data.defaultBranchRef?.name.orEmpty(),
            items.sortedBy { it.name.lowercase() },
        )
    }

    suspend fun environments(repository: RepositoryRef): List<NameChoice> =
        allPages { page ->
            gitHub
                .get<EnvironmentsPage>(
                    listOf("repos", repository.owner, repository.name, "environments"),
                    mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page"),
                ).environments
        }.map { NameChoice(it.name) }

    /** [branch] で [workflow] を始め、その実行を返す。GitHub が実行の番号を返さなければ null を返す */
    suspend fun start(
        repository: RepositoryRef,
        workflow: ManualWorkflow,
        branch: String,
        inputs: Map<String, String>,
    ): RunRef? {
        val (owner, name) = repository
        val path = listOf("repos", owner, name, "actions", "workflows", workflow.file, "dispatches")
        val started =
            gitHub.post<StartedNode>(path) {
                put("ref", branch)
                putJsonObject("inputs") { inputs.forEach { (key, value) -> put(key, value) } }
                put("return_run_details", true)
            }
        return started?.let { RunRef(repository, it.id) }
    }

    private companion object {
        const val FILES_QUERY = $$"""
            query($owner: String!, $repo: String!, $at: String!) {
              repository(owner: $owner, name: $repo) {
                defaultBranchRef { name }
                object(expression: $at) {
                  ... on Tree { entries { name object { ... on Blob { text } } } }
                }
              }
            }
        """
    }
}

@Serializable
private class FilesData(
    val repository: FilesRepository,
)

@Serializable
private class FilesRepository(
    val defaultBranchRef: BranchNode? = null,
    val `object`: TreeNode? = null,
)

@Serializable
private class BranchNode(
    val name: String,
)

@Serializable
private class TreeNode(
    val entries: List<FileNode>? = null,
)

@Serializable
private class FileNode(
    val name: String,
    val `object`: BlobNode? = null,
)

@Serializable
private class BlobNode(
    /** ディレクトリでは null */
    val text: String? = null,
)

@Serializable
private class EnvironmentsPage(
    val environments: List<EnvironmentNode>,
)

@Serializable
private class EnvironmentNode(
    val name: String,
)

@Serializable
private class StartedNode(
    @SerialName("workflow_run_id") val id: Long,
)
