package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** GitHub がログインのときに返すトークンの組。data class にすると toString がトークンを含み、ログに出るおそれがある */
@Serializable
class Credentials(
    val token: String,
    /** 期限の切れた [token] を、新しい組に替えるためのもの。1 回だけ使える。期限の無いトークンには付かない */
    val refreshToken: String? = null,
) {
    /** 端末に保存する形 */
    internal fun encode(): String = GitHubJson.encodeToString(this)

    internal companion object {
        /** 前の版は、トークンだけを保存していた */
        fun decode(saved: String): Credentials =
            if (saved.startsWith("{")) GitHubJson.decodeFromString(saved) else Credentials(saved)
    }
}
