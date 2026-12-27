package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook

/** 1 か月の活動 */
data class MonthActivity(
    val month: ActiveMonth,
    /** 活動の無い種類は含まない */
    val groups: List<ActivityGroup>,
    /** 今のログインでは中身を読めない活動の数 */
    val hidden: Int,
)

/** 1 か月の、同じ種類の活動 */
data class ActivityGroup(
    val kind: ActivityKind,
    val total: Int,
    /** 多いものから順に並ぶ */
    val places: List<ActivityPlace>,
)

enum class ActivityKind(
    internal val label: String,
    internal val glyph: Glyph,
) {
    Commit("Commits", Glyph.Commit),
    Repository("Created repositories", Glyph.Repository),
    Pull("Pull requests", Glyph.Open),
    Review("Reviews", Glyph.Reviewer),
    Issue("Issues", Glyph.Issue),
}

/** 活動のあったリポジトリ */
data class ActivityPlace(
    val name: String,
    val url: String,
    /** 1 つずつの活動に意味が無い種類では null */
    val count: Int?,
    /** 初めの何件か。コミットは、1 つずつは見せない */
    val items: List<ActivityItem> = emptyList(),
    /** [items] に無い残りを、GitHub の検索で見る URL */
    val restUrl: String? = null,
) {
    val rest: Int get() = (count ?: 0) - items.size
}

/** PR か Issue */
data class ActivityItem(
    val number: Int,
    val title: String,
    val url: String,
    val look: (OctavoColors) -> StateLook,
)
