package dev.clomie.octavo.feature.inbox

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.HomeActions
import dev.clomie.octavo.core.design.SectionBar
import dev.clomie.octavo.core.design.SectionItem
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.RepositoryScope
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.ActivityKind
import dev.clomie.octavo.core.timeline.Change
import dev.clomie.octavo.core.timeline.LatestEvent
import dev.clomie.octavo.renderScreen
import kotlin.math.sign
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class InboxScreens {
    @Test
    fun loaded() = render("inbox", state)

    @Test
    fun light() = render("inbox-light", state, darkTheme = false)

    /** 完了にしたすぐ後。下のボタンで戻せる */
    @Test
    fun undoable() = render("inbox-undo", state.copy(leaving = listOf(Leaving("1"), Leaving("2"))))

    @Test
    fun filtered() = render("inbox-filtered", state.copy(filter = filtered))

    /** リポジトリを選ぶメニュー。PR と Issue の一覧と同じ場所から開く */
    @Test
    fun choosingRepositories() =
        render("inbox-repositories", state.copy(filter = filtered)) { tap("Filter by organization and repository") }

    /** 完了にした通知。続きがあれば、下で読む */
    @Test
    fun done() =
        render(
            "inbox-done",
            state.copy(
                done = PagedList(state.inbox!!.items.map { it.copy(isUnread = false) }, nextPage = 2),
                filter = InboxFilter(InboxBox.Done),
            ),
        )

    @Test
    fun choosingBox() =
        render("inbox-boxes", state) {
            tap("Inbox")
            advance(400)
        }

    @Test
    fun empty() = render("inbox-empty", InboxUiState(Inbox(emptyList())))

    @Test
    fun failed() = render("inbox-failed", InboxUiState(progress = Progress(error = "通信に失敗した")))

    /** まとめて片付けるために選んでいる */
    @Test
    fun selecting() = render("inbox-select", state.copy(selected = setOf("1", "3")))

    @Test
    fun selectingLight() = render("inbox-select-light", state.copy(selected = setOf("1", "3")), darkTheme = false)

    /** 既読のものだけを選ぶと、既読のボタンは押せない */
    @Test
    fun selectingRead() = render("inbox-select-read", state.copy(selected = setOf("3")))

    /** 右へ滑らせている途中。色が付いてから離すと、既読にする */
    @Test
    fun swipingToRight() = swipe("inbox-swipe-read", by = 130f)

    @Test
    fun swipingToLeft() = swipe("inbox-swipe-finish", by = -130f)

    /** 設定で、右へ滑らせたときの操作を購読解除に変えた */
    @Test
    fun swipingToUnsubscribe() = swipe("inbox-swipe-unsubscribe", by = 130f, InboxSwipes(right = Triage.Unsubscribe))

    /** まだ短いため、離しても何も起きない */
    @Test
    fun swipingShort() = swipe("inbox-swipe-short", by = 70f)

    private fun swipe(
        name: String,
        by: Float,
        swipes: InboxSwipes = InboxSwipes(),
    ) = render(name, state.copy(swipes = swipes)) {
        down(x = 200f, y = 80f)
        // 初めの少しの動きは、横に滑らせているかを見分けるために使う
        repeat(10) { move(x = 200f + (by + sign(by) * SLOP) * (it + 1) / 10, y = 80f) }
        advance(300)
    }

    /** デザインと見比べられるように、下のタブも付けて描く */
    private fun render(
        name: String,
        state: InboxUiState,
        darkTheme: Boolean = true,
        onPerform: (InboxAction) -> Unit = {},
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        Column {
            InboxScreen(
                state,
                onPerform,
                onRefresh = {},
                home = HomeActions(onSearch = {}, onOpenSettings = {}),
                Modifier.weight(1f),
                NOW,
            )
            SectionBar(
                listOf(
                    SectionItem(0, "Notifications", Glyph.Inbox, hasNews = state.hasUnread),
                    SectionItem(1, "Pull requests", Glyph.Open),
                    SectionItem(2, "Issues", Glyph.Issue),
                    SectionItem(3, "Repositories", Glyph.Repository),
                    SectionItem(4, "Profile", Glyph.Person),
                ),
                selected = 0,
                onSelect = {},
            )
        }
    }

    private companion object {
        const val SLOP = 18f
        val NOW = Instant.parse("2026-12-26T03:00:00Z")

        fun item(
            id: Int,
            kind: SubjectKind,
            title: String,
            reason: String,
            age: Duration,
            isUnread: Boolean = false,
            repository: RepositoryRef = RepositoryRef("nagi", "web"),
        ) = InboxItem(
            "$id",
            InboxSubject(repository, kind, title, id.toLong(), ""),
            Actor(repository.owner, avatarUrl = null, isPerson = repository.owner == "hana-k"),
            reason,
            isUnread,
            NOW - age,
        )

        val filtered =
            InboxFilter(
                InboxBox.Unread,
                reason = "review_requested",
                RepositoryFilter(listOf(RepositoryScope("nagi", "web"))),
            )

        val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
        val ren = Actor("ren-m", avatarUrl = null, isPerson = true)

        fun pull(state: PullState) = SubjectDetail({ StateLook(state.name, state.glyph, state.color(it)) })

        val state =
            InboxUiState(
                Inbox(
                    listOf(
                        item(1, SubjectKind.Pull, "余白をそろえる", "review_requested", 4.minutes, isUnread = true),
                        item(
                            2,
                            SubjectKind.Pull,
                            "長い行を、単語の区切りで折り返す。題名が 1 行に収まらないときは、続きを次の行に見せる",
                            "mention",
                            40.minutes,
                            isUnread = true,
                            RepositoryRef("hana-k", "wrap"),
                        ),
                        item(3, SubjectKind.Issue, "行の高さがずれる", "assign", 2.hours),
                        item(4, SubjectKind.Release, "v2.41.0", "subscribed", 5.hours),
                        item(
                            5,
                            SubjectKind.Actions,
                            "CI workflow run failed for main branch",
                            "ci_activity",
                            1.days,
                            isUnread = true,
                            RepositoryRef("nagi", "a-very-long-repository-name-that-does-not-fit-in-the-row"),
                        ),
                        item(6, SubjectKind.Pull, "測り直す回数を減らす", "author", 3.days),
                        item(7, SubjectKind.Pull, "文字の幅を覚えておく", "subscribed", 4.days),
                    ),
                ),
                details =
                    mapOf(
                        "1" to pull(PullState.Open),
                        "2" to pull(PullState.Draft),
                        "3" to SubjectDetail(IssueStatus.of("CLOSED", "COMPLETED")::look),
                        "6" to pull(PullState.Merged),
                        "7" to pull(PullState.Open),
                    ),
                latest =
                    mapOf(
                        "1" to
                            LatestEvent(ren, Change(ActivityKind.ReviewRequested, people = listOf(hana)), text = null),
                        "2" to
                            LatestEvent(hana, null, "区切りの無い長い単語は、途中で折り返しますか? 画面の幅を超えると、右端が見えなくなります。"),
                        "3" to LatestEvent(ren, Change(ActivityKind.Completed), text = null),
                        "6" to LatestEvent(ren, Change(ActivityKind.Approved), "良さそうです"),
                        "7" to LatestEvent(ren, Change(ActivityKind.Commit, value = "幅が変わったときだけ測り直す"), text = null),
                    ),
            )
    }
}
