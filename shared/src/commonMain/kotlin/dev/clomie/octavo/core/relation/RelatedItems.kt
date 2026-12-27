package dev.clomie.octavo.core.relation

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.pick.Choice
import kotlinx.serialization.Serializable

/** 親の Issue・sub-issue・元の Issue のような、別の Issue */
data class RelatedIssue(
    val id: String,
    val ref: IssueRef,
    val title: String,
    val status: IssueStatus,
    /** PR の本文に書いた `Closes #番号` などでつながっている。GitHub は、本文を直すまで、つながりを外さない */
    val isLinkedByText: Boolean = false,
) : Choice {
    override val key get() = id

    override fun matches(word: String) = matchesItem(ref, title, word)
}

/** Issue とつながっている PR */
data class RelatedPull(
    val id: String,
    val ref: PullRequestRef,
    val title: String,
    val state: PullState,
    /** [RelatedIssue.isLinkedByText] と同じ */
    val isLinkedByText: Boolean = false,
) : Choice {
    override val key get() = id

    override fun matches(word: String) = matchesItem(ref, title, word)
}

/** 番号が [word] から始まるか、[title] が [word] の言葉をすべて含む */
private fun matchesItem(
    ref: ItemRef,
    title: String,
    word: String,
): Boolean =
    "#${ref.number}".startsWith("#" + word.removePrefix("#")) ||
        word.split(' ', '\u3000').all { title.contains(it, ignoreCase = true) }

/** GraphQL の、別の Issue。問い合わせには [FIELDS] を使う */
@Serializable
class RelatedIssueNode(
    val id: String,
    val number: Int,
    private val title: String,
    private val state: String,
    private val stateReason: String? = null,
    private val repository: RepositoryNameNode,
) {
    /**
     * [statusOf] は、ID から細かい状態を引く。引けなければ、開いているか閉じているかだけで見せる。
     *
     * PR が閉じる Issue では、[manual] に、手でつないだものを渡す。
     */
    fun toRelated(
        statusOf: (id: String) -> IssueStatus?,
        manual: Nodes<LinkedNode>? = null,
    ) = RelatedIssue(
        id = id,
        ref = IssueRef(repository.owner.login, repository.name, number),
        title = title,
        status = statusOf(id) ?: IssueStatus.of(state, stateReason),
        isLinkedByText = manual.lacks(id),
    )

    companion object {
        const val FIELDS =
            "id number title state stateReason(enableDuplicate: true) ${RepositoryNameNode.FIELDS}"
    }
}

@Serializable
class RepositoryNameNode(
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

@Serializable
class RelatedPullNode(
    val id: String,
    private val number: Int,
    private val title: String,
    private val state: String,
    private val isDraft: Boolean,
    private val repository: RepositoryNameNode,
) {
    /** [manual] は、手でつないだものである */
    fun toRelated(manual: Nodes<LinkedNode>? = null) =
        RelatedPull(
            id = id,
            ref = PullRequestRef(repository.owner.login, repository.name, number),
            title = title,
            state = PullState.of(state, isDraft),
            isLinkedByText = manual.lacks(id),
        )

    companion object {
        const val FIELDS = "id number title state isDraft ${RepositoryNameNode.FIELDS}"
    }
}

/** PR と Issue の、手でつないだつながりの相手 */
@Serializable
class LinkedNode(
    internal val id: String,
)

private fun Nodes<LinkedNode>?.lacks(id: String): Boolean = this != null && firstPage().none { it.id == id }
