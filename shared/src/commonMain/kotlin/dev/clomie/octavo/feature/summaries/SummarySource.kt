package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.core.listing.ListPage
import dev.clomie.octavo.core.repository.RepositorySummary

/** 並べるリポジトリを読む所 */
interface SummarySource {
    /** 選べる並べ方。初めのものを、初めに使う */
    val orders: List<SummaryOrder>

    /** [filter] に合うものを、先頭から読む。続きの位置は条件ごとに違うため、条件を変えるたびに作り直す */
    fun open(filter: SummaryFilter): SummaryPages

    /** 並ぶリポジトリの言語。多いものから順に並べる */
    suspend fun languages(): List<String>

    /** 覚えているものを捨て、次に読むときに GitHub から読み直す */
    fun forget() = Unit
}

/** 番号ごとに、1 ページを読む */
fun interface SummaryPages {
    suspend fun page(number: Int): SummaryPage
}

class SummaryPage(
    val list: ListPage<RepositorySummary>,
    /** GitHub が返す数の上限を超えたため、読めないものがある */
    val isCut: Boolean = false,
    /** 一部を読めなかったときの、GitHub の説明 */
    val error: String? = null,
)

/** 使っているリポジトリが多い言語から順に並べる */
internal fun List<String?>.byFrequency(): List<String> =
    filterNotNull()
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .map { it.key }
