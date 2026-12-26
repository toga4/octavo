package dev.clomie.octavo.core.commit

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitActorNode
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** 一覧に並べるコミット 1 つ */
data class Commit(
    val sha: String,
    /** コミットの文の 1 行目 */
    val title: String,
    val author: Actor,
    val committedAt: Instant,
    val additions: Int,
    val deletions: Int,
)

/** GraphQL の `Commit` を受け取る形。問い合わせには [FIELDS] を使う */
@Serializable
class CommitItemNode(
    val id: String,
    private val oid: String,
    private val messageHeadline: String,
    private val committedDate: Instant,
    private val additions: Int,
    private val deletions: Int,
    private val author: GitActorNode? = null,
) {
    fun toCommit() = Commit(oid, messageHeadline, author?.toActor() ?: Actor.Ghost, committedDate, additions, deletions)

    companion object {
        const val FIELDS =
            "id oid messageHeadline committedDate additions deletions author { ${GitActorNode.FIELDS} }"
    }
}
