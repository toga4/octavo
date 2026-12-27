package dev.clomie.octavo.feature.summaries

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

/** 並べる順 */
enum class SummaryOrder(
    internal val key: String,
    internal val label: String,
    /** GitHub に並べてもらえない一覧で使う順。null なら、GitHub が返した順のままにする */
    internal val comparator: Comparator<RepositorySummary>?,
) {
    /** star を付けた時刻は、star の一覧だけにある */
    Starred("starred-desc", "Recently starred", null),
    Updated("updated-desc", "Recently updated", compareByDescending { it.pushedAt }),
    Stars("stars-desc", "Most stars", compareByDescending { it.popularity.stars }),
}
