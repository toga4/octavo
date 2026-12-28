package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 利用者か organization が持つ、1 つの Project */
@Serializable
data class ProjectRef(
    val owner: String,
    val isOrganization: Boolean,
    val number: Int,
) {
    val url: String get() = "https://github.com/${if (isOrganization) "orgs" else "users"}/$owner/projects/$number"
}

/** GraphQL の、Project の持ち主。問い合わせには [FIELDS] を使う */
@Serializable
class ProjectOwnerNode(
    @SerialName("__typename") private val type: String,
    private val login: String,
) {
    fun toRef(number: Int) = ProjectRef(login, isOrganization = type == "Organization", number)

    companion object {
        const val FIELDS = "__typename ... on User { login } ... on Organization { login }"
    }
}
