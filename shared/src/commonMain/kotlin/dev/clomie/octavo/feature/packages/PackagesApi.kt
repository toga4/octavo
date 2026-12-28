package dev.clomie.octavo.feature.packages

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PackageRef
import dev.clomie.octavo.core.github.PackageType
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.listing.ListPage
import dev.clomie.octavo.core.listing.PagedReader
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** Package と、一覧の 1 件 */
data class PackageItem(
    val id: Long,
    val ref: PackageRef,
    val visibility: PackageVisibility,
    /** つながるリポジトリ。つながっていないか、見る権限が無ければ null */
    val repository: RepositoryRef?,
    /** GitHub は、container の一覧では数を返さない */
    val versionCount: Int?,
    /** GitHub の Web で見る場所 */
    val url: String,
)

enum class PackageVisibility(
    val label: String,
) {
    Public("Public"),
    Internal("Internal"),
    Private("Private"),
}

data class PackageVersion(
    val id: Long,
    /** 版の番号。container では、中身から決まる値 (digest) になる */
    val name: String,
    /** container だけにある。付いていないことも多い */
    val tags: List<String>,
    val createdAt: Instant,
)

/** GitHub Packages を読む。REST にしか無く、`read:packages` の許可が要る */
class PackagesApi(
    private val gitHub: GitHubClient,
) {
    /** [owner] の Package の、種類ごとの 1 ページ目。[asksScopes] なら、読む許可が無いときに、利用者に足してもらう */
    suspend fun firstPages(
        owner: String,
        isOrganization: Boolean,
        asksScopes: Boolean,
    ): Map<PackageType, ListPage<PackageItem>> {
        val read =
            suspend {
                coroutineScope {
                    PackageType.entries
                        .map { type -> async { type to page(owner, isOrganization, type, number = 1) } }
                        .awaitAll()
                        .toMap()
                }
            }
        return if (asksScopes) gitHub.askingScopes(read) else read()
    }

    suspend fun page(
        owner: String,
        isOrganization: Boolean,
        type: PackageType,
        number: Int,
    ): ListPage<PackageItem> {
        val query =
            mapOf("package_type" to type.path, "per_page" to "${PagedReader.PAGE_SIZE}", "page" to "$number")
        val nodes = gitHub.get<List<PackageNode>>(listOf(rootOf(isOrganization), owner, "packages"), query, SCOPE)
        return ListPage(nodes.map { it.toItem(type) }, hasMore = nodes.size == PagedReader.PAGE_SIZE)
    }

    suspend fun find(
        ref: PackageRef,
        asksScopes: Boolean,
    ): PackageItem {
        val read =
            suspend {
                when (ref.isOrganization) {
                    null -> findOfAnyone(ref)
                    else -> gitHub.get<PackageNode>(ref.path(ref.isOrganization), scope = SCOPE)
                }.toItem(ref.type)
            }
        return if (asksScopes) gitHub.askingScopes(read) else read()
    }

    /** 持ち主が organization でなければ、organization の API は、見つからないと答える */
    private suspend fun findOfAnyone(ref: PackageRef): PackageNode =
        try {
            gitHub.get<PackageNode>(ref.path(isOrganization = true), scope = SCOPE)
        } catch (e: GitHubException.BadStatus) {
            if (e.status != NOT_FOUND) throw e
            gitHub.get<PackageNode>(ref.path(isOrganization = false), scope = SCOPE)
        }

    /** [item] の版を、新しいものから順に読む */
    suspend fun versions(
        item: PackageItem,
        number: Int,
    ): ListPage<PackageVersion> {
        val path = item.ref.path(item.ref.isOrganization == true) + "versions"
        val nodes =
            gitHub.get<List<VersionNode>>(
                path,
                mapOf("per_page" to "${PagedReader.PAGE_SIZE}", "page" to "$number"),
                SCOPE,
            )
        return ListPage(nodes.map { it.toVersion() }, hasMore = nodes.size == PagedReader.PAGE_SIZE)
    }

    private fun rootOf(isOrganization: Boolean) = if (isOrganization) "orgs" else "users"

    private fun PackageRef.path(isOrganization: Boolean) =
        listOf(rootOf(isOrganization), owner, "packages", type.path, name)

    private companion object {
        const val SCOPE = "read:packages"
        const val NOT_FOUND = 404
    }
}

@Serializable
private class PackageNode(
    private val id: Long,
    private val name: String,
    private val owner: OwnerNode,
    private val visibility: String,
    private val repository: RepositoryNode? = null,
    @SerialName("version_count") private val versionCount: Int? = null,
    @SerialName("html_url") private val url: String,
) {
    fun toItem(type: PackageType) =
        PackageItem(
            id,
            PackageRef(owner.login, owner.type == "Organization", type, name),
            // 知らない範囲は、だれでも見られるものとして見せない
            PackageVisibility.entries.find { it.name.lowercase() == visibility } ?: PackageVisibility.Private,
            repository?.let { RepositoryRef(it.owner.login, it.name) },
            versionCount,
            url,
        )
}

@Serializable
private class OwnerNode(
    val login: String,
    val type: String,
)

@Serializable
private class RepositoryNode(
    val name: String,
    val owner: OwnerNode,
)

@Serializable
private class VersionNode(
    private val id: Long,
    private val name: String,
    @SerialName("created_at") private val createdAt: Instant,
    private val metadata: MetadataNode? = null,
) {
    fun toVersion() = PackageVersion(id, name, metadata?.container?.tags.orEmpty(), createdAt)
}

@Serializable
private class MetadataNode(
    val container: ContainerNode? = null,
)

@Serializable
private class ContainerNode(
    val tags: List<String> = emptyList(),
)
