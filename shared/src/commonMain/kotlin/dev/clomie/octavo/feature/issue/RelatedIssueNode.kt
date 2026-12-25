package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import kotlinx.serialization.Serializable

/** GraphQL の、別の Issue。問い合わせには [FIELDS] を使う */
@Serializable
internal class RelatedIssueNode(
    val id: String,
    val number: Int,
    private val title: String,
    private val state: String,
    private val stateReason: String? = null,
    private val repository: RepositoryNameNode,
) {
    /** [statusOf] は、ID から細かい状態を引く。引けなければ、開いているか閉じているかだけで見せる */
    fun toRelated(statusOf: (id: String) -> IssueStatus?) =
        RelatedIssue(
            id = id,
            ref = IssueRef(repository.owner.login, repository.name, number),
            title = title,
            status = statusOf(id) ?: IssueStatus.of(state, stateReason),
        )

    companion object {
        const val FIELDS =
            "id number title state stateReason(enableDuplicate: true) ${RepositoryNameNode.FIELDS}"
    }
}

@Serializable
internal class RepositoryNameNode(
    val name: String,
    val owner: OwnerNode,
) {
    @Serializable
    class OwnerNode(
        val login: String,
    )

    companion object {
        const val FIELDS = "repository { name owner { login } }"
    }
}
