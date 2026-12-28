package dev.clomie.octavo.feature.inbox

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.UserNode
import dev.clomie.octavo.core.github.delete
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.github.patch
import dev.clomie.octavo.core.github.put
import dev.clomie.octavo.core.listing.ListPage
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.markdown.ReferenceReader
import dev.clomie.octavo.core.query.quoted
import dev.clomie.octavo.core.timeline.LatestApi
import dev.clomie.octavo.core.timeline.LatestEvent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** GitHub の通知。GraphQL には無いため、REST API を使う */
class InboxApi(
    private val gitHub: GitHubClient,
    private val references: ReferenceReader,
    private val latest: LatestApi,
) {
    /**
     * 完了にしていない通知を、既読も含めて読む。
     *
     * GitHub の API には理由で絞る方法が無いため、すべてを読んで端末の中で絞る。
     */
    suspend fun list(): Inbox {
        val items = mutableListOf<InboxItem>()
        for (page in 1..MAX_PAGES) {
            val read = page(page, isDone = false)
            items += read.items
            if (!read.hasMore) return Inbox(items.distinctBy { it.id })
        }
        return Inbox(items.distinctBy { it.id }, isCut = true)
    }

    /** 完了にした通知か、完了にしていない通知の 1 ページ */
    suspend fun page(
        page: Int,
        isDone: Boolean,
    ): ListPage<InboxItem> {
        val query =
            mapOf("all" to "true", "is_done" to "$isDone", "per_page" to "$PAGE_SIZE", "page" to "$page")
        val items = gitHub.get<List<ThreadNode>>("notifications", query = query).map { it.toItem() }
        gitHub.titles.remember(items.map { it.subject })
        return ListPage(items, hasMore = items.size == PAGE_SIZE)
    }

    /** 指すものの状態と、詳しい場所を読む。読めなかったものは、結果に含めない */
    suspend fun details(items: List<InboxItem>): Map<String, SubjectDetail> {
        val threads = items.associateWith { it.subject.reference() }
        val found = references.read(threads.values.filterNotNull().toSet())
        return buildMap {
            for ((item, reference) in threads) {
                val look = reference?.let { found[it] }?.look
                val url = urlOf(item.subject)?.also { gitHub.titles.remember(it, item.subject.title) }
                if (look != null || url != null) put(item.id, SubjectDetail(look, url))
            }
        }
    }

    /** 通知が届くまでに、PR か Issue に最後に起きたことを読む。読めなかったものは、結果に含めない */
    suspend fun latest(items: List<InboxItem>): Map<String, LatestEvent> {
        val threads = items.associateWith { it.subject.reference() }
        val found =
            latest.read(buildMap { for ((item, at) in threads) if (at != null) put(at, item.updatedAt) })
        return buildMap { for ((item, at) in threads) found[at]?.let { put(item.id, it) } }
    }

    suspend fun markRead(id: String) = gitHub.patch("notifications", "threads", id)

    /** 一覧から消す。GitHub の API には、一覧に戻す方法が無い */
    suspend fun finish(id: String) = gitHub.delete("notifications", "threads", id)

    /** コメントするかメンションされるまで、通知が届かないようにする */
    suspend fun unsubscribe(id: String) {
        val _ = gitHub.put<JsonObject>("notifications", "threads", id, "subscription") { put("ignored", true) }
    }

    /** 通知だけでは分からない、1 件の場所。分かっているか、読めなければ null */
    private suspend fun urlOf(subject: InboxSubject): String? =
        when (subject.kind) {
            SubjectKind.Release -> releaseUrl(subject)
            SubjectKind.Discussion -> if (subject.number == null) discussionUrl(subject) else null
            else -> null
        }

    /** 番号の無い Discussion を、題名から探す。同じ題名のものがあれば、最後に更新したものにする */
    private suspend fun discussionUrl(subject: InboxSubject): String? {
        val words = "repo:${subject.repository} in:title sort:updated-desc ${subject.title.quoted()}"
        val found = optional { gitHub.graphql<FoundDiscussions>(DISCUSSION_QUERY) { put("query", words) }.readable }
        return found
            ?.search
            ?.nodes
            ?.find { it.title == subject.title }
            ?.url
    }

    /** 通知はリリースのタグを含まないため、読んで確かめる */
    private suspend fun releaseUrl(subject: InboxSubject): String? {
        val (owner, name) = subject.repository
        val id = subject.number ?: return null
        return optional { gitHub.get<ReleaseNode>("repos", owner, name, "releases", "$id") }?.url
    }

    private fun InboxSubject.reference(): MarkdownReference? {
        if (kind != SubjectKind.Pull && kind != SubjectKind.Issue) return null
        return number?.let { MarkdownReference(repository, it.toInt()) }
    }

    @Serializable
    private class ReleaseNode(
        @SerialName("html_url") val url: String,
    )

    @Serializable
    private class FoundDiscussions(
        val search: DiscussionNodes,
    )

    @Serializable
    private class DiscussionNodes(
        val nodes: List<DiscussionNode>,
    )

    @Serializable
    private class DiscussionNode(
        val title: String,
        val url: String,
    )

    companion object {
        private const val DISCUSSION_QUERY = """
            query(${'$'}query: String!) {
              search(type: DISCUSSION, query: ${'$'}query, first: 10) { nodes { ... on Discussion { title url } } }
            }
        """

        /** GitHub が 1 回で返す上限 */
        internal const val PAGE_SIZE = 50
        internal const val MAX_PAGES = 10
    }
}

