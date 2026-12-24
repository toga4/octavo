package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** PR の場所 */
@Serializable
data class PullRequestRef(
    val owner: String,
    val repo: String,
    val number: Int,
) {
    val url: String get() = "https://github.com/$owner/$repo/pull/$number"
}
