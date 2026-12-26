package dev.clomie.octavo.core.commit

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CheckedCommitNode
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitActorNode
import dev.clomie.octavo.core.github.Nodes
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
    private val oid: String,
    private val messageHeadline: String,
    private val committedDate: Instant,
    private val additions: Int,
    private val deletions: Int,
    private val author: GitActorNode? = null,
    private val statusCheckRollup: CommitNode.Rollup? = null,
) {
    fun toCommit() = Commit(oid, messageHeadline, author?.toActor() ?: Actor.Ghost, committedDate, additions, deletions)

    /** [FIELDS_WITH_CHECKS] で読んだときの、CI の結果 */
    fun checks() = CheckSummary.ofFirstPage(statusCheckRollup?.contexts ?: Nodes.none())

    companion object {
        const val FIELDS =
            "oid messageHeadline committedDate additions deletions author { ${GitActorNode.FIELDS} }"
        const val FIELDS_WITH_CHECKS = "$FIELDS ${CheckedCommitNode.FIELDS}"
    }
}
