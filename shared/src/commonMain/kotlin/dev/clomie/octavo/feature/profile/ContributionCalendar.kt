package dev.clomie.octavo.feature.profile

import kotlinx.datetime.format.MonthNames

/** 1 日の活動の数 */
data class ContributionDay(
    /** `2026-12-26` の形の日付 */
    val date: String,
    /** 0 が日曜日 */
    val weekday: Int,
    val count: Int,
    /** 活動の多さ。0 から [MAX_LEVEL] まで。GitHub が、その人の中での多さで決める */
    val level: Int,
) {
    val month: String get() = date.substringBeforeLast('-')

    companion object {
        const val MAX_LEVEL = 4
    }
}

/** 1 年分の草のグラフ */
data class ContributionCalendar(
    /** 1 年の数。読めない活動の数を含むことがある */
    val total: Int,
    /** 日曜日から始まる週ごとの日。初めと終わりの週は、7 日より短いことがある */
    val weeks: List<List<ContributionDay>>,
) {
    /** 活動のあった月。新しいものから順に並べる */
    internal val months: List<ActiveMonth> =
        weeks
            .flatten()
            .groupBy { it.month }
            .map { (_, days) -> ActiveMonth(days.first().date, days.last().date, days.sumOf { it.count }) }
            .filter { it.count > 0 }
            .sortedByDescending { it.first }
}

/** 活動のあった月の、見せる範囲の初めと終わりの日。1 年の端の月は、途中から始まることがある */
data class ActiveMonth(
    val first: String,
    val last: String,
    val count: Int,
) {
    /** 同じ範囲かを見分ける値。[count] は、読み直すと増えることがある */
    val key: String get() = "$first/$last"

    val label: String
        get() {
            val (year, month) = first.split('-')
            return "${MonthNames.ENGLISH_FULL.names[month.toInt() - 1]} $year"
        }
}
