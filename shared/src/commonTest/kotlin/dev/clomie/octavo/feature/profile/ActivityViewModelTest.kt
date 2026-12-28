package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModelTest : ViewModelTest() {
    private val asked = mutableListOf<String>()
    private var calendar = calendarResponse("2026-11-29" to 0, "2026-11-30" to 3, "2026-12-01" to 0, "2026-12-02" to 20)
    private var isBroken = false

    /** 活動の無い月は、GitHub に問い合わせず、並べない */
    @Test
    fun readsActiveMonthsInOrder() =
        runTest {
            calendar =
                calendarResponse(
                    "2026-10-31" to 1,
                    "2026-11-01" to 0,
                    "2026-11-02" to 0,
                    "2026-12-01" to 2,
                )
            val viewModel = shown()
            assertEquals(
                emptyList(),
                viewModel.state.value.list
                    ?.items,
            )

            repeat(2) {
                viewModel.perform(ActivityAction.ReadMore)
                advanceUntilIdle()
            }

            val list = assertNotNull(viewModel.state.value.list)
            assertEquals(listOf("December 2026", "October 2026"), list.items.map { it.month.label })
            assertNull(list.nextPage)
        }

    /** 初めの月は、グラフが途中から始まるため、見えている日だけを数える */
    @Test
    fun asksForShownDays() =
        runTest {
            val viewModel = shown()

            viewModel.perform(ActivityAction.ReadMore)
            advanceUntilIdle()

            val month = asked.last()
            assertEquals(true, "2026-12-01T00:00:00Z" in month && "2026-12-02T23:59:59Z" in month)
        }

    @Test
    fun groupsActivity() =
        runTest {
            val viewModel = shown()
            viewModel.perform(ActivityAction.ReadMore)
            advanceUntilIdle()

            val month =
                viewModel.state.value.list!!
                    .items
                    .single()
            assertEquals(
                listOf(ActivityKind.Commit, ActivityKind.Repository, ActivityKind.Pull, ActivityKind.Issue),
                month.groups.map { it.kind },
            )
            assertEquals(7, month.hidden)
            val pulls = month.groups[2].places.single()
            assertEquals(listOf(42), pulls.items.map { it.number })
            assertEquals(11, pulls.rest)
            assertEquals(
                "https://github.com/search?type=pullrequests" +
                    "&q=repo%3Ahana-k%2Fwrap%20author%3Ahana-k%20created%3A2026-12-01..2026-12-02",
                pulls.restUrl,
            )
        }

    /** 読み直して数が増えた月は、見せたまま新しい内容に替える */
    @Test
    fun rereadsChangedMonth() =
        runTest {
            val viewModel = shown()
            viewModel.perform(ActivityAction.ReadMore)
            advanceUntilIdle()
            asked.clear()

            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(1, asked.size)

            calendar = calendarResponse("2026-12-01" to 0, "2026-12-02" to 21)
            viewModel.refresh()
            advanceUntilIdle()
            assertEquals(3, asked.size)
        }

    @Test
    fun selectsYear() =
        runTest {
            val viewModel = shown()
            val day =
                viewModel.state.value.calendar!!
                    .weeks
                    .first()
                    .first()
            viewModel.perform(ActivityAction.SelectDay(day))
            assertEquals(day, viewModel.state.value.day)

            viewModel.perform(ActivityAction.SelectYear(2025))
            assertNull(viewModel.state.value.calendar)
            assertNull(viewModel.state.value.day)
            advanceUntilIdle()

            assertEquals(true, "2025-01-01T00:00:00Z" in asked.last() && "2025-12-31T23:59:59Z" in asked.last())
            assertEquals(listOf(2026, 2025), viewModel.state.value.years)
        }

    /** 選ぶメニューは、見せている年が並んでいないと描けない */
    @Test
    fun keepsShownYearAmongChoices() =
        runTest {
            val viewModel = shown()
            viewModel.perform(ActivityAction.SelectYear(2024))
            advanceUntilIdle()

            assertEquals(listOf(2026, 2025, 2024), viewModel.state.value.years)
        }

    /** 続きを読めなければ、理由を見せ、もう一度読める */
    @Test
    fun retriesMonth() =
        runTest {
            val viewModel = shown()
            isBroken = true
            viewModel.perform(ActivityAction.ReadMore)
            advanceUntilIdle()
            assertNotNull(
                viewModel.state.value.list
                    ?.moreError,
            )

            isBroken = false
            viewModel.perform(ActivityAction.ReadMore)
            advanceUntilIdle()

            assertNull(
                viewModel.state.value.list
                    ?.moreError,
            )
            assertEquals(
                1,
                viewModel.state.value.list
                    ?.items
                    ?.size,
            )
        }

    private suspend fun TestScope.shown(): ActivityViewModel {
        val (gitHub, _) =
            fakeRestGitHub { _, body ->
                asked += body
                when {
                    "contributionCalendar" in body -> respond(calendar)
                    isBroken -> status(HttpStatusCode.BadGateway, "Bad Gateway")
                    else -> respond(monthResponse())
                }
            }
        val viewModel = ActivityViewModel("hana-k", ActivityApi(gitHub))
        viewModel.refresh()
        advanceUntilIdle()
        return viewModel
    }
}
