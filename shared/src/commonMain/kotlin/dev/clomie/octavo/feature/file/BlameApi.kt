package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Instant

class BlameApi(
    private val gitHub: GitHubClient,
) {
    /**
     * [commit] の時点の、[place] の行ごとの最後に変えたコミット。
     *
     * コミットの題名まで一緒に読むと、長いファイルでは GitHub が時間切れで失敗するため、[commits] で後から読む。
     */
    suspend fun blame(
        place: CodePlace,
        commit: String,
    ): Blame {
        val found =
            gitHub
                .graphql<BlameData>(BLAME_QUERY) {
                    put("owner", place.repository.owner)
                    put("repo", place.repository.name)
                    put("commit", commit)
                    put("path", place.path)
                }.complete()
                .repository.commit
                ?.blame
        return Blame(
            found?.ranges.orEmpty().sortedBy { it.startingLine }.map {
                BlameRange(LineRange(it.startingLine, it.endingLine), it.commit.id, it.commit.oid, it.age)
            },
        )
    }

    /** [ids] のコミットの、見出しに見せる内容。[path] は、見ているファイルの名前 */
    suspend fun commits(
        path: String,
        ids: List<String>,
    ): Map<String, BlamedCommit> =
        gitHub
            .graphql<CommitsData>(COMMITS_QUERY) {
                putJsonArray("ids") { ids.forEach(::add) }
                put("path", path)
            }
            // 1 つ前のコミットにファイルが無いと、GitHub は読めない項目として返す
            .readable
            .nodes
            .filterNotNull()
            .associate { it.id to it.toCommit() }

    /**
     * [target] の 1 つ前のコミットでの、[place] のファイルの場所。その時点にファイルが無ければ null を返す。
     *
     * 名前を変えたファイルなら、その時点の名前を、[commit] から名前を変えたコミットをさかのぼって探す。
     */
    suspend fun before(
        place: CodePlace,
        commit: String,
        target: BlamedCommit,
    ): CodePlace? {
        val parent = target.parent ?: return null
        if (target.isInParent) return place.copy(revision = parent)
        var path = place.path
        var head = commit
        repeat(MAX_RENAMES) {
            val origin = firstCommit(place.repository, head, path) ?: return null
            path = previousPath(place.repository, origin.oid, path) ?: return null
            if (exists(place.repository, parent, path)) return place.copy(revision = parent, path = path)
            head = origin.parent ?: return null
        }
        return null
    }

    /** [head] までに [path] を変えた、いちばん古いコミット。ファイルを作ったか、名前を変えたコミットである */
    private suspend fun firstCommit(
        repository: RepositoryRef,
        head: String,
        path: String,
    ): OriginNode? {
        val latest = history(repository, head, path, after = null) ?: return null
        val cursor = latest.pageInfo.endCursor
        if (latest.totalCount <= 1 || cursor == null) return latest.nodes.firstOrNull()
        // GitHub の続きの位置は「先端のコミット 番号」の形なので、番号を最後の 1 つ前にする
        val last = cursor.replaceAfterLast(' ', "${latest.totalCount - 2}")
        return history(repository, head, path, last)?.nodes?.firstOrNull()
    }

    private suspend fun history(
        repository: RepositoryRef,
        head: String,
        path: String,
        after: String?,
    ): HistoryNode? =
        gitHub
            .graphql<HistoryData>(HISTORY_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
                put("commit", head)
                put("path", path)
                put("after", after)
            }.complete()
            .repository.commit
            ?.history

    /** [commit] で [path] に変える前の名前。名前を変えたのでなければ null を返す */
    private suspend fun previousPath(
        repository: RepositoryRef,
        commit: String,
        path: String,
    ): String? =
        allPages { page ->
            gitHub
                .get<ChangedFilesNode>(
                    listOf("repos", repository.owner, repository.name, "commits", commit),
                    mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page"),
                ).files
        }.find { it.filename == path }?.previousFilename

    private suspend fun exists(
        repository: RepositoryRef,
        commit: String,
        path: String,
    ): Boolean =
        gitHub
            .graphql<FileData>(FILE_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
                put("file", "$commit:$path")
            }.complete()
            .repository.file != null

    private companion object {
        /** 名前を変えた回数の、さかのぼる上限 */
        const val MAX_RENAMES = 5
        const val BLAME_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}commit: String!, ${'$'}path: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                object(expression: ${'$'}commit) {
                  ... on Commit {
                    blame(path: ${'$'}path) { ranges { startingLine endingLine age commit { id oid } } }
                  }
                }
              }
            }
        """
        const val COMMITS_QUERY = """
            query(${'$'}ids: [ID!]!, ${'$'}path: String!) {
              nodes(ids: ${'$'}ids) {
                ... on Commit {
                  id oid messageHeadline committedDate author { ${GitActorNode.FIELDS} }
                  parents(first: 1) { nodes { oid file(path: ${'$'}path) { oid } } }
                }
              }
            }
        """
        const val HISTORY_QUERY = """
            query(
              ${'$'}owner: String!, ${'$'}repo: String!, ${'$'}commit: String!, ${'$'}path: String!, ${'$'}after: String
            ) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                object(expression: ${'$'}commit) {
                  ... on Commit {
                    history(first: 1, path: ${'$'}path, after: ${'$'}after) {
                      totalCount pageInfo { endCursor } nodes { oid parents(first: 1) { nodes { oid } } }
                    }
                  }
                }
              }
            }
        """
        const val FILE_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}file: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) { object(expression: ${'$'}file) { oid } }
            }
        """
    }
}

