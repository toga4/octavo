package dev.clomie.octavo.feature.profile

/** 草のグラフの応答。[days] は日付と数で、2026 年 11 月 29 日 (日) から始まる週に並べる */
fun calendarResponse(vararg days: Pair<String, Int>): String {
    val weeks =
        days.toList().chunked(DAYS_IN_WEEK).joinToString { week ->
            val nodes =
                week.withIndex().joinToString { (weekday, day) ->
                    """{"date": "${day.first}", "weekday": $weekday, "contributionCount": ${day.second},
                    "contributionLevel": "${if (day.second == 0) "NONE" else "FOURTH_QUARTILE"}"}"""
                }
            """{"contributionDays": [$nodes]}"""
        }
    return """{"data": {"user": {"contributionsCollection": {"contributionYears": [2026, 2025],
        "contributionCalendar": {"totalContributions": ${days.sumOf { it.second }}, "weeks": [$weeks]}}}}}"""
}

/** 1 か月の活動の応答 */
fun monthResponse(
    commits: Int = 5,
    pulls: Int = 12,
) = """{"data": {"user": {"contributionsCollection": {
    "restrictedContributionsCount": 7, "totalCommitContributions": $commits, "totalPullRequestContributions": $pulls,
    "totalIssueContributions": 1, "totalPullRequestReviewContributions": 0,
    "commitContributionsByRepository": [{$REPOSITORY, "contributions": {"totalCount": $commits}}],
    "pullRequestContributionsByRepository": [{$REPOSITORY, "contributions": {"totalCount": $pulls, "nodes": [
      {"pullRequest": {"number": 42, "title": "長い行を折り返す", "url": "https://github.com/hana-k/wrap/pull/42",
      "pullState": "MERGED", "isDraft": false}}, null]}}],
    "issueContributionsByRepository": [{$REPOSITORY, "contributions": {"totalCount": 1, "nodes": [
      {"issue": {"number": 7, "title": "行の高さがずれる", "url": "https://github.com/hana-k/wrap/issues/7",
      "issueState": "CLOSED", "stateReason": "NOT_PLANNED"}}]}}],
    "pullRequestReviewContributionsByRepository": [],
    "repositoryContributions": {"totalCount": 1, "nodes": [{$REPOSITORY}]}}}}}"""

private const val REPOSITORY =
    """"repository": {"nameWithOwner": "hana-k/wrap", "url": "https://github.com/hana-k/wrap"}"""
private const val DAYS_IN_WEEK = 7
