package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** GraphQL の一覧の、件数だけを受け取る形 */
@Serializable
class CountNode(
    val totalCount: Int,
)
