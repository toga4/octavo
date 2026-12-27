package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

/** 持ち主の名前だけを読む、リポジトリの場所。REST と GraphQL のどちらの応答も、この形で受け取れる */
@Serializable
class RepositoryNameNode(
    private val name: String,
    private val owner: OwnerNode,
) {
    fun toRef() = RepositoryRef(owner.login, name)

    /** このリポジトリの [number] 番の Issue */
    fun issue(number: Int) = IssueRef(owner.login, name, number)

    /** このリポジトリの [number] 番の PR */
    fun pull(number: Int) = PullRequestRef(owner.login, name, number)

    @Serializable
    class OwnerNode(
        val login: String,
    )

    companion object {
        const val FIELDS_OF_REPOSITORY = "name owner { login }"

        /** PR と Issue から、それを含むリポジトリを読む */
        const val FIELDS = "repository { $FIELDS_OF_REPOSITORY }"
    }
}
