package dev.clomie.octavo.feature.code

import dev.clomie.octavo.core.code.findCode
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** フォルダーの中の 1 つ */
data class CodeEntry(
    /** リポジトリの根からのパス */
    val path: String,
    val kind: Kind,
    /** 別のリポジトリを取り込んだ場所なら、GitHub にあるその先 */
    val submodule: CodePlace? = null,
) {
    enum class Kind {
        Folder,
        File,

        /** 別の場所を指すシンボリックリンク */
        Link,
        Submodule,
    }
}

/** 見つけた場所 */
class FoundFolder(
    val place: CodePlace,
    val commit: String,
    /** [place] の版がタグだった */
    val isTag: Boolean,
    /** リポジトリの既定のブランチ */
    val defaultBranch: String?,
    /** 中身。フォルダーでなくファイルだったら null */
    val entries: List<CodeEntry>?,
)

/** リポジトリのすべてのファイル */
class FileList(
    val paths: List<String>,
    /** ファイルが多すぎて、GitHub がすべては返さなかった */
    val isCut: Boolean,
)

class CodeApi(
    private val gitHub: GitHubClient,
) {
    /** [place] にあるものを探す。空のリポジトリなら null を返す */
    suspend fun find(place: CodePlace): FoundFolder? =
        gitHub.findCode<FolderNode>(place, FOLDER)?.let {
            val entries = it.content.toEntries(place.repository, it.place.path)
            FoundFolder(it.place, it.commit, it.isTag, it.defaultBranch, entries)
        }

    /** [commit] の時点の、[paths] のフォルダーの中身。中身がフォルダー 1 つだけなら、その先も読む */
    suspend fun folders(
        repository: RepositoryRef,
        commit: String,
        paths: Set<String>,
    ): Map<String, List<CodeEntry>> {
        val folders = mutableMapOf<String, List<CodeEntry>>()
        var next = paths
        while (next.isNotEmpty()) {
            val read = next.chunked(CHUNK).map { readFolders(repository, commit, it) }
            read.forEach(folders::putAll)
            next =
                read
                    .flatMap { it.values }
                    .mapNotNull { it.onlyFolder()?.path }
                    .filter { it !in folders }
                    .toSet()
        }
        return folders
    }

    private suspend fun readFolders(
        repository: RepositoryRef,
        commit: String,
        paths: List<String>,
    ): Map<String, List<CodeEntry>> {
        val arguments = paths.indices.joinToString("") { ", ${'$'}place$it: String!" }
        val objects = paths.indices.joinToString(" ") { "folder$it: object(expression: ${'$'}place$it) { $FOLDER }" }
        val query =
            "query(${'$'}owner: String!, ${'$'}repo: String!$arguments) { " +
                "repository(owner: ${'$'}owner, name: ${'$'}repo) { $objects } }"
        val found =
            gitHub
                .graphql<FoldersData>(query) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    paths.forEachIndexed { index, path -> put("place$index", "$commit:$path") }
                }.complete()
                .repository
        return paths
            .mapIndexedNotNull { index, path ->
                found["folder$index"]?.toEntries(repository, path)?.let { path to it }
            }.toMap()
    }

    /** [commit] の時点の、すべてのファイル。大きいリポジトリでは応答が大きいため、名前で探すときだけ読む */
    suspend fun files(
        repository: RepositoryRef,
        commit: String,
    ): FileList {
        val path = listOf("repos", repository.owner, repository.name, "git", "trees", commit)
        val tree = gitHub.get<TreeNode>(path, mapOf("recursive" to "1"))
        return FileList(tree.tree.filter { it.type == "blob" }.map { it.path }, tree.truncated)
    }

    private companion object {
        /** 1 回の問い合わせで読むフォルダーの数 */
        const val CHUNK = 20
        const val FOLDER =
            "... on Tree { entries { name type mode submodule { gitUrl subprojectCommitOid } } }"
    }
}

/** 中身がフォルダー 1 つだけなら、そのフォルダー */
internal fun List<CodeEntry>.onlyFolder(): CodeEntry? = singleOrNull()?.takeIf { it.kind == CodeEntry.Kind.Folder }

@Serializable
private class FoldersData(
    val repository: Map<String, FolderNode?>,
)

@Serializable
private class FolderNode(
    /** フォルダーでなければ null */
    private val entries: List<EntryNode>? = null,
) {
    /** フォルダーを先に並べる */
    fun toEntries(
        repository: RepositoryRef,
        folder: String,
    ): List<CodeEntry>? =
        entries
            ?.map { it.toEntry(repository, folder) }
            ?.sortedBy { it.kind != CodeEntry.Kind.Folder && it.kind != CodeEntry.Kind.Submodule }
}

@Serializable
private class EntryNode(
    private val name: String,
    private val type: String,
    private val mode: Int,
    private val submodule: SubmoduleNode? = null,
) {
    fun toEntry(
        repository: RepositoryRef,
        folder: String,
    ) = CodeEntry(
        path = if (folder.isEmpty()) name else "$folder/$name",
        kind =
            when {
                type == "tree" -> CodeEntry.Kind.Folder
                type == "commit" -> CodeEntry.Kind.Submodule
                mode == SYMLINK_MODE -> CodeEntry.Kind.Link
                else -> CodeEntry.Kind.File
            },
        submodule = submodule?.toPlace(repository.owner),
    )

    private companion object {
        /** Git がシンボリックリンクに付ける種類。8 進数の 120000 */
        const val SYMLINK_MODE = 0xA000
    }
}

@Serializable
private class SubmoduleNode(
    private val gitUrl: String,
    private val subprojectCommitOid: String? = null,
) {
    /** GitHub にあれば、その場所。`../名前` は、同じ [owner] のリポジトリを指す */
    fun toPlace(owner: String): CodePlace? {
        val (host, there, name) = Url.matchEntire(gitUrl)?.destructured ?: return null
        val repository = RepositoryRef(if (host == "../") owner else there.removeSuffix("/"), name)
        return CodePlace(repository, subprojectCommitOid)
    }

    private companion object {
        val Url =
            Regex(
                """(https?://github\.com/|git@github\.com:|ssh://git@github\.com/|\.\./)([\w-]+/)?([\w.-]+?)(?:\.git)?/?""",
            )
    }
}

@Serializable
private class TreeNode(
    val tree: List<TreeEntryNode>,
    val truncated: Boolean = false,
)

@Serializable
private class TreeEntryNode(
    val path: String,
    val type: String,
)
