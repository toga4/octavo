package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.Site
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.repository.Popularity
import dev.clomie.octavo.core.repository.RepositoryTraits
import kotlin.time.Instant

/** リポジトリの概要のうち、すぐに読めるもの */
data class Overview(
    val id: String,
    val about: About,
    val attention: Attention,
    /** 使っている言語の割合。多い順に並べる */
    val languages: List<LanguageShare> = emptyList(),
    /** 既定のブランチの最新のコミット。コミットがまだ無ければ null */
    val latest: LatestCommit? = null,
    /** GitHub が最新版として示す Release。無ければ null */
    val release: LatestRelease? = null,
) {
    /** star を付けるか外す */
    fun starred(isOn: Boolean): Overview {
        if (attention.isStarred == isOn) return this
        val popularity = attention.popularity
        val stars = popularity.stars + if (isOn) 1 else -1
        return copy(attention = attention.copy(popularity = popularity.copy(stars = stars), isStarred = isOn))
    }
}

/** 持ち主が書いた紹介 */
data class About(
    val description: List<MarkdownBlock> = emptyList(),
    val site: Site? = null,
    val topics: List<String> = emptyList(),
    val traits: RepositoryTraits = RepositoryTraits(),
)

/** 注目している人の数 */
data class Attention(
    val popularity: Popularity,
    val watchers: Int,
    /** 利用者が star を付けている */
    val isStarred: Boolean = false,
)

data class LatestCommit(
    val id: String,
    /** コミットのあるブランチの根 */
    val root: CodePlace,
    val sha: String,
    /** コミットの文の 1 行目 */
    val title: String,
    val author: Actor,
    val committedAt: Instant,
)

/** リポジトリの概要のうち、GitHub が返すまでに時間がかかるもの。後から埋めても動かないように、行の右の端に置く */
data class OverviewDetails(
    /** 最新のコミットの CI */
    val checks: CheckSummary? = null,
    /** 既定のブランチのコミットの数 */
    val commits: Int? = null,
    val branches: Int? = null,
    /** すべての Release の数 */
    val releases: Int? = null,
)

/** リポジトリの概要のうち、概要と並べて、別の問い合わせで読むもの。無いか、GitHub が返さなければ null か空 */
data class OverviewCredits(
    /** コミットの多い人から順に、一部だけを並べる */
    val contributors: List<Actor> = emptyList(),
    val license: License? = null,
)

data class LatestRelease(
    val ref: ReleaseRef,
    val publishedAt: Instant?,
)

data class License(
    val name: String,
    /** ライセンスを書いたファイル */
    val path: String,
)
