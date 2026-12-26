package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineSamples
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class PullScreens {
    private val now = Instant.parse("2026-01-10T00:00:00Z")
    private val author = Actor("toga4", avatarUrl = null, isPerson = true)
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val bot = Actor("review-bot", avatarUrl = null, isPerson = false)

    private val ren = Actor("ren-m", avatarUrl = null, isPerson = true)
    private val candidates =
        Choices(
            listOf(
                Candidate(hana, "花"),
                Candidate(Actor("aoi-s", avatarUrl = null, isPerson = true), "葵"),
                Candidate(Actor("a-candidate-with-a-very-long-name", avatarUrl = null, isPerson = true), "とても長い名前の人"),
                Candidate(bot),
                Candidate(Actor("nagi/design", avatarUrl = null, isPerson = false), "Design"),
            ),
            isSearching = false,
        )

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
            canSetLabels = true,
            canSetReviewers = true,
            isMine = true,
            headCommit = "head",
        )

    @Test
    fun draft() = render("pull-draft", draft)

    /** 値が無くても、何の行かが分かるようにする */
    @Test
    fun withoutPeople() =
        render(
            "pull-without-people",
            draft.copy(
                checks = CheckSummary(emptyList(), running = 0, passed = 5),
                reviewers = emptyList(),
                unresolvedThreads = PartialCount(0),
                labels = emptyList(),
            ),
        )

    /** 題名と本文を直す画面 */
    @Test
    fun editing() =
        render(
            "pull-editing",
            draft,
            opened = OpenedSource(draft.editableBody!!, SourceText(draft.title, SOURCE)),
        )

    /** 本文の下に続く会話。会話の数を押して、見出しまで送る */
    @Test
    fun talks() = render("pull-talks", draft, interact = { press(TALKS_X, TALKS_Y) })

    @Test
    fun talksLight() = render("pull-talks-light", draft, darkTheme = false, interact = { press(TALKS_X, TALKS_Y) })

    /** 出来事の間に会話を挟む。会話の見出しまで送ってから、タブを切り替える */
    @Test
    fun timeline() = renderTimeline("pull-timeline")

    @Test
    fun timelineLight() = renderTimeline("pull-timeline-light", darkTheme = false)

    private fun renderTimeline(
        name: String,
        darkTheme: Boolean = true,
    ) = render(
        name,
        draft,
        darkTheme,
        timeline = TimelineUiState(TimelineSamples.inPull),
        interact = {
            press(TALKS_X, TALKS_Y)
            press(ALL_X, ALL_Y)
        },
    )

    /** 自分のコメントを直す入力欄 */
    @Test
    fun editingComment() {
        val mine = TalkSamples.talks.flatMap { it.posts }.first { it.isMine }
        val text = SourceText(title = null, "行番号の列で分かるようにします。\n\n- 追加は `+`\n- 削除は `−`")
        render(
            "pull-talks-editing",
            draft,
            opened = OpenedSource(mine.editableBody!!, text),
        )
    }

    @Test
    fun reactionMenu() =
        render(
            "pull-talks-reaction-menu",
            draft,
            interact = {
                press(TALKS_X, TALKS_Y)
                press(REACTION_X, REACTION_Y)
            },
        )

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
                        Reviewer(bot, lastReview = null),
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

    /** マージできる PR。以降の画面は、この PR から状態を変えて作る */
    private val green =
        draft.copy(
            state = PullState.Open,
            checks = CheckSummary(emptyList(), running = 0, passed = 13),
            reviewers = listOf(Reviewer(hana, Reviewer.State.Approved)),
            isReviewSatisfied = true,
            unresolvedThreads = PartialCount(0),
            merge = MergeStatus(emptyList(), canBypass = false, MergeMethod.Merge),
        )

    private val waiting =
        green.copy(
            reviewers = listOf(Reviewer(hana, lastReview = null)),
            isReviewSatisfied = false,
            unresolvedThreads = PartialCount(2),
            merge =
                MergeStatus(
                    listOf(MergeBlocker.Approvals(0, 1), MergeBlocker.Conversations(PartialCount(2))),
                    canBypass = true,
                    MergeMethod.Merge,
                ),
        )

    private val explaining = Merging(Merging.Step.Explaining)

    @Test
    fun mergeable() = render("pull-merge-green", green)

    @Test
    fun mergeableWithFailure() =
        render(
            "pull-merge-partial",
            green.copy(checks = CheckSummary(listOf("screenshot"), running = 0, passed = 12)),
            darkTheme = false,
        )

    @Test
    fun locked() = render("pull-merge-locked", waiting, merging = explaining)

    @Test
    fun unlocked() = render("pull-merge-unlocked", waiting, merging = Merging(isUnlocked = true))

    @Test
    fun confirming() = render("pull-merge-confirm", green, merging = Merging(Merging.Step.Confirming))

    @Test
    fun confirmingBypass() =
        render(
            "pull-merge-confirm-bypass",
            waiting.copy(
                base = "another-long-branch-name-of-the-stack",
                merge = waiting.merge?.copy(method = MergeMethod.Squash),
            ),
            darkTheme = false,
            merging = Merging(Merging.Step.Confirming, isUnlocked = true),
        )

    @Test
    fun blocked() =
        render(
            "pull-merge-why",
            green.copy(
                checks = CheckSummary(listOf("lint", "test"), running = 2, passed = 9, isBlocking = true),
                isReviewSatisfied = false,
                merge = blockedBy(MergeBlocker.FailedChecks(listOf("lint", "test")), MergeBlocker.Approvals(0, 1)),
            ),
            merging = explaining,
        )

    @Test
    fun frozen() =
        render(
            "pull-merge-freeze",
            green.copy(isBaseFrozen = true, merge = blockedBy(MergeBlocker.FrozenBase(listOf("release freeze")))),
            merging = explaining,
        )

    /** 理由の種類をすべて並べ、長い名前を折り返す */
    @Test
    fun everyReason() =
        render(
            "pull-merge-every-reason",
            green.copy(
                merge =
                    blockedBy(
                        MergeBlocker.Checking,
                        MergeBlocker.Queued,
                        MergeBlocker.Conflict,
                        MergeBlocker.WaitingChecks(listOf("build (ubuntu-latest)", "build (macos-latest)", "coverage")),
                        MergeBlocker.ChangesRequested,
                        MergeBlocker.Approvals(1, 1),
                        MergeBlocker.Behind,
                        MergeBlocker.OtherRules(listOf("signed commits", "code scanning")),
                        MergeBlocker.Unexplained,
                    ),
            ),
            darkTheme = false,
            merging = explaining,
        )

    @Test
    fun othersMerge() =
        render(
            "pull-merge-others",
            waiting.copy(author = hana, isMine = false, merge = blockedBy(MergeBlocker.Approvals(0, 1))),
            merging = explaining,
        )

    private val reservable =
        green.copy(
            reviewers = listOf(Reviewer(hana, Reviewer.State.Approved), Reviewer(ren, lastReview = null)),
            isReviewSatisfied = false,
            merge =
                blockedBy(MergeBlocker.Approvals(1, 1))
                    .copy(methods = MergeMethod.entries, autoMerge = AutoMerge(isOn = false)),
        )

    private fun Pull.reserve(method: MergeMethod) = copy(merge = merge?.copy(autoMerge = AutoMerge(true, true, method)))

    @Test
    fun reservableMerge() = render("pull-merge-auto", reservable, merging = explaining)

    @Test
    fun reservedMerge() = render("pull-merge-auto-on", reservable.reserve(MergeMethod.Merge))

    @Test
    fun cancellableMerge() =
        render(
            "pull-merge-auto-off",
            reservable.reserve(MergeMethod.Squash),
            darkTheme = false,
            merging = explaining,
        )

    /** ほかの人の PR の、鍵の付いたボタンの予約 */
    @Test
    fun othersReservedMerge() =
        render(
            "pull-merge-auto-others",
            waiting.copy(author = hana, isMine = false).reserve(MergeMethod.Merge),
            merging = explaining,
        )

    @Test
    fun choosingMethod() =
        render(
            "pull-merge-methods",
            green.copy(merge = green.merge?.copy(methods = MergeMethod.entries)),
            merging = Merging(Merging.Step.Confirming, chosenMethod = MergeMethod.Squash),
            interact = { press(METHODS_X, METHODS_Y) },
        )

    private fun blockedBy(vararg blockers: MergeBlocker) =
        MergeStatus(blockers.toList(), canBypass = false, MergeMethod.Merge)

    @Test
    fun merged() =
        render("pull-merged", draft.copy(state = PullState.Merged, labels = emptyList(), canSetReviewers = false))

    @Test
    fun pickingReviewers() =
        render(
            "pull-pick-reviewers",
            green.copy(reviewers = listOf(Reviewer(hana, Reviewer.State.Approved), Reviewer(ren, lastReview = null))),
            interact = { press(REVIEWERS_X, REVIEWERS_Y) },
        )

    @Test
    fun pickingLabels() = render("pull-pick-labels", green, darkTheme = false, interact = { press(LABELS_X, LABELS_Y) })

    private fun render(
        name: String,
        pull: Pull,
        darkTheme: Boolean = true,
        noteCount: Int = 0,
        merging: Merging = Merging(),
        opened: OpenedSource? = null,
        timeline: TimelineUiState = TimelineUiState(emptyList()),
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        PullScreen(
            state =
                PullUiState(
                    pull.ref,
                    pull,
                    noteCount,
                    merging,
                    candidates,
                    Choices(LABELS, isSearching = false),
                ),
            talks = TalkUiState(pull.ref, TalkSamples.talks, opened = opened),
            timeline = timeline,
            timelineActions = TimelineActions(onRetry = {}, onArrange = {}, onOpenItem = {}, onOpenCode = {}),
            onRefresh = {},
            onPerform = {},
            onPerformTalk = {},
            onBack = {},
            onOpenRepository = {},
            onOpenDiff = {},
            onOpenReview = {},
            onOpenChecks = {},
            onOpenCommits = {},
            onOpenInBrowser = {},
            onShare = {},
            onCopy = {},
            actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
            now = now,
        )
    }

    private companion object {
        /** レビュアーとラベルを選ぶボタンの位置 */
        const val REVIEWERS_X = 210f
        const val REVIEWERS_Y = 191f
        const val LABELS_X = 390f

        /** 未解決の会話の数と、初めの会話の、リアクションのボタンの位置 */
        const val TALKS_X = 350f
        const val TALKS_Y = 188f
        const val REACTION_X = 48f

        /** 会話の見出しまで送った後の、「すべて」のタブの位置 */
        const val ALL_X = 30f
        const val ALL_Y = 90f
        const val REACTION_Y = 178f
        const val LABELS_Y = 240f

        /** マージの方法を選ぶボタンの位置 */
        const val METHODS_X = 380f
        const val METHODS_Y = 880f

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
            ).map { (name, color) -> Label(name, name, LabelColor.parse(color)) }

        val REACTIONS =
            Reactions(
                "1",
                listOf(
                    Reaction(ReactionKind.ThumbsUp, 2, isMine = false),
                    Reaction(ReactionKind.Hooray, 2, isMine = true),
                ),
                canReact = true,
            )

        /** 書き換える前の本文 */
        const val SOURCE =
            "スマートフォンの縦画面では、長い行が画面に収まらない。\n" +
                "**折り返し**と横送りを切り替えられるようにし、`LineDisplay` で既定を選ぶ。\n\n" +
                "- 折り返した続きの行は、元の字下げより深くする\n- [x] 確かめた項目\n- [ ] まだの項目"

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
