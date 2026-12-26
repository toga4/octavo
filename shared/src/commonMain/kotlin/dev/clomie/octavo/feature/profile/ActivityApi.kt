package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 利用者の活動の記録。organization には無い */
class ActivityApi(
    private val gitHub: GitHubClient,
) {
    /** [year] の草のグラフ。null なら、今日までの 1 年。活動の多い人では、数秒かかる */
    suspend fun calendar(
        login: String,
        year: Int?,
    ): YearlyActivity {
        val node =
            gitHub
                .graphql<CalendarData>(CALENDAR_QUERY) {
                    put("login", login)
                    put("from", year?.let { "$it-01-01T00:00:00Z" })
                    put("to", year?.let { "$it-12-31T23:59:59Z" })
                }.complete()
                .user.contributionsCollection
        return YearlyActivity(node.contributionCalendar.toCalendar(), node.contributionYears)
    }

    /** 一部の organization の活動を読めないことがあるため、読めたものを見せる */
    suspend fun month(
        login: String,
        month: ActiveMonth,
    ): MonthActivity =
        gitHub
            .graphql<MonthData>(MONTH_QUERY) {
                put("login", login)
                put("from", "${month.first}T00:00:00Z")
                put("to", "${month.last}T23:59:59Z")
            }.readable
            .user.contributionsCollection
            .toActivity(login, month)

    private companion object {
        const val CALENDAR_QUERY = """
            query(${'$'}login: String!, ${'$'}from: DateTime, ${'$'}to: DateTime) {
              user(login: ${'$'}login) {
                contributionsCollection(from: ${'$'}from, to: ${'$'}to) {
                  contributionYears
                  contributionCalendar {
                    totalContributions
                    weeks { contributionDays { date weekday contributionCount contributionLevel } }
                  }
                }
              }
            }
        """
        const val MONTH_QUERY = """
            query(${'$'}login: String!, ${'$'}from: DateTime!, ${'$'}to: DateTime!) {
              user(login: ${'$'}login) {
                contributionsCollection(from: ${'$'}from, to: ${'$'}to) { ${ActivityNode.FIELDS} }
              }
            }
        """
    }
}

class YearlyActivity(
    val calendar: ContributionCalendar,
    /** 活動のあった年。新しいものから順に並ぶ */
    val years: List<Int>,
)

@Serializable
private class CalendarData(
    val user: CalendarUser,
)

@Serializable
private class CalendarUser(
    val contributionsCollection: CalendarCollection,
)

@Serializable
private class CalendarCollection(
    val contributionYears: List<Int>,
    val contributionCalendar: CalendarNode,
)

@Serializable
private class CalendarNode(
    private val totalContributions: Int,
    private val weeks: List<WeekNode>,
) {
    fun toCalendar() =
        ContributionCalendar(totalContributions, weeks.map { week -> week.contributionDays.map { it.toDay() } })
}

@Serializable
private class WeekNode(
    val contributionDays: List<DayNode>,
)

@Serializable
private class DayNode(
    private val date: String,
    private val weekday: Int,
    private val contributionCount: Int,
    private val contributionLevel: String,
) {
    fun toDay() = ContributionDay(date, weekday, contributionCount, Levels.indexOf(contributionLevel).coerceAtLeast(0))
}

/** GraphQL の `ContributionLevel`。活動の少ないものから順に並べる */
private val Levels = listOf("NONE", "FIRST_QUARTILE", "SECOND_QUARTILE", "THIRD_QUARTILE", "FOURTH_QUARTILE")

@Serializable
private class MonthData(
    val user: MonthUser,
)

@Serializable
private class MonthUser(
    val contributionsCollection: ActivityNode,
)
