package dev.clomie.octavo.core.artifact

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.REST_PAGE_SIZE
import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.github.allPages
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.path
import dev.clomie.octavo.core.markdown.readMarkdown
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** Issue と PR に添えた artifact を読む。GraphQL には無く、REST API の public preview だけで読める */
class ItemArtifactApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    /**
     * [item] に添えたもの。public preview の API なので、読めなければ空にし、[item] は見られるようにする。
     *
     * PR では、コミットを指定しないと、今の先頭のコミットに合う版と、コミットに結び付いていない版だけを GitHub が返す。
     * push する前に添えたものも見られるように、結び付いたコミットに関わらず、それぞれの一番新しい版を読む。
     */
    suspend fun list(item: TrackedRef): List<ItemArtifact> =
        try {
            allPages { page ->
                gitHub.get<List<ArtifactNode>>(
                    item.artifactsPath,
                    item.anyCommit + mapOf("per_page" to "$REST_PAGE_SIZE", "page" to "$page"),
                )
            }.map { it.toArtifact(item) }.onEach { gitHub.titles.remember(it.ref.titleKey, it.name) }
        } catch (e: GitHubException.SignedOut) {
            throw e
        } catch (_: GitHubException) {
            emptyList()
        }

    /** 一覧で読んだ、[ref] の名前 */
    fun knownName(ref: ItemArtifactRef): String? = gitHub.titles[ref.titleKey]

    suspend fun load(ref: ItemArtifactRef): LoadedArtifact {
        // 応答には前の版の本文も並ぶ。使わないため、一番新しい版だけにする
        val node = gitHub.get<DetailNode>(ref.item.artifactsPath + "${ref.number}", mapOf("per_page" to "1")).artifact
        val artifact = node.toArtifact(ref.item)
        val content =
            when (val kind = artifact.kind) {
                ItemArtifact.Kind.Document -> {
                    val html = node.bodyHtml ?: render(node.body, ref.item)
                    LoadedArtifact.Content.Document(withContext(computation) { readMarkdown(html) })
                }

                ItemArtifact.Kind.Page -> {
                    LoadedArtifact.Content.Page(node.body)
                }

                is ItemArtifact.Kind.Link -> {
                    LoadedArtifact.Content.Outside(kind.url)
                }

                ItemArtifact.Kind.Other -> {
                    LoadedArtifact.Content.Outside(ref.url)
                }
            }
        return LoadedArtifact(artifact, content)
    }

    /** GitHub は、PR の artifact と、整えるのに時間がかかった文書では、HTML を返さない */
    private suspend fun render(
        markdown: String,
        item: TrackedRef,
    ): String =
        gitHub.post(
            listOf("markdown"),
            buildJsonObject {
                put("text", markdown)
                put("mode", "gfm")
                put("context", "${item.repository}")
            },
        )

    /** 題名を覚えるときの名前。PR の artifact は、[ItemArtifactRef.url] では見分けられない */
    private val ItemArtifactRef.titleKey get() = "${item.url}/artifacts/$number"

    private val TrackedRef.artifactsPath: List<String>
        get() {
            val kind =
                when (this) {
                    is IssueRef -> "issues"
                    is PullRequestRef -> "pulls"
                }
            return repository.path(kind, "$number", "artifacts")
        }

    private val TrackedRef.anyCommit: Map<String, String>
        get() =
            when (this) {
                is IssueRef -> emptyMap()
                is PullRequestRef -> mapOf("commit_oid" to "all")
            }

    @Serializable
    private class DetailNode(
        val artifact: ArtifactNode,
    )

    @Serializable
    private class ArtifactNode(
        private val number: Int,
        private val type: String,
        private val name: String,
        val body: String = "",
        /** Issue の artifact にだけある。`embedded_html` では、HTML を Markdown として整えたもので、使えない */
        @SerialName("body_html") val bodyHtml: String? = null,
        private val creator: PersonNode? = null,
        @SerialName("updated_by_actor") private val editor: PersonNode? = null,
        @SerialName("updated_at") private val updatedAt: Instant,
        /** PR の artifact にだけある */
        @SerialName("commit_oid") private val commit: String? = null,
    ) {
        fun toArtifact(item: TrackedRef) =
            ItemArtifact(
                ItemArtifactRef(item, number),
                name,
                kind,
                (editor ?: creator)?.toActor() ?: Actor.Ghost,
                updatedAt,
                commit,
            )

        private val kind: ItemArtifact.Kind
            get() {
                val url = body.trim()
                return when {
                    type == "generic" || type == "plan" -> ItemArtifact.Kind.Document
                    type == "embedded_html" -> ItemArtifact.Kind.Page
                    type == "link" && WebUrl.matches(url) -> ItemArtifact.Kind.Link(url)
                    else -> ItemArtifact.Kind.Other
                }
            }
    }

    /** 名前と番号だけの利用者 */
    @Serializable
    private class PersonNode(
        private val login: String,
        private val id: Long,
    ) {
        fun toActor(): Actor {
            val isBot = login.endsWith("[bot]")
            val avatar = "https://avatars.githubusercontent.com/u/$id?s=64"
            return Actor(login, avatar, isPerson = !isBot)
        }
    }

    private companion object {
        /** リンクの中身は、だれでも好きな文を書ける。ブラウザで開ける URL だけを、リンクとして扱う */
        val WebUrl = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    }
}
