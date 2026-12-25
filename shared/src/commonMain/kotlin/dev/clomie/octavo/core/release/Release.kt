package dev.clomie.octavo.core.release

import dev.clomie.octavo.core.download.RemoteFile
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.reaction.Reactions
import kotlinx.serialization.Serializable
import kotlin.time.Instant

data class Release(
    val ref: ReleaseRef,
    /** 付けた名前。名前が無いか、タグと同じ内容なら、タグ */
    val title: String,
    val kind: ReleaseKind,
    /** 退会した人なら [Actor.Ghost] */
    val author: Actor,
    val publishedAt: Instant,
    /** タグが指すコミット */
    val sha: String?,
    val body: List<MarkdownBlock>,
    val files: List<ReleaseFile>,
    val reactions: Reactions,
)

enum class ReleaseKind {
    /** GitHub が最新版として示すもの */
    Latest,
    Published,
    Prerelease,

    /** まだ公開していない */
    Draft,
}

/** Release に付いたファイル 1 つ */
data class ReleaseFile(
    val name: String,
    /** GitHub がその場で作るソースコードのファイルでは null */
    val bytes: Long?,
    val downloadCount: Int?,
    /** 端末に保存するときに使う場所 */
    val file: RemoteFile,
)

/** GraphQL の Release。問い合わせには [FIELDS] を使う */
@Serializable
internal class ReleaseNode(
    private val id: String,
    private val tagName: String,
    private val name: String? = null,
    private val isDraft: Boolean,
    private val isPrerelease: Boolean,
    private val isLatest: Boolean,
    private val createdAt: Instant,
    private val publishedAt: Instant? = null,
    private val author: ActorNode? = null,
    private val tagCommit: CommitNode? = null,
    private val descriptionHTML: String? = null,
    val releaseAssets: Nodes<AssetNode>,
    private val viewerCanReact: Boolean,
    private val reactionGroups: List<ReactionGroupNode>? = null,
) {
    /** [assets] は、続きのページも含めた、すべてのファイル */
    fun toRelease(
        repository: RepositoryRef,
        assets: List<AssetNode>,
    ): Release {
        val ref = ReleaseRef(repository, tagName)
        return Release(
            ref = ref,
            title = releaseTitle(name, tagName),
            kind = releaseKind(isDraft, isPrerelease, isLatest),
            author = author?.toActor() ?: Actor.Ghost,
            publishedAt = publishedAt ?: createdAt,
            sha = tagCommit?.oid,
            body = readMarkdown(descriptionHTML.orEmpty()),
            // 端末にインストールできるものを、先に見せる
            files = assets.map { it.toFile(ref) }.sortedByDescending { it.name.endsWith(".apk") } + ref.sources(),
            reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
        )
    }

    @Serializable
    class CommitNode(
        val oid: String,
    )

    @Serializable
    class AssetNode(
        private val id: String,
        private val name: String,
        private val size: Long,
        private val downloadCount: Int,
    ) {
        fun toFile(ref: ReleaseRef) =
            ReleaseFile(
                name,
                size,
                downloadCount,
                RemoteFile("release:$id", ref.repository.path("releases", "assets", id), name, BINARY),
            )
    }

    companion object {
        /** ファイルの中身を頼む形式。指定しないと、GitHub はファイルの説明を返す */
        const val BINARY = "application/octet-stream"

        const val ASSETS = "${Nodes.PAGE_INFO} nodes { id name size downloadCount }"
        const val FIELDS =
            "id tagName name isDraft isPrerelease isLatest createdAt publishedAt author { ${ActorNode.FIELDS} } " +
                "tagCommit { oid } descriptionHTML ${ReactionGroupNode.FIELDS} releaseAssets(first: 100) { $ASSETS }"
    }
}

internal fun releaseTitle(
    name: String?,
    tag: String,
): String = name?.takeUnless { it.isBlank() || it == tag.removePrefix("v") } ?: tag

internal fun releaseKind(
    isDraft: Boolean,
    isPrerelease: Boolean,
    isLatest: Boolean,
): ReleaseKind =
    when {
        isDraft -> ReleaseKind.Draft
        isPrerelease -> ReleaseKind.Prerelease
        isLatest -> ReleaseKind.Latest
        else -> ReleaseKind.Published
    }

/** GitHub がタグから作る、ソースコードのファイル */
private fun ReleaseRef.sources(): List<ReleaseFile> =
    listOf("zip" to "zip", "tar.gz" to "tar").map { (extension, kind) ->
        val file =
            RemoteFile(
                key = "source:$repository:$tag:$kind",
                path = repository.path("${kind}ball", "refs", "tags") + tag.split('/'),
                name = "${repository.name}-${tag.replace('/', '-')}.$extension",
            )
        ReleaseFile("Source code ($extension)", bytes = null, downloadCount = null, file)
    }

private fun RepositoryRef.path(vararg rest: String) = listOf("repos", owner, name) + rest
