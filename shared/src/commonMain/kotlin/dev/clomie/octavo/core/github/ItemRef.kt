package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** リポジトリの場所 */
@Serializable
data class RepositoryRef(
    val owner: String,
    val name: String,
) {
    override fun toString() = "$owner/$name"
}

/** REST API で、リポジトリの中の [rest] を指すパス */
internal fun RepositoryRef.path(vararg rest: String) = listOf("repos", owner, name) + rest

/** リポジトリの 1 つのコミットを見る場所 */
internal fun RepositoryRef.commitUrl(sha: String) = "https://github.com/$this/commit/$sha"

/** PR・Issue・Discussion の場所 */
sealed interface ItemRef {
    val owner: String
    val repo: String
    val number: Int
    val url: String
    val repository: RepositoryRef get() = RepositoryRef(owner, repo)

    /** リンクから開いたものは、GitHub が返す名前と大文字・小文字が違うことがある。番号は、PR・Issue・Discussion で重ならない */
    fun isSameAs(other: ItemRef): Boolean =
        number == other.number && owner.equals(other.owner, ignoreCase = true) &&
            repo.equals(other.repo, ignoreCase = true)
}

/**
 * PR か Issue の場所。担当者・Milestone・artifact は、この 2 つにだけ付けられる。
 *
 * どちらであるかを、画面の場所と一緒に端末に保存する。クラスを移しても前の版が保存した場所を読めるように、保存する名前を決めておく。
 */
@Serializable
sealed interface TrackedRef : ItemRef

/** PR の場所 */
@Serializable
@SerialName("pull")
data class PullRequestRef(
    override val owner: String,
    override val repo: String,
    override val number: Int,
) : TrackedRef {
    override val url: String get() = "https://github.com/$owner/$repo/pull/$number"
}

/** Issue の場所 */
@Serializable
@SerialName("issue")
data class IssueRef(
    override val owner: String,
    override val repo: String,
    override val number: Int,
) : TrackedRef {
    override val url: String get() = "https://github.com/$owner/$repo/issues/$number"
}

/** Discussion の場所 */
@Serializable
data class DiscussionRef(
    override val owner: String,
    override val repo: String,
    override val number: Int,
) : ItemRef {
    override val url: String get() = "https://github.com/$owner/$repo/discussions/$number"
}
