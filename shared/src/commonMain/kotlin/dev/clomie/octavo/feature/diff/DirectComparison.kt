package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.Hunk
import dev.clomie.octavo.core.diff.diffTexts
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/**
 * 2 つの版を直接比べる。
 *
 * GitHub の API は、2 つが分かれた所からの差分だけを返す。
 * そのため、それぞれの版のすべてのファイルの一覧から、内容の違うファイルを探し、その中身を読んで比べる。
 */
internal class DirectComparison(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    /** [before] と [after] のコミットで、内容の違うファイル */
    suspend fun changes(
        repository: RepositoryRef,
        before: String,
        after: String,
    ): FileChanges =
        coroutineScope {
            val old = async { tree(repository, before) }
            val new = tree(repository, after)
            withContext(computation) { compare(old.await(), new) }
        }

    /** [changes] の差分。中身が同じファイルは、読まない */
    suspend fun files(
        repository: RepositoryRef,
        changes: List<FileChange>,
    ): List<DiffFile> {
        val ids = changes.filterNot { it.hasSameContent }.flatMap { listOfNotNull(it.before?.sha, it.after?.sha) }
        val texts =
            coroutineScope {
                ids
                    .distinct()
                    .chunked(BLOBS_AT_ONCE)
                    .map { async { texts(repository, it) } }
                    .awaitAll()
                    .fold(emptyMap<String, String>()) { all, some -> all + some }
            }
        return withContext(computation) { changes.map { it.toFile(texts) } }
    }

    private suspend fun tree(
        repository: RepositoryRef,
        commit: String,
    ): TreeNode =
        gitHub.get(
            "repos",
            repository.owner,
            repository.name,
            "git",
            "trees",
            commit,
            query = mapOf("recursive" to "1"),
        )

    private fun compare(
        old: TreeNode,
        new: TreeNode,
    ): FileChanges {
        // GitHub は、大きすぎる一覧を途中で切る。一覧はパスの順に並ぶため、両方の一覧にある範囲だけを比べる
        val end = listOf(old, new).filter { it.truncated }.mapNotNull { it.files.lastOrNull()?.path }.minOrNull()
        val before = old.files.filter { end == null || it.path <= end }.associateBy { it.path }
        val after = new.files.filter { end == null || it.path <= end }.associateBy { it.path }
        val changes =
            (before.keys + after.keys).mapNotNull { path ->
                FileChange(path, before[path], after[path]).takeUnless { it.before == it.after }
            }
        return FileChanges(changes.joinMoves().sortedBy { it.path }, isCut = end != null)
    }

    /** 中身を変えずに名前だけを変えたファイルを、1 つの変更にまとめる */
    private fun List<FileChange>.joinMoves(): List<FileChange> {
        // 空のファイルは、中身が同じでも、同じファイルとは限らない
        val removed = filter { it.after == null && it.before?.sha != EMPTY_BLOB }.groupBy { it.before?.sha }
        val used = mutableSetOf<String>()
        val joined =
            map { change ->
                val origin =
                    removed[change.after?.sha].orEmpty().find { change.before == null && it.path !in used }
                        ?: return@map change
                used += origin.path
                FileChange(change.path, origin.before, change.after)
            }
        return joined.filterNot { it.after == null && it.path in used }
    }

    /** ファイルの中身。大きすぎるファイル・バイナリ・サブモジュールは含めない */
    private suspend fun texts(
        repository: RepositoryRef,
        ids: List<String>,
    ): Map<String, String> {
        val parameters = ids.indices.joinToString("") { ", \$f$it: GitObjectID!" }
        val fields =
            ids.indices.joinToString(" ") { "f$it: object(oid: \$f$it) { ... on Blob { isBinary isTruncated text } }" }
        val blobs =
            gitHub
                .graphql<BlobsData>(
                    "query(\$owner: String!, \$repo: String!$parameters) { " +
                        "repository(owner: \$owner, name: \$repo) { $fields } }",
                ) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    ids.forEachIndexed { index, id -> put("f$index", id) }
                }.complete()
                .repository
        return buildMap {
            ids.forEachIndexed { index, id -> blobs["f$index"]?.readableText?.let { put(id, it) } }
        }
    }

    private companion object {
        /** 1 度に読むファイルの数。中身も読むため、応答が大きくなりすぎないようにする */
        const val BLOBS_AT_ONCE = 20
    }
}

/** 2 つの版で違うファイル */
internal class FileChanges(
    val files: List<FileChange>,
    /** 一覧が大きすぎて、[files] に含まれないファイルがあることがある */
    val isCut: Boolean,
)

/** 2 つの版で違う 1 つのファイル。その版に無ければ null */
internal class FileChange(
    val path: String,
    val before: FileEntry?,
    val after: FileEntry?,
) {
    val previousPath: String? = before?.path?.takeIf { it != path }

    /** 名前か実行権限だけが違う */
    val hasSameContent: Boolean get() = before?.sha == after?.sha

    /** [texts] は、読めたファイルの中身 */
    fun toFile(texts: Map<String, String>): DiffFile {
        val hunks = hunks(texts)
        val lines = hunks.orEmpty().flatMap { it.lines }
        return DiffFile(
            path = path,
            previousPath = previousPath,
            kind = FileKind.of(path, isGenerated = false),
            additions = lines.count { it.kind == DiffLine.Kind.Added },
            deletions = lines.count { it.kind == DiffLine.Kind.Removed },
            change =
                when {
                    before == null -> DiffFile.Change.Added
                    after == null -> DiffFile.Change.Removed
                    previousPath != null -> DiffFile.Change.Moved
                    else -> DiffFile.Change.Modified
                },
            hunks = hunks,
        )
    }

    private fun hunks(texts: Map<String, String>): List<Hunk>? {
        if (hasSameContent) return emptyList()
        val old = if (before == null) "" else texts[before.sha]
        val new = if (after == null) "" else texts[after.sha]
        return if (old == null || new == null) null else diffTexts(old, new)
    }
}

/** 1 つの版の、すべてのファイルとフォルダーの一覧 */
@Serializable
private class TreeNode(
    private val tree: List<FileEntry>,
    /** 一覧が大きすぎて、途中で切れている */
    val truncated: Boolean,
) {
    val files: List<FileEntry> get() = tree.filter { it.type != "tree" }
}

/** 一覧の 1 行。[sha] は、中身が同じなら同じになる */
@Serializable
internal data class FileEntry(
    val path: String,
    val mode: String,
    val type: String,
    val sha: String,
)

@Serializable
private class BlobsData(
    val repository: Map<String, BlobNode?>,
)

/** ファイルの中身。サブモジュールの番号では、項目が無い */
@Serializable
private class BlobNode(
    private val isBinary: Boolean? = null,
    private val isTruncated: Boolean = false,
    private val text: String? = null,
) {
    val readableText: String? get() = text.takeIf { isBinary != true && !isTruncated }
}
