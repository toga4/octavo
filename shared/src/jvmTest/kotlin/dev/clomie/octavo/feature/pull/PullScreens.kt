package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class PullScreens {
    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val author = Actor("toga4", avatarUrl = null, isPerson = true)
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val bot = Actor("review-bot", avatarUrl = null, isPerson = false)

    private val draft =
        Pull(
            id = "1",
            ref = PullRequestRef("toga4", "octavo", 42),
            title = "長い行の見せ方を選べるようにする",
            body = BODY,
            reactions = REACTIONS,
            state = PullState.Draft,
            author = author,
            createdAt = now - 3.hours,
            head = "line-display",
            base = "main",
            additions = 866,
            deletions = 88,
            changedFiles = 24,
            checks = CheckSummary(listOf("lint", "test"), running = 2, passed = 9, isBlocking = true),
            reviewers = emptyList(),
            isReviewSatisfied = false,
            unresolvedThreads = PartialCount(2),
            commits = 3,
            labels = LABELS,
            canUpdate = true,
            isMine = true,
            headCommit = "head",
        )

    @Test
    fun draft() = render("pull-draft", draft)

    @Test
    fun open() =
        render(
            "pull-open",
            draft.copy(
                state = PullState.Open,
                head = "a-very-long-branch-name-that-does-not-fit-in-the-line",
                base = "another-long-branch-name-of-the-stack",
                additions = 12866,
                deletions = 7088,
                checks = CheckSummary(emptyList(), running = 0, passed = 13),
                reviewers =
                    listOf(
                        Reviewer(hana, Reviewer.State.Approved),
                        Reviewer(bot, Reviewer.State.Pending),
                        Reviewer(hana.copy(name = "a-reviewer-with-a-long-name"), Reviewer.State.ChangesRequested),
                    ),
                isReviewSatisfied = true,
                unresolvedThreads = PartialCount(0),
            ),
            darkTheme = false,
        )

    @Test
    fun closed() =
        render(
            "pull-closed",
            draft.copy(
                state = PullState.Closed,
                checks =
                    CheckSummary(
                        listOf("a check name that is long", "screenshot of all screens", "coverage", "x", "y"),
                        running = 12,
                        passed = 78,
                    ),
            ),
        )

    /** ほかの人の PR。状態を変えるボタンはアイコンだけにして、レビューのボタンを並べる */
    @Test
    fun others() = render("pull-others", draft.copy(author = hana, isMine = false))

    @Test
    fun othersWithNotes() =
        render(
            "pull-others-notes",
            draft.copy(state = PullState.Open, author = hana, isMine = false),
            darkTheme = false,
            noteCount = 2,
        )

    @Test
    fun merged() = render("pull-merged", draft.copy(state = PullState.Merged))

    private fun render(
        name: String,
        pull: Pull,
        darkTheme: Boolean = true,
        noteCount: Int = 0,
    ) = renderScreen(name, darkTheme) {
        PullScreen(
            state = PullUiState(pull.ref, pull, noteCount),
            onRefresh = {},
            onPerform = {},
            onBack = {},
            onOpenDiff = {},
            onOpenReview = {},
            onOpenTalk = {},
            onOpenChecks = {},
            onOpenInBrowser = {},
            onCopy = {},
            bodyActions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
            now = now,
        )
    }

    private companion object {
        /** 色の違うラベル。明るい色・暗い色・中間の色・ごく明るい色・ごく暗い色・読めない色 */
        val LABELS =
            listOf(
                "bug" to "d73a4a",
                "documentation" to "0075ca",
                "good first issue" to "7057ff",
                "enhancement" to "a2eeef",
                "差分" to "fbca04",
                "wontfix" to "ffffff",
                "darkest" to "000000",
                "色が読めない" to "red",
            ).map { (name, color) -> PullLabel(name, LabelColor.parse(color)) }

        val REACTIONS =
            Reactions(
                "1",
                listOf(
                    Reaction(ReactionKind.ThumbsUp, 2, isMine = false),
                    Reaction(ReactionKind.Hooray, 2, isMine = true),
                ),
                canReact = true,
            )

        /** GitHub の `bodyHTML` と同じ形の本文 */
        val BODY =
            readMarkdown(
                """
                <h2>背景</h2>
                <p>スマートフォンの縦画面では、長い行が画面に収まらない。<strong>折り返し</strong>と横送りを切り替えられるようにし、<code>LineDisplay</code> で既定を選ぶ。</p>
                <ul>
                <li>折り返した続きの行は、元の字下げより深くする。画面の幅に収まらない項目は、行頭をそろえて折り返す
                <ul><li>横送りでは、行番号を左端に残す</li></ul></li>
                <li class="task-list-item"><input type="checkbox" checked=""> 確かめた項目</li>
                <li class="task-list-item"><input type="checkbox"> まだの項目</li>
                </ul>
                <table><thead><tr><th>表示</th><th>既定</th></tr></thead><tbody><tr><td>折り返し</td><td>はい</td></tr></tbody></table>
                <blockquote><p>引用した文</p></blockquote>
                <div class="highlight highlight-source-kotlin"><pre><span class="pl-k">val</span> hanging = line.indent + 2</pre></div>
                <p><a href="https://example.com/spec">仕様</a> を参照。</p>
                """,
            )
    }
}
