package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.Hunk
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.fileLines
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

data class Diff(
    /** GitHub の GraphQL の ID */
    val id: String,
    val title: String,
    val headCommit: String,
    /** 自分が作った PR。1 つのコミットの差分では null */
    val isMine: Boolean?,
    /** 1 つのコミットの差分で、見出しに見せること。PR の差分と、GitHub が返せなかったときは null */
    val commit: CommitDetail? = null,
    val files: List<DiffFile>,
    /** 確認済みにした後に変わっていないファイル */
    val viewedPaths: Set<String>,
    /** GitHub が一度に返せる数を超えて、[files] に含まれないファイルの数 */
    val omittedFiles: Int = 0,
)

data class DiffFile(
    val path: String,
    /** 名前を変えたファイルの、前の名前 */
    val previousPath: String?,
    val kind: FileKind,
    val additions: Int,
    val deletions: Int,
    val change: Change,
    /** 大きすぎるファイルとバイナリでは、GitHub が差分を返さないため null になる */
    val hunks: List<Hunk>?,
) {
    val name: String get() = path.substringAfterLast('/')
    val directory: String get() = path.substringBeforeLast('/', "")

    /** 差分がファイルの全体を含む */
    val isWhole: Boolean get() = change == Change.Added || change == Change.Removed

    /** ファイルに加えた変更の種類 */
    enum class Change { Added, Removed, Moved, Modified }
}