@Serializable
private class BlameData(
    val repository: BlameRepository,
)

@Serializable
private class BlameRepository(
    @SerialName("object") val commit: BlameCommitNode? = null,
)

@Serializable
private class BlameCommitNode(
    val blame: BlameNode,
)

@Serializable
private class BlameNode(
    val ranges: List<RangeNode>,
)

@Serializable
private class RangeNode(
    val startingLine: Int,
    val endingLine: Int,
    val age: Int,
    val commit: RangeCommitNode,
)

@Serializable
private class RangeCommitNode(
    val id: String,
    val oid: String,
)

@Serializable
private class CommitsData(
    val nodes: List<BlamedCommitNode?>,
)

@Serializable
private class BlamedCommitNode(
    val id: String,
    private val oid: String,
    private val messageHeadline: String,
    private val committedDate: Instant,
    private val author: GitActorNode? = null,
    private val parents: ParentsNode,
) {
    fun toCommit(): BlamedCommit {
        val parent = parents.nodes.firstOrNull()
        return BlamedCommit(
            oid,
            messageHeadline,
            author?.toActor() ?: Actor.Ghost,
            committedDate,
            parent?.oid,
            isInParent = parent?.file != null,
        )
    }
}

@Serializable
private class ParentsNode(
    val nodes: List<ParentNode>,
)

@Serializable
private class ParentNode(
    val oid: String,
    val file: ObjectNode? = null,
)

@Serializable
private class ObjectNode(
    val oid: String,
)

@Serializable
private class HistoryData(
    val repository: HistoryRepository,
)

@Serializable
private class HistoryRepository(
    @SerialName("object") val commit: HistoryCommitNode? = null,
)

@Serializable
private class HistoryCommitNode(
    val history: HistoryNode,
)

@Serializable
private class HistoryNode(
    val totalCount: Int,
    val pageInfo: CursorNode,
    val nodes: List<OriginNode>,
)

@Serializable
private class CursorNode(
    val endCursor: String? = null,
)

@Serializable
private class OriginNode(
    val oid: String,
    private val parents: ParentsNode,
) {
    val parent get() = parents.nodes.firstOrNull()?.oid
}

@Serializable
private class ChangedFilesNode(
    val files: List<ChangedFileNode> = emptyList(),
)

@Serializable
private class ChangedFileNode(
    val filename: String,
    @SerialName("previous_filename") val previousFilename: String? = null,
)

@Serializable
private class FileData(
    val repository: FileRepository,
)

@Serializable
private class FileRepository(
    @SerialName("object") val file: ObjectNode? = null,
)
