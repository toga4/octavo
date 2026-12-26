package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.post.PostNode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Instant

/**
 * GraphQL の、タイムラインの 1 つの出来事。
 *
 * どの項目があるかは、出来事の種類によって違う。種類ごとの問い合わせと読み方は、[ActivityType] に書く。
 * GraphQL は、型の違う項目を同じ名前で読めないため、種類によって型の違う項目には、問い合わせで別の名前を付ける。
 * コメントは、すべての項目を [CommentInNode] が [comment] に入れる。
 */
@Serializable
internal class ActivityNode(
    @SerialName("__typename") val type: String,
    val id: String = "",
    private val createdAt: Instant? = null,
    private val actor: ActorNode? = null,
    /** この PR のコミット */
    val commit: CommitNode? = null,
    /** マージしたコミットか、この PR や Issue を参照したコミット */
    val relatedCommit: CommitNode? = null,
    val fromRepository: RepositoryNode? = null,
    val base: String? = null,
    val before: String? = null,
    val value: String? = null,
    val beforeCommit: CommitNode? = null,
    val afterCommit: CommitNode? = null,
    val label: LabelNode? = null,
    /** 担当者・レビュアー・消したコメントを書いた人 */
    val person: ActorNode? = null,
    val review: ReviewNode? = null,
    val reviewState: String? = null,
    val closedAs: String? = null,
    val willCloseTarget: Boolean = false,
    private val item: ItemNode? = null,
    /** この PR や Issue を参照したもの。つながりでは、片方の端 */
    private val source: ItemNode? = null,
    /** つながりの、もう片方の端 */
    private val subject: ItemNode? = null,
    private val duplicateOf: ItemNode? = null,
    /** 閉じるきっかけになった PR かコミット */
    val closer: ItemNode? = null,
    val issueType: NamedNode? = null,
    val beforeType: NamedNode? = null,
    val field: NamedNode? = null,
    val fieldValue: String? = null,
    val beforeFieldValue: String? = null,
    val deployment: DeploymentNode? = null,
    val comment: PostNode? = null,
    /** コメントかレビューの文。[LatestApi] だけが読む */
    val text: String? = null,
    /** レビューに含むコードへのコメント。[LatestApi] だけが読む */
    val remarks: Nodes<RemarkNode>? = null,
) {
    val at: Instant? get() = createdAt ?: commit?.committedDate

    val author: Actor? get() = actor?.toActor() ?: commit?.author?.toActor()

    /** 出来事が指す、別の PR と Issue。つながりでは、開いている PR や Issue 自身も含む */
    val items: List<ItemNode> get() = listOfNotNull(item, source, subject, duplicateOf, closer)

    @Serializable
    class RemarkNode(
        val text: String,
    )

    @Serializable
    class CommitNode(
        val oid: String,
        val messageHeadline: String = "",
        val committedDate: Instant? = null,
        val author: GitAuthorNode? = null,
        private val repository: RepositoryNode? = null,
    ) {
        fun toRelated() = RelatedCommit(oid, repository?.toRef())

        companion object {
            const val FIELDS = "oid messageHeadline repository { ${RepositoryNode.FIELDS} }"
        }
    }

    /** コミットを書いた人。GitHub の利用者と結び付かなければ、Git に書かれた名前で示す */
    @Serializable
    class GitAuthorNode(
        private val name: String? = null,
        private val avatarUrl: String? = null,
        private val user: ActorNode? = null,
    ) {
        fun toActor() = user?.toActor() ?: Actor(name.orEmpty(), avatarUrl, isPerson = true, hasPage = false)
    }

    @Serializable
    class ReviewNode(
        val author: ActorNode? = null,
    )

    @Serializable
    class NamedNode(
        val name: String? = null,
    )

    @Serializable
    class DeploymentNode(
        val environment: String? = null,
    )

    @Serializable
    class RepositoryNode(
        private val name: String,
        private val owner: OwnerNode,
    ) {
        fun toRef() = RepositoryRef(owner.login, name)

        companion object {
            const val FIELDS = "name owner { login }"
        }
    }

    @Serializable
    class OwnerNode(
        val login: String,
    )

    /** 別の PR か Issue。閉じるきっかけになったコミットも、この形で受け取る。そのときは番号が無い */
    @Serializable
    class ItemNode(
        val id: String = "",
        private val number: Int? = null,
        private val title: String = "",
        val issueState: String? = null,
        private val stateReason: String? = null,
        private val pullState: String? = null,
        private val isDraft: Boolean = false,
        private val repository: RepositoryNode? = null,
        private val oid: String? = null,
    ) {
        fun toCommit(): RelatedCommit? = oid?.let { RelatedCommit(it, repository?.toRef()) }

        /** [statuses] は、Issue の細かい状態。無ければ、開いているか閉じているかだけで見せる */
        fun toItem(statuses: Map<String, IssueStatus>): RelatedItem? {
            val (owner, name) = repository?.toRef() ?: return null
            if (number == null) return null
            if (pullState != null) {
                val ref = PullRequestRef(owner, name, number)
                return RelatedItem.Pull(ref, title, PullState.of(pullState, isDraft))
            }
            val status = statuses[id] ?: IssueStatus.of(issueState.orEmpty(), stateReason)
            return RelatedItem.Issue(IssueRef(owner, name, number), title, status)
        }

        companion object {
            const val ISSUE_FIELDS =
                "id number title issueState: state stateReason(enableDuplicate: true) " +
                    "repository { ${RepositoryNode.FIELDS} }"
            const val PULL_FIELDS =
                "id number title pullState: state isDraft repository { ${RepositoryNode.FIELDS} }"

            /** PR と Issue のどちらにもなる項目に使う */
            const val FIELDS = "... on Issue { $ISSUE_FIELDS } ... on PullRequest { $PULL_FIELDS }"
        }
    }
}

/** 出来事と並ぶコメントの項目を、[ActivityNode.comment] にまとめる */
internal object CommentInNode : JsonTransformingSerializer<ActivityNode>(ActivityNode.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement {
        val type = element.jsonObject.getValue(TYPE)
        if (type.jsonPrimitive.content != ActivityType.Comment.name) return element
        return JsonObject(mapOf(TYPE to type, "comment" to element))
    }

    private const val TYPE = "__typename"
}
