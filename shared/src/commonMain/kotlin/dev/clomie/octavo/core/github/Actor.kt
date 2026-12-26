package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 利用者・bot・チーム */
data class Actor(
    /** 利用者と bot のログイン名。チームでは `organization/チーム` */
    val name: String,
    val avatarUrl: String?,
    val isPerson: Boolean,
    /**
     * GitHub に自分のページがある。
     *
     * bot のログイン名は、関係の無い利用者や organization の名前と重なることがあるため、名前だけでは決められない。
     */
    val hasPage: Boolean = isPerson,
) {
    /** ログイン名には `/` を使えない */
    val isTeam: Boolean get() = '/' in name

    /** GitHub の Web でのページ */
    val url: String? get() = if (hasPage) "https://github.com/$name" else null

    companion object {
        /** 退会した利用者。GitHub の画面と同じ名前で示す */
        val Ghost = Actor("ghost", avatarUrl = null, isPerson = true, hasPage = false)
    }
}

/** GraphQL の Actor と RequestedReviewer を受け取る形。問い合わせには [FIELDS] か [REVIEWER_FIELDS] を使う */
@Serializable
class ActorNode(
    @SerialName("__typename") private val type: String,
    private val login: String? = null,
    private val combinedSlug: String? = null,
    private val avatarUrl: String? = null,
    /** [REVIEWER_FIELDS] だけが読む。チームの画像は null になり得る。GraphQL は、null になり得る値と、ならない値を、同じ名前で読めない */
    private val teamAvatarUrl: String? = null,
    /** [USER_FIELDS] と [PERSON_FIELDS] だけが読む */
    val id: String = "",
    /** 利用者が GitHub に登録した名前か、チームの名前。選ぶ一覧の問い合わせだけが読む */
    private val name: String? = null,
) {
    val displayName: String? get() = name?.ifBlank { null }

    fun toActor() =
        Actor(
            login ?: combinedSlug ?: "ghost",
            avatarUrl ?: teamAvatarUrl,
            isPerson = type == "User" || type == "Mannequin",
            hasPage = login != null && (type == "User" || type == "Organization"),
        )

    companion object {
        const val FIELDS = "__typename login avatarUrl(size: 64)"
        const val REVIEWER_FIELDS =
            "__typename " +
                "... on User { login avatarUrl(size: 64) } " +
                "... on Bot { login avatarUrl(size: 64) } " +
                "... on Mannequin { login avatarUrl(size: 64) } " +
                "... on Team { combinedSlug teamAvatarUrl: avatarUrl(size: 64) }"

        /** 選ぶ一覧に並べる利用者。GraphQL の `User` の一覧に使う */
        const val USER_FIELDS = "__typename id login name avatarUrl(size: 64)"

        /** 選ぶ一覧に並べる利用者と bot。GraphQL の `Actor` に使う */
        const val PERSON_FIELDS =
            "__typename " +
                "... on User { id login name avatarUrl(size: 64) } " +
                "... on Bot { id login avatarUrl(size: 64) } " +
                "... on Mannequin { id login avatarUrl(size: 64) }"
    }
}
