package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.code.BRANCH_PREFIX
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 2 つの版の比較で、見出しに見せること */
data class ComparisonDetail(
    /** 直接比べたときは、後と前の 2 つ。そうでなければ、加わったコミットを新しい順に並べる */
    val commits: List<ComparedCommit>,
    /** 多すぎて [commits] に含めなかったコミットの数 */
    val omittedCommits: Int = 0,
    /** 前と後で base の版が違い、base から取り込んだだけのファイルを除いた */
    val excludesBase: Boolean = false,
    /** ブランチどうしを比べていて、PR を作れる */
    val canCreatePull: Boolean = false,
)

data class ComparedCommit(
    val sha: String,
    val title: String,
)

internal class ComparisonApi(
    private val gitHub: GitHubClient,
) {
    private val generatedFiles = GeneratedFiles(gitHub)
    private val directComparison = DirectComparison(gitHub)

    suspend fun load(subject: DiffSubject.Comparison): Diff =
        if (subject.isDirect) {
            loadDirect(subject)
        } else {
            coroutineScope {
                val areBranches = async { areBranches(subject) }
                val diff = loadSinceFork(subject)
                val detail = checkNotNull(diff.comparison)
                val canCreatePull = detail.commits.isNotEmpty() && areBranches.await()
                diff.copy(comparison = detail.copy(canCreatePull = canCreatePull))
            }
        }

    /**
     * PR の途中からの範囲では、1 つ前と最後のコミットを直接比べる。
     *
     * 分かれた所からの変更を読むと、間に base を取り込んだときに、base の変更まで含む。
     * 最初のコミットからの範囲では、base から分かれた後の変更が、そのまま範囲の変更になる。
     */
    suspend fun load(subject: DiffSubject.Range): Diff {
        val (pull, range) = subject
        val previous = range.previous
        if (previous == null) {
            return loadSinceFork(DiffSubject.Comparison(pull.repository, baseOf(pull), range.newest))
        }
        return loadDirect(DiffSubject.Comparison(pull.repository, previous, range.newest, isDirect = true, pull))
    }

    private suspend fun baseOf(pull: PullRequestRef): String =
        gitHub
            .graphql<BaseData>(BASE_QUERY) {
                put("owner", pull.owner)
                put("repo", pull.repo)
                put("number", pull.number)
            }.complete()
            .repository.pullRequest.baseRefOid

    /** 2 つが分かれた所から、後の版までの変更 */
    private suspend fun loadSinceFork(subject: DiffSubject.Comparison): Diff {
        val repository = subject.repository
        val first = gitHub.compare(repository, subject.before, subject.after)
        val commits = newestCommits(subject, first).asReversed().map { it.toCompared() }
        val head = commits.firstOrNull()?.sha ?: subject.after
        val changed = first.files.map { ChangedPath(it.filename, isRemoved = it.isRemoved) }
        val generated = generatedFiles.find(repository, head, first.mergeBase.sha, changed)
        return Diff(
            id = "",
            title = "",
            headCommit = head,
            baseCommit = first.mergeBase.sha,
            isMine = null,
            comparison = ComparisonDetail(commits, omittedCommits = first.totalCommits - commits.size),
            files = first.files.map { it.toFile(isGenerated = it.filename in generated) },
            viewedPaths = emptySet(),
            isCut = first.isCut,
        )
    }

    /** タグとコミットからは、PR を作れない */
    private suspend fun areBranches(subject: DiffSubject.Comparison): Boolean {
        val node =
            gitHub
                .graphql<BranchesData>(BRANCHES_QUERY) {
                    put("owner", subject.repository.owner)
                    put("repo", subject.repository.name)
                    put("before", BRANCH_PREFIX + subject.before)
                    put("after", BRANCH_PREFIX + subject.after)
                }.complete()
                .repository
        return node.before != null && node.after != null
    }

    /** 新しいコミット。GitHub は古い順に返すため、後ろのページから読む。最後のページは短いことがあるため、その前も合わせる */
    private suspend fun newestCommits(
        subject: DiffSubject.Comparison,
        first: ComparisonNode,
    ): List<ComparedCommitNode> =
        coroutineScope {
            val lastPage = (first.totalCommits + PAGE_SIZE - 1) / PAGE_SIZE
            (lastPage - 1..lastPage)
                .filter { it > 1 }
                .map { page -> async { gitHub.compare(subject.repository, subject.before, subject.after, page) } }
                .awaitAll()
                .let { if (lastPage <= 2) listOf(first) + it else it }
                .flatMap { it.commits }
        }

    /** 2 つの版を直接比べた変更 */
    private suspend fun loadDirect(subject: DiffSubject.Comparison): Diff =
        coroutineScope {
            val repository = subject.repository
            val ends = ends(subject)
            val before = ends.before?.toCompared() ?: ComparedCommit(subject.before, title = "")
            val after = ends.after?.toCompared() ?: ComparedCommit(subject.after, title = "")
            val touched =
                async { ends.pullRequest?.let { pathsChangedSince(it.baseRefOid, repository, before, after) } }
            val changes = directComparison.changes(repository, before.sha, after.sha)
            val inPull = touched.await()?.let { paths -> changes.files.filter { it.isIn(paths) } } ?: changes.files
            val shown = inPull.take(MAX_FILES)
            val files = directComparison.files(repository, shown)
            val generated =
                generatedFiles.find(
                    repository,
                    after.sha,
                    before.sha,
                    shown.map { ChangedPath(it.path, isRemoved = it.after == null) },
                )
            Diff(
                id = "",
                title = "",
                headCommit = after.sha,
                baseCommit = before.sha,
                isMine = null,
                comparison = ComparisonDetail(listOf(after, before), excludesBase = inPull.size < changes.files.size),
                files = files.map { it.copy(kind = FileKind.of(it.path, isGenerated = it.path in generated)) },
                viewedPaths = emptySet(),
                omittedFiles = inPull.size - shown.size,
                isCut = changes.isCut,
            )
        }

    /**
     * [base] から分かれた後に、[before] か [after] で変えたファイルの場所。
     *
     * 前と後で取り込んだ base の版が違うと、PR と関係のないファイルも違って見える。それを除くために使う。
     * 変えたファイルが多すぎるか、コミットが既に base に入っていて分からなければ null を返し、すべてを見せる。
     */
    private suspend fun pathsChangedSince(
        base: String,
        repository: RepositoryRef,
        before: ComparedCommit,
        after: ComparedCommit,
    ): Set<String>? =
        coroutineScope {
            val sides = listOf(before, after).map { async { gitHub.compare(repository, base, it.sha) } }.awaitAll()
            if (sides.any { it.isCut || it.files.isEmpty() }) return@coroutineScope null
            sides.flatMapTo(mutableSetOf()) { side -> side.files.flatMap { it.paths } }
        }

    private fun FileChange.isIn(paths: Set<String>) = path in paths || previousPath in paths

    private suspend fun ends(subject: DiffSubject.Comparison): EndsNode =
        gitHub
            .graphql<EndsData>(ENDS_QUERY) {
                put("owner", subject.repository.owner)
                put("repo", subject.repository.name)
                put("before", "${subject.before}^{commit}")
                put("after", "${subject.after}^{commit}")
                put("number", subject.pull?.number ?: 0)
                put("hasPull", subject.pull != null)
            }.complete()
            .repository

    private companion object {
        const val BASE_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                pullRequest(number: $number) { baseRefOid }
              }
            }
        """
        const val BRANCHES_QUERY = $$"""
            query($owner: String!, $repo: String!, $before: String!, $after: String!) {
              repository(owner: $owner, name: $repo) {
                before: ref(qualifiedName: $before) { id }
                after: ref(qualifiedName: $after) { id }
              }
            }
        """
        const val ENDS_QUERY = $$"""
            query(
              $owner: String!, $repo: String!, $before: String!, $after: String!,
              $number: Int!, $hasPull: Boolean!
            ) {
              repository(owner: $owner, name: $repo) {
                before: object(expression: $before) { ... on Commit { oid messageHeadline } }
                after: object(expression: $after) { ... on Commit { oid messageHeadline } }
                pullRequest(number: $number) @include(if: $hasPull) { baseRefOid }
              }
            }
        """
    }
}

/** [base] と [head] が分かれた所から、[head] までの変更。変えたファイルは、1 ページ目だけに入る */
internal suspend fun GitHubClient.compare(
    repository: RepositoryRef,
    base: String,
    head: String,
    page: Int = 1,
): ComparisonNode =
    get(
        "repos",
        repository.owner,
        repository.name,
        "compare",
        "$base...$head",
        query = mapOf("per_page" to "$PAGE_SIZE", "page" to "$page"),
    )

private const val PAGE_SIZE = 100

/** 見せるファイルの数の上限。GitHub は、分かれた所からの変更を 300 ファイルまでしか返さず、それを超えたことも伝えない */
private const val MAX_FILES = 300

@Serializable
internal class ComparisonNode(
    @SerialName("merge_base_commit") val mergeBase: ComparedCommitNode,
    @SerialName("total_commits") val totalCommits: Int,
    val commits: List<ComparedCommitNode>,
    val files: List<PatchNode> = emptyList(),
) {
    /** 上限に達したため、変えたファイルが欠けていることがある */
    val isCut: Boolean get() = files.size >= MAX_FILES
}

@Serializable
internal class ComparedCommitNode(
    val sha: String,
    private val commit: MessageNode,
) {
    fun toCompared() = ComparedCommit(sha, commit.title)
}

@Serializable
private class BaseData(
    val repository: BaseRepository,
)

@Serializable
private class BaseRepository(
    val pullRequest: BaseNode,
)

@Serializable
private class BranchesData(
    val repository: BranchesNode,
)

@Serializable
private class BranchesNode(
    val before: BranchNode? = null,
    val after: BranchNode? = null,
)

@Serializable
private class BranchNode(
    val id: String,
)

@Serializable
private class EndsData(
    val repository: EndsNode,
)

@Serializable
private class EndsNode(
    val before: EndNode? = null,
    val after: EndNode? = null,
    val pullRequest: BaseNode? = null,
)

@Serializable
private class EndNode(
    private val oid: String,
    private val messageHeadline: String,
) {
    fun toCompared() = ComparedCommit(oid, messageHeadline)
}

@Serializable
private class BaseNode(
    val baseRefOid: String,
)
