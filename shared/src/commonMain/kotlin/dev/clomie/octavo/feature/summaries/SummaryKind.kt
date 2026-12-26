package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.core.repository.RepositoryTraits

/** 絞り込みで選ぶ、リポジトリの種類。GitHub の検索は、頼まないと fork を含めない */
enum class SummaryKind(
    internal val label: String,
    internal val qualifiers: String,
    internal val contains: (RepositoryTraits) -> Boolean,
) {
    All("すべて", "fork:true", { true }),
    Public("公開", "is:public fork:true", { !it.isPrivate }),
    Private("非公開", "is:private fork:true", { it.isPrivate }),
    Source("fork 以外", "", { !it.isFork }),
    Fork("fork", "fork:only", { it.isFork }),
    Archived("保管したもの", "archived:true fork:true", { it.isArchived }),
}

/** 並べる順 */
enum class SummaryOrder(
    internal val key: String,
    internal val label: String,
    /** GitHub に並べてもらえない一覧で使う順。null なら、GitHub が返した順のままにする */
    internal val comparator: Comparator<RepositorySummary>?,
) {
    /** star を付けた時刻は、star の一覧だけにある */
    Starred("starred-desc", "star を付けた順", null),
    Updated("updated-desc", "更新が新しい順", compareByDescending { it.pushedAt }),
    Stars("stars-desc", "star が多い順", compareByDescending { it.popularity.stars }),
}
