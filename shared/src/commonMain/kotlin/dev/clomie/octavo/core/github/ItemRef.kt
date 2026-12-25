package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** PR か Issue の場所 */
sealed interface ItemRef {
    val owner: String
    val repo: String
    val number: Int
    val url: String
}

/** PR の場所 */
@Serializable
data class PullRequestRef(
    override val owner: String,
    override val repo: String,
    override val number: Int,
) : ItemRef {
    override val url: String get() = "https://github.com/$owner/$repo/pull/$number"

    /** リンクから開いた PR は、GitHub が返す名前と大文字・小文字が違うことがある */
    fun isSameAs(other: PullRequestRef): Boolean =
        number == other.number && owner.equals(other.owner, ignoreCase = true) &&
            repo.equals(other.repo, ignoreCase = true)
}

/** Issue の場所 */
@Serializable
data class IssueRef(
    override val owner: String,
    override val repo: String,
    override val number: Int,
) : ItemRef {
    override val url: String get() = "https://github.com/$owner/$repo/issues/$number"
}
