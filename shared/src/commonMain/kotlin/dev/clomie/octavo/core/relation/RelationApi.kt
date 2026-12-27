package dev.clomie.octavo.core.relation

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.mutate
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Issue と、ほかの Issue や PR との関係を変える。引数は、すべて GraphQL の ID である */
class RelationApi(
    private val gitHub: GitHubClient,
) {
    /** 別の親があれば、[parentId] に付け替える */
    suspend fun setParent(
        issueId: String,
        parentId: String,
    ) = gitHub.mutate("addSubIssue") {
        put("issueId", parentId)
        put("subIssueId", issueId)
        put("replaceParent", true)
    }

    /** [childId] に別の親があれば、GitHub が断る。知らないうちに、別の Issue から外さないためである */
    suspend fun addSubIssue(
        issueId: String,
        childId: String,
    ) = gitHub.mutate("addSubIssue") {
        put("issueId", issueId)
        put("subIssueId", childId)
    }

    suspend fun removeSubIssue(
        issueId: String,
        childId: String,
    ) = gitHub.mutate("removeSubIssue") {
        put("issueId", issueId)
        put("subIssueId", childId)
    }

    /** [blockerId] を閉じるまで、[issueId] を進められないことにするか、やめる */
    suspend fun setBlocker(
        issueId: String,
        blockerId: String,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "addBlockedBy" else "removeBlockedBy") {
        put("issueId", issueId)
        put("blockingIssueId", blockerId)
    }

    /** [pullId] をマージしたときに、[issueId] を閉じるか、やめる */
    suspend fun setClosingPull(
        issueId: String,
        pullId: String,
        isOn: Boolean,
    ) = gitHub.mutate(if (isOn) "addCloseIssueReferences" else "removeCloseIssueReferences") {
        put("issueId", issueId)
        putJsonArray("pullRequestIds") { add(pullId) }
    }
}
