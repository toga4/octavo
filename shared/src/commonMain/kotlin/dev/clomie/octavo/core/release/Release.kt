package dev.clomie.octavo.core.release

import dev.clomie.octavo.core.download.RemoteFile
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.path
import dev.clomie.octavo.core.markdown.DocumentHtml
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.reaction.Reactions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

data class Release(
    /** REST API が Release を見分ける番号 */
    val id: Long,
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
    /** 作った人が付けたファイル */
    val files: List<ReleaseFile>,
    /** GitHub がタグから作る、ソースコードのファイル */
    val sources: List<ReleaseFile>,
    val reactions: Reactions,
    /** 利用者が書き換えられる */
    val canEdit: Boolean = false,
)

enum class ReleaseKind {
    /** GitHub が最新版として示すもの */
    Latest,
    Published,
    Prerelease,

    /** まだ公開していない */
    Draft,
    ;

    companion object {
        fun of(
            isDraft: Boolean,
            isPrerelease: Boolean,
            isLatest: Boolean,
        ): ReleaseKind =
            when {
                isDraft -> Draft
                isPrerelease -> Prerelease
                isLatest -> Latest
                else -> Published
            }
    }
}

/** Release に付いたファイル 1 つ */
data class ReleaseFile(
    val name: String,
    /** GitHub がその場で作るファイルでは null */
    val bytes: Long?,
    val downloadCount: Int?,
    /** 端末に保存するときに使う場所 */
    val file: RemoteFile,
)

/** GraphQL の Release。問い合わせには [FIELDS] を使う */
@Serializable
internal class ReleaseNode(
    private val id: String,
    /** REST API が Release を見分ける番号 */
    val databaseId: Long,
    private val tagName: String,
    private val name: String? = null,
    private val isDraft: Boolean,
    private val isPrerelease: Boolean,
    private val isLatest: Boolean,
    private val createdAt: Instant,
    private val publishedAt: Instant? = null,
    private val author: ActorNode? = null,
    private val tagCommit: CommitNode? = null,
    @SerialName("descriptionHTML") private val description: DocumentHtml? = null,
    private val viewerCanReact: Boolean,
    private val reactionGroups: List<ReactionGroupNode>? = null,
) {
    fun toRelease(
        repository: RepositoryRef,
        assets: List<AssetNode>,
        canEdit: Boolean,
    ): Release {
        val ref = ReleaseRef(repository, tagName)
        return Release(
            id = databaseId,
            ref = ref,
            title = releaseTitle(name, tagName),
            kind = ReleaseKind.of(isDraft, isPrerelease, isLatest),
            author = author?.toActor() ?: Actor.Ghost,
            publishedAt = publishedAt ?: createdAt,
            sha = tagCommit?.oid,
            // GitHub が作る説明は、参照の前に題名を書いている。GitHub の Web も、Release では置き換えない
            body = description.orEmpty(),
            // 端末にインストールできるものを、先に見せる
            files = assets.map { it.toFile(repository) }.sortedByDescending { it.name.endsWith(".apk") },
            sources = ref.sources(),
            reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
            canEdit = canEdit,
        )
    }

    @Serializable
    class CommitNode(
        val oid: String,
    )

    companion object {
        const val FIELDS =
            "id databaseId tagName name isDraft isPrerelease isLatest createdAt publishedAt " +
                "author { ${ActorNode.FIELDS} } tagCommit { oid } descriptionHTML ${ReactionGroupNode.FIELDS}"
    }
}

/** REST API の、Release に付いたファイル。GraphQL は、保存するときに使う番号を返さない */
@Serializable
internal class AssetNode(
    private val id: Long,
    private val name: String,
    private val size: Long,
    @SerialName("download_count") private val downloadCount: Int,
) {
    fun toFile(repository: RepositoryRef) =
        ReleaseFile(
            name,
            size,
            downloadCount,
            RemoteFile("release:$id", repository.path("releases", "assets", "$id"), name, BINARY),
        )
}

/** ファイルの中身を頼む形式。指定しないと、GitHub はファイルの説明を返す */
private const val BINARY = "application/octet-stream"

/** 名前が無いか、タグと同じ内容なら、タグ */
internal fun releaseTitle(
    name: String?,
    tag: String,
): String = name?.takeUnless { it.isBlank() || it == tag.removePrefix("v") } ?: tag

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
