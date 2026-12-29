package dev.clomie.octavo.feature.review

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class ReviewScreens {
    private val ref = PullRequestRef("toga4", "octavo", 42)
    private val state =
        ReviewUiState(
            ref = ref,
            commit = "head",
            target = ReviewTarget(ref, "pull-1", "head", Actor("hana-k", avatarUrl = null, isPerson = true)),
            notes =
                listOf(
                    note(
                        1,
                        "app/src/session/PurgeSessions.kt",
                        48,
                        listOf("val rows = repository.listExpired(now)", "if (rows.isEmpty()) return"),
                        "1 回で消す件数に上限を付けませんか? 初回だけ大量に消えそうです。",
                    ),
                    note(2, "app/schedule.yaml", 12, listOf("cron: \"0 6 * * *\""), "朝 6 時は集計と重なるので、ずらせますか?"),
                ),
        )

    @Test
    fun comment() = render("review-comment", state)

    @Test
    fun approveWithoutNotes() = render("review-approve", state.copy(verdict = Verdict.Approve, notes = emptyList()))

    @Test
    fun requestChanges() =
        render("review-request-changes", state.copy(verdict = Verdict.RequestChanges), darkTheme = false)

    @Test
    fun empty() = render("review-empty", state.copy(notes = emptyList()))

    /** Web で書き始めたレビュー。アプリで書いたコメントの下に並べる */
    @Test
    fun pending() = render("review-pending", state.copy(notes = state.notes.take(1), target = target(pending)))

    /** 自分の PR では、結論を選べない */
    @Test
    fun pendingOnOwnPull() =
        render(
            "review-pending-own",
            state.copy(target = target(pending.copy(text = "")).copy(isMine = true)),
            darkTheme = false,
        )

    @Test
    fun discarding() =
        renderScreen("review-discard", interact = { tap("Discard review") }) {
            ReviewScreen(state.copy(notes = emptyList(), target = target(pending)), {}, {})
        }

    @Test
    fun outdated() =
        render(
            "review-outdated",
            state.copy(progress = Progress(error = "This pull request was updated. Reopen the diff, then submit")),
        )

    /** 文を書いている間は、キーボードのすぐ上に書式のボタンと送信を置く */
    @Test
    fun writing() =
        renderScreen("review-writing", interact = {
            press(FIELD_X, FIELD_Y)
        }) { ReviewScreen(state, {}, {}) }

    private val pending =
        PendingReview(
            "review-1",
            "全体の方針には賛成です。消す件数だけ、もう少し話したいです。",
            listOf(
                PendingComment("1", "PurgeSessions.kt:61–63", "ここで失敗すると、残りのセッションが次の日まで残りませんか?"),
                PendingComment("2", "schedule.yaml", "この設定を使う環境を、コメントに書いておきたいです。"),
            ),
        )

    private fun target(pending: PendingReview) = checkNotNull(state.target).copy(pending = pending)

    private fun render(
        name: String,
        state: ReviewUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) { ReviewScreen(state, onPerform = {}, onClose = {}) }

    private fun note(
        id: Int,
        path: String,
        start: Int,
        code: List<String>,
        text: String,
    ) = Note(id, ref, path, DiffSide.After, start, start + code.size - 1, code, text)

    private companion object {
        const val FIELD_X = 100f
        const val FIELD_Y = 125f
    }
}
