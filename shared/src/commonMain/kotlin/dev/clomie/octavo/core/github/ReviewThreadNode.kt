package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** GraphQL の `reviewThreads` から、解決したかどうかだけを読む形。問い合わせには [FIELDS] を使う */
@Serializable
class ReviewThreadNode(
    private val isResolved: Boolean,
) {
    companion object {
        const val FIELDS = "reviewThreads(first: 100) { ${Nodes.PAGE_INFO} nodes { isResolved } }"

        fun countUnresolved(threads: Nodes<ReviewThreadNode>): PartialCount = threads.count { !it.isResolved }
    }
}
