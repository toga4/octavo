package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.RepositoryNode
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.WRITERS
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.github.viewerRepositories
import dev.clomie.octavo.core.pick.Choice
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** Issue を移す先のリポジトリ */
data class TransferTarget(
    val id: String,
    val repository: RepositoryRef,
) : Choice {
    override val key: String get() = id

    override fun matches(word: String): Boolean = "$repository".contains(word, ignoreCase = true)
}

/** Issue を、別のリポジトリへ移すか、消す */
class IssueMoveApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [from] の Issue を移せるリポジトリ。最後に push があったものから順に並べる。
     *
     * GitHub は、別の持ち主のリポジトリと、非公開のリポジトリから公開しているリポジトリへの移動を断る。
     */
    suspend fun targets(from: RepositoryRef): List<TransferTarget> {
        val all = gitHub.viewerRepositories<TargetNode>(TargetNode.FIELDS, "hasIssuesEnabled: true")
        val isFromPrivate = all.find { it.isAt(from) }?.isPrivate == true
        return all
            .filter { it.canWrite && !it.isAt(from) && it.isOwnedBy(from.owner) && (it.isPrivate || !isFromPrivate) }
            .map { TransferTarget(it.id, it.toRef()) }
    }

    /** [issueId] を [target] へ移し、新しい場所を返す */
    suspend fun transfer(
        issueId: String,
        target: TransferTarget,
    ): IssueRef {
        val moved =
            gitHub.mutate<TransferredNode>("transferIssue", "issue { number ${RepositoryNode.FIELDS} }") {
                put("issueId", issueId)
                put("repositoryId", target.id)
            }
        val repository = moved.issue.repository.toRef()
        return IssueRef(repository.owner, repository.name, moved.issue.number)
    }

    suspend fun delete(issueId: String) = gitHub.mutate("deleteIssue") { put("issueId", issueId) }
}

@Serializable
private class TargetNode(
    val id: String,
    val isPrivate: Boolean,
    private val viewerPermission: String? = null,
    private val name: String,
    private val owner: ActorNode,
) {
    val canWrite: Boolean get() = viewerPermission in WRITERS

    fun toRef() = RepositoryRef(owner.toActor().name, name)

    fun isAt(ref: RepositoryRef) = "${toRef()}".equals("$ref", ignoreCase = true)

    fun isOwnedBy(name: String) = toRef().owner.equals(name, ignoreCase = true)

    companion object {
        const val FIELDS = "id isPrivate viewerPermission ${RepositoryNode.FIELDS_OF_REPOSITORY}"
    }
}

@Serializable
private class TransferredNode(
    val issue: MovedNode,
)

@Serializable
private class MovedNode(
    val number: Int,
    val repository: RepositoryNode,
)
