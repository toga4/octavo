package dev.clomie.octavo.core.github

import io.ktor.http.encodeURLPath
import kotlinx.serialization.Serializable

/** Release の場所 */
@Serializable
data class ReleaseRef(
    val repository: RepositoryRef,
    val tag: String,
) {
    val url: String get() = "https://github.com/$repository/releases/tag/${tag.encodeURLPath()}"

    /** [previous] のタグからの差分を見せる、GitHub の Web の場所 */
    fun compareUrl(previous: String): String =
        "https://github.com/$repository/compare/${previous.encodeURLPath()}...${tag.encodeURLPath()}"
}