class DiffApi(
    private val gitHub: GitHubClient,
) {
    private val commits = CommitApi(gitHub)

    suspend fun load(ref: PullRequestRef): Diff =
        coroutineScope {
            val firstPage = async { patches(ref, page = 1) }
            val pull = pull(ref)
            // 2 ページ目からは、GraphQL の続きを待たずに読み始める
            val lastPage = ((pull.changedFiles + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtMost(MAX_PAGES)
            val otherPages = (2..lastPage).map { page -> async { patches(ref, page) } }
            val entries = pull.files.all { after -> pull(ref, after).files }
            // REST が返す上限を超えたファイルは差分に出ないため、種類を調べない。REST と GraphQL は、どちらもパスの順に返す
            val readable = entries.take(MAX_PAGES * PAGE_SIZE)
            val changed = readable.map { ChangedPath(it.path, isRemoved = it.changeType == "DELETED") }
            val generated = async { generatedPaths(ref.repository, pull.headRefOid, pull.baseRefOid, changed) }
            val patches = firstPage.await() + otherPages.awaitAll().flatten()
            val generatedPaths = generated.await()
            Diff(
                id = pull.id,
                title = pull.title,
                headCommit = pull.headRefOid,
                isMine = pull.viewerDidAuthor,
                files = patches.map { it.toFile(isGenerated = it.filename in generatedPaths) },
                viewedPaths = entries.filter { it.viewerViewedState == "VIEWED" }.mapTo(mutableSetOf()) { it.path },
                omittedFiles = (pull.changedFiles - patches.size).coerceAtLeast(0),
            )
        }

    /**
     * [commit] が加えた変更。マージのコミットでは、1 つ目の親との差分になる。
     *
     * GitHub は 3000 ファイルまでしか返さず、それを超えたことも伝えない。
     */
    suspend fun load(
        repository: RepositoryRef,
        commit: String,
    ): Diff =
        coroutineScope {
            val detail = async { commits.detail(repository, commit) }
            val first = commitPage(repository, commit, page = 1)
            val patches = first.files.toMutableList()
            var page = 1
            while (patches.size == page * PAGE_SIZE && page < MAX_PAGES) {
                patches += commitPage(repository, commit, ++page).files
            }
            val files = patches.map { ChangedPath(it.filename, isRemoved = it.status == "removed") }
            val generated = generatedPaths(repository, first.sha, first.parents.firstOrNull()?.sha ?: first.sha, files)
            Diff(
                id = first.nodeId,
                title =
                    first.commit.message
                        .lineSequence()
                        .first(),
                headCommit = first.sha,
                isMine = null,
                commit = detail.await(),
                files = patches.map { it.toFile(isGenerated = it.filename in generated) },
                viewedPaths = emptySet(),
            )
        }

    /** GitHub の「Viewed」を付け外しする */
    suspend fun setViewed(
        pullId: String,
        path: String,
        isViewed: Boolean,
    ) = gitHub.mutate(if (isViewed) "markFileAsViewed" else "unmarkFileAsViewed") {
        put("pullRequestId", pullId)
        put("path", path)
    }

    /** 変更後のファイルの行を返す */
    suspend fun lines(
        repository: RepositoryRef,
        commit: String,
        path: String,
    ): List<String> = gitHub.fileLines(repository, commit, path)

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

    private suspend fun commitPage(
        repository: RepositoryRef,
        commit: String,
        page: Int,
    ): CommitPageNode =
        gitHub.get(
            "repos",
            repository.owner,
            repository.name,
            "commits",
            commit,
            query = mapOf("per_page" to "$PAGE_SIZE", "page" to "$page"),
        )

    private suspend fun pull(
        ref: PullRequestRef,
        after: String? = null,
    ): PullNode =
        gitHub
            .graphql<EntriesData>(ENTRIES_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }.complete()
            .repository.pullRequest

    /** [isRemoved] なら、変更前の版にだけある */
    private class ChangedPath(
        val path: String,
        val isRemoved: Boolean,
    )

    /**
     * GitHub が、`.gitattributes` の `linguist-generated` や内容から、生成ファイルと判定したもの。
     *
     * 判定は補助の情報で、読めなくても差分は読めるため、GitHub が返せなければ空にして、ファイル名だけで種類を決める。
     * 10 MB を超えるファイルは、GitHub が判定を断る。人が書く大きさではないため、生成ファイルとみなす。
     */
    private suspend fun generatedPaths(
        repository: RepositoryRef,
        head: String,
        base: String,
        changed: List<ChangedPath>,
    ): Set<String> =
        try {
            coroutineScope {
                changed
                    .groupBy { if (it.isRemoved) base else head }
                    .flatMap { (commit, files) -> files.map { it.path }.chunked(GENERATED_CHUNK).map { commit to it } }
                    .map { (commit, paths) -> async { generatedPaths(repository, commit, paths) } }
                    .awaitAll()
                    .flatten()
                    .toSet()
            }
        } catch (e: GitHubException.SignedOut) {
            // ログインが切れたときは、差分の読み込みも同じ理由で失敗するため、ここで隠さない
            throw e
        } catch (_: GitHubException) {
            emptySet()
        }

    private suspend fun generatedPaths(
        repository: RepositoryRef,
        commit: String,
        paths: List<String>,
    ): List<String> {
        val parameters = paths.indices.joinToString("") { ", \$p$it: String!" }
        val fields = paths.indices.joinToString(" ") { "f$it: file(path: \$p$it) { isGenerated }" }
        val response =
            gitHub
                .graphql<GeneratedData>(
                    "query(\$owner: String!, \$repo: String!, \$commit: GitObjectID!$parameters) { " +
                        "repository(owner: \$owner, name: \$repo) { " +
                        "object(oid: \$commit) { ... on Commit { $fields } } } }",
                ) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("commit", commit)
                    paths.forEachIndexed { index, path -> put("p$index", path) }
                }
        val files =
            response.readable.repository.files
                .orEmpty()
        val tooLarge = response.errors.filter { it.type == TOO_LARGE }.mapNotNullTo(mutableSetOf()) { it.field }
        return paths.filterIndexed { index, _ -> files["f$index"]?.isGenerated == true || "f$index" in tooLarge }
    }

    private companion object {
        const val PAGE_SIZE = 100

        /** GitHub は 3000 ファイルまでしか返さない */
        const val MAX_PAGES = 30

        /** 1 回に多く問い合わせると遅いため、分けて並行に問い合わせる */
        const val GENERATED_CHUNK = 40

        /** GitHub が、10 MB を超えるファイルの判定を断るときのエラーの種類 */
        const val TOO_LARGE = "UNPROCESSABLE"

        const val ENTRIES_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  id title headRefOid baseRefOid changedFiles viewerDidAuthor
                  files(first: 100, after: ${'$'}after) {
                    ${Nodes.PAGE_INFO}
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
    /** ファイルの中身の blob の SHA。実行権限だけを変えたファイルには無い */
    val sha: String? = null,
    @SerialName("previous_filename") val previousFilename: String? = null,
) {
    /**
     * 変えた行が無く、GitHub が patch を返さない理由が、中身を変えていないことだけのファイル。
     *
     * バイナリも、変えた行の数は 0 で patch が無いが、sha が中身を指すため見分けられる。
     */
    private val hasSameContent: Boolean
        get() = additions + deletions == 0 && (status == "renamed" || sha == null || sha == EMPTY_BLOB)

    fun toFile(isGenerated: Boolean) =
        DiffFile(
            path = filename,
            previousPath = previousFilename,
            kind = FileKind.of(filename, isGenerated),
            additions = additions,
            deletions = deletions,
            change =
                when (status) {
                    "added" -> DiffFile.Change.Added
                    "removed" -> DiffFile.Change.Removed
                    "renamed", "copied" -> DiffFile.Change.Moved
                    else -> DiffFile.Change.Modified
                },
            hunks = patch?.let(::parsePatch) ?: emptyList<Hunk>().takeIf { hasSameContent },
        )
}

/** 1 つのコミットの、変えたファイルの 1 ページ */
@Serializable
private class CommitPageNode(
    val sha: String,
    @SerialName("node_id") val nodeId: String,
    val commit: MessageNode,
    val parents: List<ParentNode>,
    val files: List<PatchNode> = emptyList(),
)

@Serializable
private class MessageNode(
    val message: String,
)

@Serializable
private class ParentNode(
    val sha: String,
)

/** 空のファイルの blob の SHA。どのリポジトリでも同じになる */
private const val EMPTY_BLOB = "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391"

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
    val viewerDidAuthor: Boolean,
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
