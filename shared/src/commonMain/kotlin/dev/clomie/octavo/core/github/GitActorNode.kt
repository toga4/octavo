package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** GraphQL の GitActor を受け取る形。問い合わせには [FIELDS] を使う */
@Serializable
class GitActorNode(
    private val name: String? = null,
    private val avatarUrl: String? = null,
    /** コミットに書いたメールアドレスが GitHub の利用者のものでなければ、null になる */
    private val user: ActorNode? = null,
) {
    fun toActor(): Actor? = user?.toActor() ?: name?.let { Actor(it, avatarUrl, isPerson = true, hasPage = false) }

    companion object {
        const val FIELDS = "name avatarUrl(size: 64) user { ${ActorNode.FIELDS} }"
    }
}
