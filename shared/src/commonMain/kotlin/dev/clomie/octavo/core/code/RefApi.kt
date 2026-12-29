package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.pick.Choice
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 版の候補の、ブランチかタグ */
data class RefChoice(
    val name: String,
    val isTag: Boolean,
) : Choice {
    override val key get() = if (isTag) "tag:$name" else "branch:$name"

    override fun matches(word: String) = name.contains(word, ignoreCase = true)
}

/** GitHub の API がブランチを指すときに、名前の前に付けるもの */
const val BRANCH_PREFIX = "refs/heads/"

/** リポジトリのブランチとタグ */
class RefApi(
    private val gitHub: GitHubClient,
) {
    /** 名前が [word] に合うブランチ */
    suspend fun branches(
        repository: RepositoryRef,
        word: String,
    ): List<String> = read(repository, word, BRANCHES_QUERY).map { it.name }

    /** 名前が [word] に合うブランチとタグ。タグは、新しいものから順に、ブランチの後ろに並べる */
    suspend fun all(
        repository: RepositoryRef,
        word: String,
    ): List<RefChoice> =
        branches(repository, word).map { RefChoice(it, isTag = false) } +
            tags(repository, word).map { RefChoice(it, isTag = true) }

    /** 名前が [word] に合うタグ。新しいものから順に並べる */
    suspend fun tags(
        repository: RepositoryRef,
        word: String,
    ): List<String> = read(repository, word, TAGS_QUERY).map { it.name }

    /** [commit] を先端にした新しいブランチを作る。[repositoryId] は、作るリポジトリの ID である */
    suspend fun create(
        repositoryId: String,
        branch: String,
        commit: String,
    ) = gitHub.mutate("createRef") {
        put("repositoryId", repositoryId)
        put("name", BRANCH_PREFIX + branch)
        put("oid", commit)
    }

    /** [refId] は、消すブランチの ID である */
    suspend fun delete(refId: String) = gitHub.mutate("deleteRef") { put("refId", refId) }

    private suspend fun read(
        repository: RepositoryRef,
        word: String,
        query: String,
    ): List<RefNode> =
        gitHub
            .graphql<RefsData>(query) {
                put("owner", repository.owner)
                put("repo", repository.name)
                put("word", word)
            }.complete()
            .repository.refs
            ?.firstPage()
            .orEmpty()

    private companion object {
        const val BRANCHES_QUERY = $$"""
            query($owner: String!, $repo: String!, $word: String!) {
              repository(owner: $owner, name: $repo) {
                refs(refPrefix: "refs/heads/", first: 20, query: $word) { $${Nodes.PAGE_INFO} nodes { name } }
              }
            }
        """
        const val TAGS_QUERY = $$"""
            query($owner: String!, $repo: String!, $word: String!) {
              repository(owner: $owner, name: $repo) {
                refs(
                  refPrefix: "refs/tags/", first: 20, query: $word,
                  orderBy: { field: TAG_COMMIT_DATE, direction: DESC }
                ) { $${Nodes.PAGE_INFO} nodes { name } }
              }
            }
        """
    }
}

@Serializable
private class RefsData(
    val repository: RefsRepository,
)

@Serializable
private class RefsRepository(
    val refs: Nodes<RefNode>? = null,
)

@Serializable
private class RefNode(
    val name: String,
)
