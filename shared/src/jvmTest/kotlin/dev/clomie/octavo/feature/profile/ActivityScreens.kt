package dev.clomie.octavo.feature.profile

import androidx.compose.foundation.lazy.LazyColumn
import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** 概要の終わりに続ける、草のグラフと活動 */
class ActivityScreens {
    @Test
    fun loaded() = render("activity", state)

    @Test
    fun light() = render("activity-light", state, darkTheme = false)

    @Test
    fun choosingYear() = render("activity-years", state) { press(x = 360f, y = 16f) }

    @Test
    fun failed() = render("activity-failed", ActivityUiState(progress = Progress(error = "通信に失敗した")))

    @Test
    fun reading() = render("activity-reading", ActivityUiState())

    /** 初めは最近の週を見せ、押した所の日を選ぶ */
    @Test
    fun selectsPressedDay() {
        val picked = mutableListOf<String>()
        // 右の端の列の、いちばん上の行。右の余白が 14、列の幅が 14
        render("activity-day", state, onPerform = { if (it is ActivityAction.SelectDay) picked += it.day.date }) {
            press(x = 412f - 14f - 9f, y = 33f + 10f + 16f + 6f)
        }

        assertEquals(listOf("2026-12-20"), picked)
    }

    private fun render(
        name: String,
        state: ActivityUiState,
        darkTheme: Boolean = true,
        onPerform: (ActivityAction) -> Unit = {},
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) { LazyColumn { activity(state, onPerform, onRetry = {}) } }

    private companion object {
        val LAST: LocalDate = LocalDate.of(2026, 12, 26)

        /** 平日に多く、週末に少ない 1 年 */
        val calendar: ContributionCalendar =
            generateSequence(LAST.minusDays(364)) { it.plusDays(1) }
                .takeWhile { it <= LAST }
                .map { date ->
                    val weekday = date.dayOfWeek.value % 7
                    val count = if (weekday in 1..5) (date.dayOfYear * 7 + weekday * 5) % 23 else date.dayOfYear % 3
                    ContributionDay("$date", weekday, count, level = if (count == 0) 0 else minOf(4, 1 + count / 5))
                }.fold(mutableListOf<MutableList<ContributionDay>>()) { weeks, day ->
                    if (day.weekday == 0 || weeks.isEmpty()) weeks += mutableListOf<ContributionDay>()
                    weeks.last() += day
                    weeks
                }.let { weeks -> ContributionCalendar(weeks.flatten().sumOf { it.count }, weeks) }

        fun pull(
            number: Int,
            title: String,
            state: PullState,
        ) = ActivityItem(number, title, "") { StateLook(state.name, state.glyph, state.color(it)) }

        val december = calendar.months[0]
        val november = calendar.months[1]
        val state =
            ActivityUiState(
                years = listOf(2026, 2025, 2024, 2023),
                calendar = calendar,
                day = calendar.weeks[50][3],
                months =
                    mapOf(
                        december.key to
                            MonthActivity(
                                december,
                                listOf(
                                    ActivityGroup(
                                        ActivityKind.Commit,
                                        436,
                                        listOf(
                                            ActivityPlace("hana-k/wrap", "", 410),
                                            ActivityPlace("nagi/a-very-long-repository-name-that-does-not-fit", "", 26),
                                        ),
                                    ),
                                    ActivityGroup(
                                        ActivityKind.Repository,
                                        1,
                                        listOf(ActivityPlace("hana-k/tiles", "", count = null)),
                                    ),
                                    ActivityGroup(
                                        ActivityKind.Pull,
                                        23,
                                        listOf(
                                            ActivityPlace(
                                                "hana-k/wrap",
                                                "",
                                                21,
                                                listOf(
                                                    pull(42, "長い行を、単語の区切りで折り返す", PullState.Open),
                                                    pull(41, "全角の幅を 2 と数える。題名が長いときは、番号を押し出さない", PullState.Merged),
                                                    pull(40, "測り直す回数を減らす", PullState.Closed),
                                                ),
                                                restUrl = "",
                                            ),
                                            ActivityPlace(
                                                "nagi/web",
                                                "",
                                                2,
                                                listOf(pull(7, "余白をそろえる", PullState.Draft)),
                                            ),
                                        ),
                                    ),
                                ),
                                hidden = 120,
                            ),
                        november.key to
                            MonthActivity(
                                november,
                                listOf(
                                    ActivityGroup(
                                        ActivityKind.Review,
                                        4,
                                        listOf(ActivityPlace("nagi/web", "", 4)),
                                    ),
                                ),
                                hidden = 0,
                            ),
                    ),
                open = setOf("${december.key} Pull hana-k/wrap"),
            )
    }
}
