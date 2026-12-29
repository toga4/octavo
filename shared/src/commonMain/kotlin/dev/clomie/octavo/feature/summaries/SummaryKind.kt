package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.core.listing.OrderBasis
import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.core.repository.RepositoryTraits

/** 絞り込みで選ぶ、リポジトリの種類。GitHub の検索は、頼まないと fork を含めない */
enum class SummaryKind(
    internal val label: String,
    internal val qualifiers: String,
    internal val contains: (RepositoryTraits) -> Boolean,
) {
    All("All", "fork:true", { true }),
    Public("Public", "is:public fork:true", { !it.isPrivate }),
    Private("Private", "is:private fork:true", { it.isPrivate }),
    Source("Sources", "", { !it.isFork }),
    Fork("Forks", "fork:only", { it.isFork }),
    Archived("Archived", "archived:true fork:true", { it.isArchived }),
}

/** リポジトリを並べる基準 */
enum class SummaryOrder(
    internal val key: String,
    override val label: String,
    override val isTime: Boolean,
    /** GitHub に並べてもらえない一覧で使う、降順の比べ方。null なら、GitHub が返した順を降順とみなす */
    internal val comparator: Comparator<RepositorySummary>?,
) : OrderBasis {
    /** star を付けた時刻は、star の一覧だけにある */
    Starred("starred", "Starred", isTime = true, null),
    Updated("updated", "Updated", isTime = true, compareByDescending { it.pushedAt }),
    Stars("stars", "Stars", isTime = false, compareByDescending { it.popularity.stars }),
}
