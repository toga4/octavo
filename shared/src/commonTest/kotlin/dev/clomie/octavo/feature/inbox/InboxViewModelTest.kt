package dev.clomie.octavo.feature.inbox

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.RepositoryScope
import dev.clomie.octavo.core.reference.ReferenceApi
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.core.timeline.LatestApi
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModelTest : ViewModelTest() {
    /** GitHub に送った変更。読んだだけの要求は含まない */
    private val sent = mutableListOf<String>()
    private val swipes = savedFile(serializer<InboxSwipes>(), InboxSwipes())
    private var reads = 0
    private var isBroken = false
    private var now = Instant.parse("2026-12-26T03:00:00Z")
    private var threads =
        listOf(
            threadNode("1", reason = "review_requested"),
            threadNode("2", isUnread = false),
            threadNode("3", type = "Issue", url = "issues/3", repository = "hana-k/wrap"),
        )

    private var doneThreads = List(InboxApi.PAGE_SIZE + 1) { threadNode("done-${it + 1}", isUnread = false) }

    /** 完了にしたものは、選んだときに初めて読み、下まで送ると続きを読む。未読の印には数えない */
    @Test
    fun showsDone() =
        runTest {
            val viewModel = shown()
            viewModel.perform(InboxAction.Toggle("1"))

            viewModel.perform(InboxAction.Filter(InboxFilter(InboxBox.Done)))
            assertEquals(emptyList(), viewModel.ids())
            assertEquals(emptyList(), viewModel.selected())
            viewModel.perform(InboxAction.ReadMore)
            advanceUntilIdle()
            assertEquals(InboxApi.PAGE_SIZE, viewModel.ids().size)
            viewModel.perform(InboxAction.ReadMore)
            advanceUntilIdle()

            assertEquals(InboxApi.PAGE_SIZE + 1, viewModel.ids().size)
            assertNull(viewModel.state.value.done.nextPage)
            assertEquals(listOf("mention"), viewModel.state.value.reasons)
            assertEquals(true, viewModel.state.value.hasUnread)

            viewModel.perform(InboxAction.Filter(InboxFilter()))
            assertEquals(listOf("1", "2", "3"), viewModel.ids())
        }

    /** 完了にしてすぐに選んでも、取り消せる時間を待たずに送り、送った後に読み直す */
    @Test
    fun showsJustFinished() =
        runTest {
            doneThreads = emptyList()
            val viewModel = shown()
            viewModel.perform(InboxAction.Finish(setOf("2")))

            viewModel.perform(InboxAction.Filter(InboxFilter(InboxBox.Done)))
            viewModel.perform(InboxAction.ReadMore)
            advanceUntilIdle()

            assertEquals(listOf("DELETE /notifications/threads/2"), sent)
            assertEquals(listOf("2"), viewModel.ids())
        }

    /** 開いた通知は、GitHub の応答を待たずに既読にする。既読のものには送らない */
    @Test
    fun marksRead() =
        runTest {
            val viewModel = shown()
            assertEquals(true, viewModel.state.value.hasUnread)

            viewModel.perform(InboxAction.MarkRead(setOf("1")))
            viewModel.perform(InboxAction.MarkRead(setOf("2")))
            assertEquals(
                listOf(false, false, true),
                viewModel.state.value.items
                    .map { it.isUnread },
            )
            viewModel.perform(InboxAction.MarkRead(setOf("3")))
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.hasUnread)
            assertEquals(listOf("PATCH /notifications/threads/1", "PATCH /notifications/threads/3"), sent)
            assertNull(viewModel.state.value.progress.error)
        }

    /** 設定で選び直すと、開いたままの一覧でも、滑らせたときの操作が変わる */
    @Test
    fun followsChosenSwipes() =
        runTest {
            val viewModel = shown()

            swipes.update { it.copy(right = Triage.Unsubscribe) }

            viewModel.state.first { it.swipes == InboxSwipes(right = Triage.Unsubscribe) }
        }

    /** GitHub の API には完了を戻す方法が無いため、少しの間は送らずに待つ */
    @Test
    fun finishesAfterUndoTime() =
        runTest {
            val viewModel = shown()

            viewModel.perform(InboxAction.Finish(setOf("1")))
            assertEquals(listOf("2", "3"), viewModel.ids())
            advanceTimeBy(4.seconds)
            viewModel.perform(InboxAction.Finish(setOf("2")))
            advanceTimeBy(4.seconds)
            assertEquals(2, viewModel.state.value.leaving.size)
            assertEquals(emptyList(), sent)
            advanceUntilIdle()

            assertEquals(listOf("DELETE /notifications/threads/1", "DELETE /notifications/threads/2"), sent)
            assertEquals(listOf("3"), viewModel.ids())
            assertEquals(emptyList(), viewModel.state.value.leaving)
        }

    @Test
    fun undoesFinish() =
        runTest {
            val viewModel = shown()
            viewModel.perform(InboxAction.Finish(setOf("1")))
            viewModel.perform(InboxAction.Unsubscribe(setOf("3")))

            viewModel.perform(InboxAction.Undo)
            advanceUntilIdle()

            assertEquals(listOf("1", "2", "3"), viewModel.ids())
            assertEquals(emptyList(), sent)
        }

    /** 選んだものだけをまとめて片付け、まとめて戻せる。片付けると、選ぶ状態が終わる */
    @Test
    fun finishesSelected() =
        runTest {
            val viewModel = shown()
            viewModel.perform(InboxAction.Toggle("1"))
            viewModel.perform(InboxAction.Toggle("2"))
            viewModel.perform(InboxAction.Toggle("3"))
            viewModel.perform(InboxAction.Toggle("2"))
            assertEquals(listOf("1", "3"), viewModel.selected())

            viewModel.perform(InboxAction.Finish(setOf("1", "3")))
            assertEquals(listOf("2"), viewModel.ids())
            assertEquals(emptyList(), viewModel.selected())
            viewModel.perform(InboxAction.Undo)
            assertEquals(listOf("1", "2", "3"), viewModel.ids())

            viewModel.perform(InboxAction.Unsubscribe(setOf("1", "3")))
            advanceUntilIdle()
            assertEquals(
                listOf(
                    """PUT /notifications/threads/1/subscription {"ignored":true}""",
                    "DELETE /notifications/threads/1",
                    """PUT /notifications/threads/3/subscription {"ignored":true}""",
                    "DELETE /notifications/threads/3",
                ),
                sent,
            )
        }

    /** すべてを選ぶと、絞り込みで隠したものは含めない。既読のものには送らない */
    @Test
    fun marksAllShownRead() =
        runTest {
            val viewModel = shown()
            viewModel
                .perform(
                    InboxAction
                        .Filter(InboxFilter(repositories = RepositoryFilter(listOf(RepositoryScope("nagi", "web"))))),
                )
            viewModel.perform(InboxAction.SelectAll)
            assertEquals(listOf("1", "2"), viewModel.selected())

            viewModel.perform(InboxAction.MarkRead(setOf("1", "2")))
            advanceUntilIdle()

            assertEquals(listOf("PATCH /notifications/threads/1"), sent)
            assertEquals(emptyList(), viewModel.selected())
        }

    @Test
    fun clearsSelection() =
        runTest {
            val viewModel = shown()
            viewModel.perform(InboxAction.Toggle("1"))

            viewModel.perform(InboxAction.ClearSelection)

            assertEquals(emptyList(), viewModel.selected())
        }

    /** 選んだ後に、Web で完了にしたものは、読み直すと選んだ中からも外れる */
    @Test
    fun dropsFinishedElsewhere() =
        runTest {
            val viewModel = shown()
            viewModel.perform(InboxAction.SelectAll)
            threads = threads.drop(1)

            viewModel.refresh(byUser = true)
            advanceUntilIdle()

            assertEquals(listOf("2", "3"), viewModel.selected())
        }

    /** 画面を離れるときは、待たずに送る */
    @Test
    fun sendsWhenLeavingScreen() =
        runTest {
            val viewModel = shown()
            viewModel.perform(InboxAction.Unsubscribe(setOf("3")))

            viewModel.sendLeaving()
            runCurrent()

            assertEquals(
                listOf(
                    """PUT /notifications/threads/3/subscription {"ignored":true}""",
                    "DELETE /notifications/threads/3",
                ),
                sent,
            )
            assertEquals(listOf("1", "2"), viewModel.ids())
        }

    /** 送れなければ、理由を見せて、一覧に戻す */
    @Test
    fun returnsUnsentItem() =
        runTest {
            val viewModel = shown()
            isBroken = true

            viewModel.perform(InboxAction.Finish(setOf("1")))
            advanceUntilIdle()

            assertEquals(listOf("1", "2", "3"), viewModel.ids())
            assertNotNull(viewModel.state.value.progress.error)
        }

    /** GitHub が求める間隔より短ければ、利用者が頼んだときだけ読み直す */
    @Test
    fun keepsPollInterval() =
        runTest {
            val viewModel = shown()
            assertEquals(1, reads)

            now += 59.seconds
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(1, reads)
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(2, reads)

            now += 60.seconds
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(3, reads)
        }

    @Test
    fun filters() =
        runTest {
            val viewModel = shown()
            val state = viewModel.state.value
            assertEquals(listOf("review_requested", "mention"), state.reasons)
            assertEquals(
                listOf("hana-k" to listOf("wrap"), "nagi" to listOf("web")),
                state.owners.map { it.actor.name to it.repos },
            )

            fun shownBy(filter: InboxFilter): List<String> {
                viewModel.perform(InboxAction.Filter(filter))
                return viewModel.ids()
            }
            assertEquals(listOf("1", "3"), shownBy(InboxFilter(InboxBox.Unread)))
            assertEquals(listOf("2", "3"), shownBy(InboxFilter(reason = "mention")))
            assertEquals(2, viewModel.state.value.places.size)
            assertEquals(
                listOf("1", "2"),
                shownBy(InboxFilter(repositories = RepositoryFilter(listOf(RepositoryScope("nagi", "web"))))),
            )
        }

    /** 50 件ごとに続きを読み、多すぎれば途中でやめる */
    @Test
    fun readsPages() =
        runTest {
            threads = List(InboxApi.PAGE_SIZE + 1) { threadNode("${it + 1}") }
            assertEquals(51, shown().ids().size)
            assertEquals(2, reads)

            threads = List(InboxApi.PAGE_SIZE * InboxApi.MAX_PAGES + 1) { threadNode("${it + 1}") }
            val inbox = assertNotNull(shown().state.value.inbox)
            assertEquals(InboxApi.PAGE_SIZE * InboxApi.MAX_PAGES, inbox.items.size)
            assertEquals(true, inbox.isCut)
        }

    /** 種類ごとに、開く場所を決める。知らない種類では、リポジトリを開く */
    @Test
    fun findsPlaces() =
        runTest {
            threads =
                listOf(
                    threadNode("1"),
                    threadNode("2", "Issue", "issues/2"),
                    threadNode("3", "Commit", "commits/c0ffee"),
                    threadNode("4", "Release", "releases/4000"),
                    threadNode("5", "CheckSuite", url = null),
                    threadNode("6", "Discussion", url = null),
                    threadNode("7", "Discussion", "discussions/7"),
                    threadNode("8", "SomethingNew", url = null, reason = "something_new"),
                )

            val items = shown().state.value.items

            assertEquals(
                listOf("/pull/1", "/issues/2", "/commit/c0ffee", "/releases", "/actions", "/discussions") +
                    listOf("/discussions/7", ""),
                items.map { it.subject.url.removePrefix("https://github.com/nagi/web") },
            )
            assertEquals("something_new", reasonLabel(items.last().reason))
        }

    /** 見えた行の状態・最後に起きたこと・リリースのタグを読む */
    @Test
    fun readsDetails() =
        runTest {
            threads =
                listOf(
                    threadNode("42"),
                    threadNode("4", "Release", "releases/4000"),
                    threadNode("5", "CheckSuite", null),
                )
            val viewModel = shown()

            viewModel.perform(InboxAction.Show(listOf("42", "4", "5")))
            advanceUntilIdle()

            val details = viewModel.state.value.details
            assertEquals(setOf("42", "4"), details.keys)
            assertEquals("https://github.com/nagi/web/releases/tag/v1", details["4"]?.url)
            assertEquals(
                "直しました",
                viewModel.state.value.latest["42"]
                    ?.describe(),
            )
        }

    /** 通知が番号を持たない Discussion は、題名の同じものを探す */
    @Test
    fun findsDiscussionByTitle() =
        runTest {
            threads = listOf(threadNode("6", "Discussion", url = null), threadNode("7", "Discussion", "discussions/7"))
            val viewModel = shown()

            viewModel.perform(InboxAction.Show(listOf("6", "7")))
            advanceUntilIdle()

            val details = viewModel.state.value.details
            assertEquals(mapOf("6" to "https://github.com/nagi/web/discussions/12"), details.mapValues { it.value.url })
        }

    private fun InboxViewModel.ids() = state.value.items.map { it.id }

    private fun InboxViewModel.selected() = state.value.selectedItems.map { it.id }

    private suspend fun TestScope.shown(): InboxViewModel {
        reads = 0
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                when {
                    path == "/graphql" -> {
                        respond(
                            when {
                                "type: DISCUSSION" in body -> DISCUSSIONS
                                "timelineItems(" in body -> LATEST
                                else -> PULL
                            },
                        )
                    }

                    path.endsWith("/releases/4000") -> {
                        respond("""{"html_url": "https://github.com/nagi/web/releases/tag/v1"}""")
                    }

                    request.method == HttpMethod.Get -> {
                        respond(page(request.url.parameters))
                    }

                    isBroken -> {
                        status(HttpStatusCode.BadGateway, "Bad Gateway")
                    }

                    else -> {
                        sent += "${request.method.value} $path $body".trim()
                        if (request.method == HttpMethod.Delete) {
                            doneThreads += threads.filter { """"id": "${path.substringAfterLast('/')}"""" in it }
                        }
                        when (request.method) {
                            // 既に既読なら、GitHub は 304 を返す
                            HttpMethod.Patch -> respond("", HttpStatusCode.NotModified)

                            HttpMethod.Put -> respond("""{"ignored": true}""")

                            else -> respond("", HttpStatusCode.NoContent)
                        }
                    }
                }
            }
        val clock =
            object : Clock {
                override fun now() = now
            }
        val viewModel = InboxViewModel(InboxApi(gitHub, ReferenceApi(gitHub), LatestApi(gitHub)), swipes, clock)
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private fun page(parameters: Parameters): String {
        assertEquals("true", parameters["all"])
        val isDone = parameters["is_done"] == "true"
        if (!isDone) reads++
        val page = parameters["page"]!!.toInt()
        val size = parameters["per_page"]!!.toInt()
        val threads = if (isDone) doneThreads else threads
        return threads.drop((page - 1) * size).take(size).joinToString(prefix = "[", postfix = "]")
    }

    private companion object {
        const val PULL = """{"data": {"repository0": {"item42": {"id": "a", "title": "折り返す",
            "pullState": "MERGED", "isDraft": false}}}}"""
        const val DISCUSSIONS =
            """{"data": {"search": {"nodes": [
                {"title": "Discussion 60", "url": "https://github.com/nagi/web/discussions/60"},
                {"title": "Discussion 6", "url": "https://github.com/nagi/web/discussions/12"}]}}}"""

        val LATEST =
            """{"data": {"repository0": {"item42": {"timelineItems": ${nodes(
                """{"__typename": "IssueComment", "id": "c", "createdAt": "2026-12-26T00:00:00Z", "text": "直しました"}""",
            )}}}}}"""
    }
}