@Serializable
private class ThreadNode(
    private val id: String,
    private val unread: Boolean,
    private val reason: String,
    @SerialName("updated_at") private val updatedAt: Instant,
    private val subject: SubjectNode,
    private val repository: RepositoryNode,
) {
    fun toItem() =
        InboxItem(id, subject.toSubject(repository.toRef()), repository.owner.toActor(), reason, unread, updatedAt)
}

@Serializable
private class RepositoryNode(
    @SerialName("full_name") private val fullName: String,
    val owner: UserNode,
) {
    fun toRef() = RepositoryRef(fullName.substringBefore('/'), fullName.substringAfter('/'))
}

@Serializable
private class SubjectNode(
    private val title: String,
    /** API での場所。無い種類がある */
    private val url: String? = null,
    private val type: String,
) {
    fun toSubject(repository: RepositoryRef): InboxSubject {
        val at = Places[type] ?: Place(SubjectKind.Other, "")
        val id = url?.substringAfterLast('/')
        // 番号が無ければ、一覧を開く
        val path = if (at.hasPage && id != null) "${at.path}/$id" else at.listPath
        return InboxSubject(repository, at.kind, title, id?.toLongOrNull(), "https://github.com/$repository$path")
    }
}

/** 通知が指す種類の、GitHub の Web での場所 */
private class Place(
    val kind: SubjectKind,
    val path: String,
    /** 後ろに API と同じ番号を付けると、1 件の場所になる */
    val hasPage: Boolean = false,
    val listPath: String = path,
)

/** GitHub の API の `subject.type` ごとの場所 */
private val Places =
    mapOf(
        "PullRequest" to Place(SubjectKind.Pull, "/pull", hasPage = true, listPath = "/pulls"),
        "Issue" to Place(SubjectKind.Issue, "/issues", hasPage = true),
        "Commit" to Place(SubjectKind.Commit, "/commit", hasPage = true, listPath = "/commits"),
        "Discussion" to Place(SubjectKind.Discussion, "/discussions", hasPage = true),
        // API の番号は、Web の場所に使えない
        "Release" to Place(SubjectKind.Release, "/releases"),
        "CheckSuite" to Place(SubjectKind.Actions, "/actions"),
        "WorkflowRun" to Place(SubjectKind.Actions, "/actions"),
        "RepositoryInvitation" to Place(SubjectKind.Invitation, "/invitations"),
        "RepositoryVulnerabilityAlert" to Place(SubjectKind.Security, "/security/dependabot"),
        "RepositoryDependabotAlertsThread" to Place(SubjectKind.Security, "/security/dependabot"),
    )
