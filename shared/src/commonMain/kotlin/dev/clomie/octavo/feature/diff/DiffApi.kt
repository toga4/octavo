package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.Hunk
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.put

data class Diff(
    /** GitHub の GraphQL の ID */
    val id: String,
    val title: String,
    val headCommit: String,
    val files: List<DiffFile>,
    /** 確認済みにした後に変わっていないファイル */
    val viewedPaths: Set<String>,
)

data class DiffFile(
    val path: String,
    /** 名前を変えたファイルの、前の名前 */
    val previousPath: String?,
    val kind: FileKind,
    val additions: Int,
    val deletions: Int,
    /** 追加・削除したファイルでは、差分がファイルの全体を含む */
    val isWhole: Boolean,
    /** 大きすぎるファイルとバイナリでは、GitHub が差分を返さないため null になる */
    val hunks: List<Hunk>?,
) {
    val name: String get() = path.substringAfterLast('/')
    val directory: String get() = path.substringBeforeLast('/', "")
}

class DiffApi(
    private val gitHub: GitHubClient,
) {
    suspend fun load(ref: PullRequestRef): Diff =
        coroutineScope {
            val firstPage = async { patches(ref, page = 1) }
            val (pull, entries) = entries(ref)
            val generated = async { generatedPaths(ref, pull, entries) }
            val lastPage = ((pull.changedFiles + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtMost(MAX_PAGES)
            val otherPages = (2..lastPage).map { page -> async { patches(ref, page) } }
            val patches = firstPage.await() + otherPages.awaitAll().flatten()
            val generatedPaths = generated.await()
            Diff(
                id = pull.id,
                title = pull.title,
                headCommit = pull.headRefOid,
                files = patches.map { it.toFile(isGenerated = it.filename in generatedPaths) },
                viewedPaths = entries.filter { it.viewerViewedState == "VIEWED" }.mapTo(mutableSetOf()) { it.path },
            )
        }

    /** GitHub の「Viewed」を付け外しする */
    suspend fun setViewed(
        pullId: String,
        path: String,
        isViewed: Boolean,
    ) {
        val mutation = if (isViewed) "markFileAsViewed" else "unmarkFileAsViewed"
        gitHub.graphql<Map<String, JsonElement>>(
            "mutation(\$id: ID!, \$path: String!) { " +
                "$mutation(input: {pullRequestId: \$id, path: \$path}) { clientMutationId } }",
        ) {
            put("id", pullId)
            put("path", path)
        }
    }

    /** 変更後のファイルの行を返す */
    suspend fun lines(
        ref: PullRequestRef,
        commit: String,
        path: String,
    ): List<String> =
        gitHub
            .fileContent(ref.owner, ref.repo, path, commit)
            .removeSuffix("\n")
            .split('\n')
            .map { it.removeSuffix("\r") }

    private suspend fun patches(
        ref: PullRequestRef,
        page: Int,
    ): List<PatchNode> =
        gitHub.get(
            "repos",
            ref.owner,
            ref.repo,
            "pulls",
            "${ref.number}",
            "files",
            query = mapOf("per_page" to "$PAGE_SIZE", "page" to "$page"),
        )

    private suspend fun entries(ref: PullRequestRef): Pair<PullNode, List<EntryNode>> {
        val entries = mutableListOf<EntryNode>()
        var after: String? = null
        while (true) {
            val pull =
                gitHub
                    .graphql<EntriesData>(ENTRIES_QUERY) {
                        put("owner", ref.owner)
                        put("repo", ref.repo)
                        put("number", ref.number)
                        put("after", after)
                    }.repository.pullRequest
            entries += pull.files.values
            if (!pull.files.pageInfo.hasNextPage) return Pair(pull, entries)
            after = pull.files.pageInfo.endCursor
        }
    }

    /** GitHub が、`.gitattributes` の `linguist-generated` や内容から、生成ファイルと判定したもの */
    private suspend fun generatedPaths(
        ref: PullRequestRef,
        pull: PullNode,
        entries: List<EntryNode>,
    ): Set<String> =
        coroutineScope {
            entries
                .groupBy { if (it.changeType == "DELETED") pull.baseRefOid else pull.headRefOid }
                .flatMap { (commit, files) -> files.map { it.path }.chunked(GENERATED_CHUNK).map { commit to it } }
                .map { (commit, paths) -> async { generatedPaths(ref, commit, paths) } }
                .awaitAll()
                .flatten()
                .toSet()
        }

    private suspend fun generatedPaths(
        ref: PullRequestRef,
        commit: String,
        paths: List<String>,
    ): List<String> {
        val parameters = paths.indices.joinToString("") { ", \$p$it: String!" }
        val fields = paths.indices.joinToString(" ") { "f$it: file(path: \$p$it) { isGenerated }" }
        val data =
            gitHub.graphql<GeneratedData>(
                "query(\$owner: String!, \$repo: String!, \$commit: GitObjectID!$parameters) { " +
                    "repository(owner: \$owner, name: \$repo) { object(oid: \$commit) { ... on Commit { $fields } } } }",
                allowPartial = true,
            ) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("commit", commit)
                paths.forEachIndexed { index, path -> put("p$index", path) }
            }
        val files = data.repository.files.orEmpty()
        return paths.filterIndexed { index, _ -> files["f$index"]?.isGenerated == true }
    }

    private companion object {
        const val PAGE_SIZE = 100

        /** GitHub は 3000 ファイルまでしか返さない */
        const val MAX_PAGES = 30

        /** 1 回に多く問い合わせると遅いため、分けて並行に問い合わせる */
        const val GENERATED_CHUNK = 40

        const val ENTRIES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  id title headRefOid baseRefOid changedFiles
                  files(first: 100, after: ${'$'}after) {
                    pageInfo { hasNextPage endCursor }
                    nodes { path changeType viewerViewedState }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class PatchNode(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String? = null,
    @SerialName("previous_filename") val previousFilename: String? = null,
) {
    fun toFile(isGenerated: Boolean) =
        DiffFile(
            path = filename,
            previousPath = previousFilename,
            kind = FileKind.of(filename, isGenerated),
            additions = additions,
            deletions = deletions,
            isWhole = status == "added" || status == "removed",
            // 中身を変えずに名前だけを変えたファイルにも patch が無い
            hunks =
                patch?.let(::parsePatch)
                    ?: emptyList<Hunk>().takeIf { status == "renamed" && additions + deletions == 0 },
        )
}

@Serializable
private class EntriesData(
    val repository: PullRepositoryNode,
)

@Serializable
private class PullRepositoryNode(
    val pullRequest: PullNode,
)

@Serializable
private class PullNode(
    val id: String,
    val title: String,
    val headRefOid: String,
    val baseRefOid: String,
    val changedFiles: Int,
    val files: Nodes<EntryNode>,
)

@Serializable
private class EntryNode(
    val path: String,
    val changeType: String,
    val viewerViewedState: String? = null,
)

@Serializable
private class GeneratedData(
    val repository: GeneratedRepositoryNode,
)

@Serializable
private class GeneratedRepositoryNode(
    @SerialName("object") val files: Map<String, FileNode?>? = null,
)

@Serializable
private class FileNode(
    val isGenerated: Boolean,
)
