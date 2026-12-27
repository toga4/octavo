package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.json.put

/** PR の base と先端のブランチを変える */
class BranchApi(
    private val gitHub: GitHubClient,
) {
    private val refs = RefApi(gitHub)

    suspend fun bases(
        pull: PullRequestRef,
        word: String,
    ): List<RefChoice> = refs.branches(pull.repository, word).map { RefChoice(it, isTag = false) }

    suspend fun setBase(
        pull: Pull,
        name: String,
    ) = gitHub.mutate("updatePullRequest") {
        put("pullRequestId", pull.id)
        put("baseRefName", name)
    }

    /** 画面に見せていたコミットの後に push があれば、GitHub は取り込みを断る */
    suspend fun update(
        pull: Pull,
        method: UpdateMethod,
    ) = gitHub.mutate("updatePullRequestBranch") {
        put("pullRequestId", pull.id)
        put("expectedHeadOid", pull.headCommit)
        put("updateMethod", method.name.uppercase())
    }

    /** [refId] は、消すブランチの ID である */
    suspend fun delete(refId: String) = gitHub.mutate("deleteRef") { put("refId", refId) }

    /** 消したブランチを、PR の最後のコミットから、[repositoryId] のリポジトリに作り直す */
    suspend fun restore(
        pull: Pull,
        repositoryId: String,
    ) = gitHub.mutate("createRef") {
        put("repositoryId", repositoryId)
        put("name", "refs/heads/${pull.head}")
        put("oid", pull.headCommit)
    }
}
