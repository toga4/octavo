package dev.clomie.octavo.core.repository

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.LabelColor
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** 持ち主や興味から探すときの、リポジトリの紹介 */
data class RepositorySummary(
    val ref: RepositoryRef,
    val description: String?,
    val traits: RepositoryTraits,
    val language: Language?,
    val popularity: Popularity,
    /** 最後に push があった時刻。空のリポジトリでは、作った時刻 */
    val pushedAt: Instant,
)

/** リポジトリの種類。どれにも当たらないことも、いくつも当たることもある */
data class RepositoryTraits(
    val isPrivate: Boolean = false,
    val isFork: Boolean = false,
    /** 読むだけにして保管している (archive) */
    val isArchived: Boolean = false,
    /** fork の元の `持ち主/名前`。読めなければ null */
    val source: String? = null,
)

/** 主に使っている言語。[color] は、GitHub が言語ごとに決めた色 */
data class Language(
    val name: String,
    val color: LabelColor?,
)

data class Popularity(
    val stars: Int,
    val forks: Int,
)

/** GraphQL の `Repository` を受け取る形。問い合わせには [FIELDS] を使う */
@Serializable
class RepositorySummaryNode(
    private val nameWithOwner: String,
    private val description: String? = null,
    private val isPrivate: Boolean = false,
    private val isFork: Boolean = false,
    private val isArchived: Boolean = false,
    private val parent: ParentNode? = null,
    private val primaryLanguage: LanguageNode? = null,
    private val stargazerCount: Int = 0,
    private val forkCount: Int = 0,
    private val pushedAt: Instant? = null,
    private val createdAt: Instant,
) {
    fun toSummary() =
        RepositorySummary(
            RepositoryRef(nameWithOwner.substringBefore('/'), nameWithOwner.substringAfter('/')),
            description?.ifBlank { null },
            RepositoryTraits(isPrivate, isFork, isArchived, parent?.nameWithOwner),
            primaryLanguage?.toLanguage(),
            Popularity(stargazerCount, forkCount),
            pushedAt ?: createdAt,
        )

    companion object {
        const val FIELDS =
            "nameWithOwner description isPrivate isFork isArchived parent { nameWithOwner } " +
                "primaryLanguage { ${LanguageNode.FIELDS} } stargazerCount forkCount pushedAt createdAt"
    }
}

@Serializable
class ParentNode(
    val nameWithOwner: String,
)

/** GraphQL の `Language` を受け取る形。問い合わせには [FIELDS] を使う */
@Serializable
class LanguageNode(
    private val name: String,
    private val color: String? = null,
) {
    fun toLanguage() = Language(name, color?.let { LabelColor.parse(it.removePrefix("#")) })

    companion object {
        const val FIELDS = "name color"
    }
}
