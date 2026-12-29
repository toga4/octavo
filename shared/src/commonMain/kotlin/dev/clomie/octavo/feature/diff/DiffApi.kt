package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.diff.Hunk
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.commitUrl
import dev.clomie.octavo.core.github.fileLines
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.github.optional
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
    /** 比べた元のコミット。親の無いコミットでは null */
    val baseCommit: String? = null,
    /** PR をマージする先のブランチ。PR の差分でだけ使う */
    val base: String? = null,
    /** 自分が作った PR。1 つのコミットの差分では null */
    val isMine: Boolean?,
    /** 1 つのコミットの差分で、見出しに見せること。PR の差分と、GitHub が返せなかったときは null */
    val commit: CommitDetail? = null,
    /** 2 つの版の比較で、見出しに見せること。ほかの差分では null */
    val comparison: ComparisonDetail? = null,
    val files: List<DiffFile>,
    /** 確認済みにした後に変わっていないファイル */
    val viewedPaths: Set<String>,
    /** GitHub が一度に返せる数を超えて、[files] に含まれないファイルの数 */
    val omittedFiles: Int = 0,
    /** GitHub が返せる数の上限に達し、[files] に含まれないファイルがあることがある */
    val isCut: Boolean = false,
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
    private val comparisons = ComparisonApi(gitHub)
    private val generatedFiles = GeneratedFiles(gitHub)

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
            val generated = async { generatedFiles.find(ref.repository, pull.headRefOid, pull.baseRefOid, changed) }
            val patches = firstPage.await() + otherPages.awaitAll().flatten()
            val generatedPaths = generated.await()
            val files = patches.map { it.toFile(isGenerated = it.filename in generatedPaths) }
            Diff(
                id = pull.id,
                title = pull.title,
                headCommit = pull.headRefOid,
                baseCommit = if (files.any { it.hasOldImage }) forkPoint(ref.repository, pull) else pull.baseRefOid,
                base = pull.baseRefName,
                isMine = pull.viewerDidAuthor,
                files = files,
                viewedPaths = entries.filter { it.viewerViewedState == "VIEWED" }.mapTo(mutableSetOf()) { it.path },
                omittedFiles = (pull.changedFiles - patches.size).coerceAtLeast(0),
            )
        }

    /**
     * base とブランチが分かれたコミット。変更前の画像は、このコミットから読む。
     *
     * `baseRefOid` は、分かれた後に base で進んだコミットのことがある。
     */
    private suspend fun forkPoint(
        repository: RepositoryRef,
        pull: PullNode,
    ): String =
        optional { gitHub.compare(repository, pull.baseRefOid, pull.headRefOid).mergeBase.sha } ?: pull.baseRefOid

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
            val files = patches.map { ChangedPath(it.filename, isRemoved = it.isRemoved) }
            val generated =
                generatedFiles.find(repository, first.sha, first.parents.firstOrNull()?.sha ?: first.sha, files)
            Diff(
                id = first.nodeId,
                title = first.commit.title,
                headCommit = first.sha,
                baseCommit = first.parents.firstOrNull()?.sha,
                isMine = null,
                commit = detail.await(),
                files = patches.map { it.toFile(isGenerated = it.filename in generated) },
                viewedPaths = emptySet(),
            ).also { gitHub.titles.remember(repository.commitUrl(commit), it.title) }
        }

    /** 一覧などで読んだ、[subject] の題名 */
    fun knownTitle(subject: DiffSubject): String? = gitHub.titles[subject.url]

    /** 2 つの版を比べた変更 */
    suspend fun load(subject: DiffSubject.Comparison): Diff = comparisons.load(subject)

    /** PR の、続いたコミットが加えた変更 */
    suspend fun load(subject: DiffSubject.Range): Diff = comparisons.load(subject)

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

    private companion object {
        const val PAGE_SIZE = 100

        /** GitHub は 3000 ファイルまでしか返さない */
        const val MAX_PAGES = 30

        const val ENTRIES_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!, $after: String) {
              repository(owner: $owner, name: $repo) {
                pullRequest(number: $number) {
                  id title headRefOid baseRefOid baseRefName changedFiles viewerDidAuthor
                  files(first: 100, after: $after) {
                    $${Nodes.PAGE_INFO}
                    nodes { path changeType viewerViewedState }
                  }
                }
              }
            }
        """
    }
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
internal class MessageNode(
    private val message: String,
) {
    /** コミットの文の 1 行目 */
    val title: String get() = message.lineSequence().first()
}

@Serializable
private class ParentNode(
    val sha: String,
)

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
    val baseRefName: String,
    val changedFiles: Int,
    val files: Nodes<EntryNode>,
)

@Serializable
private class EntryNode(
    val path: String,
    val changeType: String,
    val viewerViewedState: String? = null,
)
