package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** リポジトリを持つ organization か利用者の、名前と画像を読む */
class OwnerApi(
    private val gitHub: GitHubClient,
) {
    /** 名前を変えたか退会した持ち主と、読めなかった持ち主は null。アイコンのために、一覧の読み込みを失敗させない */
    suspend fun load(login: String): Actor? =
        try {
            gitHub
                .graphql<OwnerData>(QUERY) { put("login", login) }
                .readable
                .repositoryOwner
                ?.toActor()
        } catch (_: GitHubException) {
            null
        }

    private companion object {
        const val QUERY = """
            query(${'$'}login: String!) { repositoryOwner(login: ${'$'}login) { ${ActorNode.FIELDS} } }
        """
    }
}

@Serializable
private class OwnerData(
    val repositoryOwner: ActorNode? = null,
)
