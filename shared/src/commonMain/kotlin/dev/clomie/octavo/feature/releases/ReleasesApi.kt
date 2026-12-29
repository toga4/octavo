package dev.clomie.octavo.feature.releases

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.WRITERS
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.markdown.firstText
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.release.ReleaseKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** 一覧に並べる Release */
data class ReleaseItem(
    /** REST API が Release を見分ける番号 */
    val id: Long,
    val ref: ReleaseRef,
    val kind: ReleaseKind,
    /** 何が変わったかを伝える、短い文。無ければ空 */
    val summary: String,
    val publishedAt: Instant,
    /** GitHub の Web で見る場所 */
    val url: String,
)

/** 一覧の 1 ページ */
class ReleasePage(
    val releases: Nodes<ReleaseItemNode>,
    /** 利用者が Release を作れる */
    val canWrite: Boolean,
)

class ReleasesApi(
    private val gitHub: GitHubClient,
) {
    /** 新しいものから順に、[after] の続きを読む */
    suspend fun page(
        repository: RepositoryRef,
        after: String?,
    ): ReleasePage {
        val node =
            gitHub
                .graphql<ReleasesData>(QUERY) {
                    put("owner", repository.owner)
                    put("repo", repository.name)
                    put("after", after)
                }.complete()
                .repository
        return ReleasePage(
            node.releases,
            canWrite = !node.isArchived && node.viewerPermission in WRITERS,
        )
    }

    @Serializable
    private class ReleasesData(
        val repository: RepositoryNode,
    )

    @Serializable
    private class RepositoryNode(
        val viewerPermission: String? = null,
        val isArchived: Boolean = false,
        val releases: Nodes<ReleaseItemNode>,
    )

    private companion object {
        const val QUERY =
            "query(\$owner: String!, \$repo: String!, \$after: String) { " +
                "repository(owner: \$owner, name: \$repo) { viewerPermission isArchived " +
                "releases(first: ${PagedReader.PAGE_SIZE}, after: \$after, " +
                "orderBy: { field: CREATED_AT, direction: DESC }) { ${Nodes.PAGE_INFO} nodes { " +
                "databaseId tagName name isDraft isPrerelease isLatest createdAt publishedAt url " +
                "shortDescriptionHTML(limit: 200) } } } }"
    }
}

@Serializable
class ReleaseItemNode(
    private val databaseId: Long,
    private val tagName: String,
    private val name: String? = null,
    private val isDraft: Boolean,
    private val isPrerelease: Boolean,
    private val isLatest: Boolean,
    private val createdAt: Instant,
    private val publishedAt: Instant? = null,
    private val url: String,
    private val shortDescriptionHTML: String? = null,
) {
    fun toItem(repository: RepositoryRef) =
        ReleaseItem(
            databaseId,
            ReleaseRef(repository, tagName),
            ReleaseKind.of(isDraft, isPrerelease, isLatest),
            summaryOf(tagName, name.orEmpty(), shortDescriptionHTML.orEmpty()),
            publishedAt ?: createdAt,
            url,
        )
}

/** 名前がタグの繰り返しなら、代わりに変更点の初めの文を使う。GitHub が変更点に足す、PR の作者と番号は除く */
internal fun summaryOf(
    tag: String,
    name: String,
    descriptionHtml: String,
): String =
    if (name.isBlank() || (tag.isNotEmpty() && tag.removePrefix("v") in name)) {
        readMarkdown(descriptionHtml).firstText().replace(PullCredit, "")
    } else {
        name
    }

private val PullCredit = Regex("""\s+by @\S+ in \S+$""")
