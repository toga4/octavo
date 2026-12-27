package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckedCommitNode
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.CountNode
import dev.clomie.octavo.core.github.GitActorNode
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Site
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.repository.LanguageNode
import dev.clomie.octavo.core.repository.ParentNode
import dev.clomie.octavo.core.repository.Popularity
import dev.clomie.octavo.core.repository.RepositoryTraits
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
internal class OverviewData(
    val repository: OverviewNode,
)

/** GraphQL の `Repository` から、概要に見せるものを受け取る形。問い合わせには [FIELDS] を使う */
@Serializable
internal class OverviewNode(
    private val id: String,
    private val descriptionHTML: String? = null,
    private val homepageUrl: String? = null,
    private val repositoryTopics: Nodes<TopicNode> = Nodes.none(),
    private val isPrivate: Boolean = false,
    private val isFork: Boolean = false,
    private val isArchived: Boolean = false,
    private val parent: ParentNode? = null,
    private val stargazerCount: Int = 0,
    private val forkCount: Int = 0,
    private val viewerHasStarred: Boolean = false,
    private val watchers: CountNode? = null,
    private val languages: LanguagesNode? = null,
    private val defaultBranchRef: BranchNode? = null,
) {
    fun toOverview(repository: RepositoryRef) =
        Overview(
            id,
            About(
                readMarkdown(descriptionHTML.orEmpty()),
                Site.of(homepageUrl),
                repositoryTopics.firstPage().map { it.topic.name },
                RepositoryTraits(isPrivate, isFork, isArchived, parent?.nameWithOwner),
            ),
            Attention(Popularity(stargazerCount, forkCount), watchers?.totalCount ?: 0, viewerHasStarred),
            languages?.toShares().orEmpty(),
            defaultBranchRef?.toCommit(repository),
        )

    companion object {
        const val FIELDS =
            "id descriptionHTML homepageUrl isPrivate isFork isArchived parent { nameWithOwner } " +
                "repositoryTopics(first: 20) { ${Nodes.PAGE_INFO} nodes { topic { name } } } " +
                "stargazerCount forkCount viewerHasStarred watchers { totalCount } " +
                "languages(first: 10, orderBy: {field: SIZE, direction: DESC}) { " +
                "totalSize edges { size node { ${LanguageNode.FIELDS} } } } " +
                "defaultBranchRef { name target { ... on Commit { " +
                "id oid messageHeadline committedDate author { ${GitActorNode.FIELDS} } } } }"
    }
}

@Serializable
internal class TopicNode(
    val topic: NameNode,
) {
    @Serializable
    class NameNode(
        val name: String,
    )
}

@Serializable
internal class LanguagesNode(
    private val totalSize: Long,
    private val edges: List<EdgeNode>,
) {
    fun toShares() = LanguageShare.of(edges.map { it.node.toLanguage() to it.size }, totalSize)

    @Serializable
    class EdgeNode(
        val size: Long,
        val node: LanguageNode,
    )
}

@Serializable
internal class BranchNode(
    private val name: String,
    private val target: TargetNode? = null,
) {
    fun toCommit(repository: RepositoryRef) = target?.toCommit(CodePlace(repository, name))

    @Serializable
    class TargetNode(
        private val id: String,
        private val oid: String,
        private val messageHeadline: String,
        private val committedDate: Instant,
        private val author: GitActorNode? = null,
    ) {
        fun toCommit(root: CodePlace) =
            LatestCommit(id, root, oid, messageHeadline, author?.toActor() ?: Actor.Ghost, committedDate)
    }
}

@Serializable
internal class DetailsData(
    val repository: ReleasesNode? = null,
    val commit: CheckedCommitNode? = null,
    val counted: HistoryNode? = null,
) {
    @Serializable
    class HistoryNode(
        val history: CountNode,
    )
}

/** GraphQL の `Repository` から、Release の数と最新版を受け取る形。問い合わせには [FIELDS] を使う */
@Serializable
internal class ReleasesNode(
    private val releases: CountNode? = null,
    private val latestRelease: ReleaseNode? = null,
) {
    fun toRelease(repository: RepositoryRef) =
        latestRelease?.let {
            LatestRelease(ReleaseRef(repository, it.tagName), it.publishedAt, releases?.totalCount ?: 1)
        }

    @Serializable
    class ReleaseNode(
        val tagName: String,
        val publishedAt: Instant? = null,
    )

    companion object {
        const val FIELDS = "releases { totalCount } latestRelease { tagName publishedAt }"
    }
}

/** REST API の、ライセンスのファイル */
@Serializable
internal class LicenseFileNode(
    private val path: String,
    private val license: LicenseNode? = null,
) {
    /** GitHub がどのライセンスか見分けられなければ、ファイルの名前を見せる */
    fun toLicense() = License(license?.takeIf { it.spdxId != UNKNOWN }?.name ?: path.substringAfterLast('/'), path)

    @Serializable
    class LicenseNode(
        val name: String,
        @SerialName("spdx_id") val spdxId: String? = null,
    )
}

/** GitHub が、どのライセンスか見分けられなかったときの名前 */
private const val UNKNOWN = "NOASSERTION"
