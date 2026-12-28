package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** REST API の利用者・organization・bot */
@Serializable
class UserNode(
    private val login: String,
    @SerialName("avatar_url") private val avatarUrl: String? = null,
    private val type: String? = null,
) {
    fun toActor() =
        Actor(
            login,
            avatarUrl?.let(::smallAvatar),
            isPerson = type != "Bot" && type != "Organization",
            hasPage = type != "Bot",
        )
}

/** GraphQL の `avatarUrl(size: 64)` と同じ大きさにする。REST API は、元の大きさの画像の URL を返す */
private fun smallAvatar(url: String) = url + (if ('?' in url) "&" else "?") + "s=64"
