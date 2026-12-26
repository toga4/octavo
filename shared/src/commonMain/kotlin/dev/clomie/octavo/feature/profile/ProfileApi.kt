package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.optional
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

class ProfileApi(
    private val gitHub: GitHubClient,
    private val documents: DocumentApi,
) {
    /**
     * [login] のページ。null なら、ログインしている利用者のページ。利用者も organization も無ければ null を返す。
     *
     * organization の決まりで一部の項目だけが読めないことがあるため、読めた項目を見せる。
     */
    suspend fun load(login: String?): Profile? {
        val owner =
            if (login == null) {
                gitHub.graphql<ViewerData>(VIEWER_QUERY).readable.viewer
            } else {
                gitHub.graphql<OwnerData>(OWNER_QUERY) { put("login", login) }.readable.repositoryOwner
            }
        return owner?.toProfile()
    }

    suspend fun extras(profile: Profile): ProfileExtras =
        coroutineScope {
            val readme = async { readme(profile) }
            // GraphQL の email は、ログインで頼んでいない権限が要る
            val email =
                when (profile.crowd) {
                    is Crowd.Follows -> optional { gitHub.get<PublicUser>("users", profile.actor.name).email }
                    is Crowd.Members -> null
                }
            ProfileExtras(readme.await(), email?.ifBlank { null })
        }

    /** 利用者は自分と同じ名前のリポジトリに、organization は `.github` に、ページに載せる文書を置く */
    private suspend fun readme(profile: Profile): ProfileReadme? {
        val login = profile.actor.name
        val isPerson = profile.crowd is Crowd.Follows
        val root = CodePlace(RepositoryRef(login, if (isPerson) login else ORGANIZATION_REPOSITORY))
        val commit = publicHead(root.repository) ?: return null
        val document =
            if (isPerson) {
                documents.readme(root, commit)
            } else {
                optional { documents.read(root.at(ORGANIZATION_README), commit) }
            } ?: return null
        return ProfileReadme(
            document,
            root.at(document.path).url(),
            "${root.repository.name}/${document.path}",
        )
    }

    /** 公開しているリポジトリの、既定のブランチの最新のコミット。非公開のものは、Web でもページに載らない */
    private suspend fun publicHead(ref: RepositoryRef): String? {
        val repository =
            gitHub
                .graphql<HeadData>(HEAD_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.name)
                }.readable
                .repository
        return repository
            ?.takeUnless { it.isPrivate }
            ?.defaultBranchRef
            ?.target
            ?.oid
    }

    private companion object {
        const val ORGANIZATION_REPOSITORY = ".github"
        const val ORGANIZATION_README = "profile/README.md"
        const val VIEWER_QUERY = "query { viewer { __typename ${OwnerNode.USER_FIELDS} } }"
        const val OWNER_QUERY = """
            query(${'$'}login: String!) {
              repositoryOwner(login: ${'$'}login) {
                __typename
                ... on User { ${OwnerNode.USER_FIELDS} }
                ... on Organization { ${OwnerNode.ORGANIZATION_FIELDS} }
              }
            }
        """
        const val HEAD_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) { isPrivate defaultBranchRef { target { oid } } }
            }
        """
    }
}

@Serializable
private class ViewerData(
    val viewer: OwnerNode,
)

@Serializable
private class OwnerData(
    val repositoryOwner: OwnerNode? = null,
)

@Serializable
private class PublicUser(
    val email: String? = null,
)

@Serializable
private class HeadData(
    val repository: HeadNode? = null,
)

@Serializable
private class HeadNode(
    val isPrivate: Boolean,
    val defaultBranchRef: HeadBranch? = null,
)

@Serializable
private class HeadBranch(
    val target: HeadCommit? = null,
)

@Serializable
private class HeadCommit(
    val oid: String,
)
