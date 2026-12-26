package dev.clomie.octavo.feature.inbox

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.delete
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.github.patch
import dev.clomie.octavo.core.github.put
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.markdown.ReferenceReader
import dev.clomie.octavo.core.timeline.LatestApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
            val query =
                mapOf("all" to "true", "is_done" to "false", "per_page" to "$PAGE_SIZE", "page" to "$page")
            val threads = gitHub.get<List<ThreadNode>>("notifications", query = query)
            items += threads.map { it.toItem() }
            if (threads.size < PAGE_SIZE) return Inbox(items.distinctBy { it.id })
        }
        return Inbox(items.distinctBy { it.id }, isCut = true)
    }

    /** 指すものの状態・詳しい場所・最後に起きたことを読む。読めなかったものは、結果に含めない */
    suspend fun details(items: List<InboxItem>): Map<String, SubjectDetail> =
        coroutineScope {
            val threads = items.associateWith { it.subject.reference() }
            val notified =
                buildMap { for ((item, reference) in threads) if (reference != null) put(reference, item.updatedAt) }
            val found = async { references.read(notified.keys) }
            // 読めなければ、届いた理由だけを見せる
            val events = async { optional { latest.read(notified) }.orEmpty() }
            buildMap {
                for ((item, reference) in threads) {
                    val look = reference?.let { found.await()[it] }?.look
                    val url = if (item.subject.kind == SubjectKind.Release) releaseUrl(item.subject) else null
                    val event = reference?.let { events.await()[it] }
                    if (look != null || url != null || event != null) put(item.id, SubjectDetail(look, url, event))
                }
            }
        }

    suspend fun markRead(id: String) = gitHub.patch("notifications", "threads", id)

    /** 一覧から消す。GitHub の API には、一覧に戻す方法が無い */
    suspend fun finish(id: String) = gitHub.delete("notifications", "threads", id)

    /** コメントするかメンションされるまで、通知が届かないようにする */
    suspend fun unsubscribe(id: String) {
        val _ = gitHub.put<JsonObject>("notifications", "threads", id, "subscription") { put("ignored", true) }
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

    companion object {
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
    fun toItem() = InboxItem(id, subject.toSubject(repository.toRef()), reason, unread, updatedAt)
}

@Serializable
private class RepositoryNode(
    @SerialName("full_name") private val fullName: String,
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
