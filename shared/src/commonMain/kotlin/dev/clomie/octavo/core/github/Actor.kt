package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 利用者・bot・チーム */
data class Actor(
    val name: String,
    val avatarUrl: String?,
    val isPerson: Boolean,
) {
    companion object {
        /** 退会した利用者。GitHub の画面と同じ名前で示す */
        val Ghost = Actor("ghost", avatarUrl = null, isPerson = true)
    }
}

/** GraphQL の Actor と RequestedReviewer を受け取る形。問い合わせには [FIELDS] か [REVIEWER_FIELDS] を使う */
@Serializable
class ActorNode(
    @SerialName("__typename") private val type: String,
    private val login: String? = null,
    private val name: String? = null,
    private val avatarUrl: String? = null,
) {
    fun toActor() = Actor(login ?: name ?: "ghost", avatarUrl, isPerson = type == "User" || type == "Mannequin")

    companion object {
        const val FIELDS = "__typename login avatarUrl(size: 64)"
        const val REVIEWER_FIELDS =
            "__typename " +
                "... on User { login avatarUrl(size: 64) } " +
                "... on Bot { login avatarUrl(size: 64) } " +
                "... on Mannequin { login avatarUrl(size: 64) } " +
                "... on Team { name avatarUrl(size: 64) }"
    }
}
