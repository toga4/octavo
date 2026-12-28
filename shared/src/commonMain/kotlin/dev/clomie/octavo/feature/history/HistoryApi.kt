package dev.clomie.octavo.feature.history

import dev.clomie.octavo.core.code.candidates
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.commit.CommitItemNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CheckedCommitNode
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.commitUrl
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.listing.PagedReader
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** 履歴に並べるコミット */
data class HistoryItem(
    val id: String,
    val commit: Commit,
)

/** 履歴の 1 ページ */
class HistoryPage(
    /** 見つけた場所。版の名前とパスの境目を、確かめて直したもの */
    val place: CodePlace,
    /** 版がタグだった */
    val isTag: Boolean,
    /** リポジトリの既定のブランチ */
    val defaultBranch: String?,
    /** 新しい順 */
    val items: Nodes<HistoryItem>,
)

class HistoryApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [place] を変えたコミットの、[after] の次のページ。[after] が null なら、いちばん新しいコミットから読む。
     *
     * [after] は、前のページを読んだときの先端のコミットを含む。そのため、読んでいる間にブランチが進んでも、続きはずれない。
     * GitHub の API は、名前を変える前のファイルの履歴を返さない。
     * 消したファイルの履歴も読めるように、[place] に今も中身があるかは確かめない。
     */
    suspend fun page(
        place: CodePlace,
        after: String?,
    ): HistoryPage {
        // URL から来た場所は、版の名前とパスの境目が分からない。境目が合っていれば、1 回で読める
        for (candidate in place.candidates()) {
            val found = read(candidate, after)
            val branch = found.defaultBranchRef?.name
            if (found.commit != null) {
                val items = found.commit.history.map { HistoryItem(it.id, it.toCommit()) }
                items.firstPage().forEach {
                    gitHub.titles.remember(place.repository.commitUrl(it.commit.sha), it.commit.title)
                }
                return HistoryPage(
                    candidate.copy(revision = candidate.revision ?: branch),
                    isTag = found.tag != null,
                    defaultBranch = branch,
                    items,
                )
            }
            // コミットがまだ無い
            if (branch == null) return HistoryPage(place, isTag = false, defaultBranch = null, Nodes.none())
        }
        throw GitHubException.Refused("${place.revision} not found")
    }

    /** [ids] のコミットの CI の結果。チェックが多いと GitHub が数秒かけるため、履歴と分けて読む */
    suspend fun checks(ids: List<String>): Map<String, CheckSummary> =
        gitHub
            .graphql<ChecksData>(CHECKS_QUERY) { putJsonArray("ids") { ids.forEach(::add) } }
            .readable
            .nodes
            .filterNotNull()
            .associate { it.id to it.firstChecks() }

    private suspend fun read(
        place: CodePlace,
        after: String?,
    ): HistoryRepository =
        gitHub
            .graphql<HistoryData>(HISTORY_QUERY) {
                put("owner", place.repository.owner)
                put("repo", place.repository.name)
                put("commit", "${place.revision ?: "HEAD"}^{commit}")
                put("tag", "refs/tags/${place.revision.orEmpty()}")
                put("path", place.path.ifEmpty { null })
                put("after", after)
            }.complete()
            .repository

    private companion object {
        const val HISTORY_QUERY = """
            query(
              ${'$'}owner: String!, ${'$'}repo: String!, ${'$'}commit: String!, ${'$'}tag: String!,
              ${'$'}path: String, ${'$'}after: String
            ) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                defaultBranchRef { name }
                tag: ref(qualifiedName: ${'$'}tag) { name }
                object(expression: ${'$'}commit) {
                  ... on Commit {
                    history(first: ${PagedReader.PAGE_SIZE}, path: ${'$'}path, after: ${'$'}after) {
                      ${Nodes.PAGE_INFO}
                      nodes { ${CommitItemNode.FIELDS} }
                    }
                  }
                }
              }
            }
        """
        const val CHECKS_QUERY = """
            query(${'$'}ids: [ID!]!) { nodes(ids: ${'$'}ids) { ... on Commit { ${CheckedCommitNode.FIELDS} } } }
        """
    }
}

@Serializable
private class HistoryData(
    val repository: HistoryRepository,
)

@Serializable
private class HistoryRepository(
    val defaultBranchRef: RefNode? = null,
    val tag: RefNode? = null,
    @SerialName("object") val commit: HistoryNode? = null,
)

@Serializable
private class RefNode(
    val name: String,
)

@Serializable
private class HistoryNode(
    val history: Nodes<CommitItemNode>,
)

@Serializable
private class ChecksData(
    val nodes: List<CheckedCommitNode?>,
)
