package dev.clomie.octavo.feature.history

import dev.clomie.octavo.core.code.candidates
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.commit.CommitItemNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.listing.PagedReader
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 履歴に並べるコミットと、その CI の結果 */
data class HistoryItem(
    val commit: Commit,
    val checks: CheckSummary,
)

/** 履歴の 1 ページ */
class HistoryPage(
    /** 見つけた場所。版の名前とパスの境目を、確かめて直したもの */
    val place: CodePlace,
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
                return HistoryPage(
                    candidate.copy(revision = candidate.revision ?: branch),
                    found.commit.history.map { HistoryItem(it.toCommit(), it.checks()) },
                )
            }
            // コミットがまだ無い
            if (branch == null) return HistoryPage(place, Nodes.none())
        }
        throw GitHubException.Refused("${place.revision} が無い")
    }

    private suspend fun read(
        place: CodePlace,
        after: String?,
    ): HistoryRepository =
        gitHub
            .graphql<HistoryData>(HISTORY_QUERY) {
                put("owner", place.repository.owner)
                put("repo", place.repository.name)
                put("commit", "${place.revision ?: "HEAD"}^{commit}")
                put("path", place.path.ifEmpty { null })
                put("after", after)
            }.complete()
            .repository

    private companion object {
        const val HISTORY_QUERY = """
            query(
              ${'$'}owner: String!, ${'$'}repo: String!, ${'$'}commit: String!, ${'$'}path: String, ${'$'}after: String
            ) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                defaultBranchRef { name }
                object(expression: ${'$'}commit) {
                  ... on Commit {
                    history(first: ${PagedReader.PAGE_SIZE}, path: ${'$'}path, after: ${'$'}after) {
                      ${Nodes.PAGE_INFO}
                      nodes { ${CommitItemNode.FIELDS_WITH_CHECKS} }
                    }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class HistoryData(
    val repository: HistoryRepository,
)

@Serializable
private class HistoryRepository(
    val defaultBranchRef: BranchNode? = null,
    @SerialName("object") val commit: HistoryNode? = null,
)

@Serializable
private class BranchNode(
    val name: String,
)

@Serializable
private class HistoryNode(
    val history: Nodes<CommitItemNode>,
)
