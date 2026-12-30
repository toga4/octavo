package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.artifact.sampleArtifacts
import dev.clomie.octavo.core.attribute.AttributeChoices
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.post.OpenedSource
import dev.clomie.octavo.core.project.sampleProjects
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.talk.Talk
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.talk.TalkUiState
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.timeline.TimelineActions
import dev.clomie.octavo.core.timeline.TimelineSamples
import dev.clomie.octavo.core.timeline.TimelineUiState
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Instant

class PullScreens {
    private val now = Instant.parse("2026-01-10T00:00:00Z")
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

    private val draft = PullSamples.draft

    @Test
    fun draft() = render("pull-draft", draft)

    @Test
    fun projects() = render("pull-projects", draft.copy(projects = sampleProjects))

    /** 今の先頭のコミット・前のコミット・コミットに結び付けずに添えたもの */
    @Test
    fun artifacts() {
        val (document, link, page) = sampleArtifacts(draft.ref)
        val artifacts = listOf(document.copy(commit = draft.headCommit), page.copy(commit = "old"), link)
        render("pull-artifacts", draft.copy(artifacts = artifacts), darkTheme = false)
    }

    /** 本文の中を探している間は、下のボタンを隠す */
    @Test
    fun more() = render("pull-more", draft) { tap("More") }

    /** ブラウザで書きかけたレビューが残っている */
    @Test
    fun unfinishedReview() = render("pull-more-review", draft.copy(hasPendingReview = true)) { tap("More") }

    @Test
    fun finding() =
        render("pull-find", draft) {
            tap("Find in description")
            type("折り返")
        }

    /** 解決して畳んだ会話の中も探し、移るときに開く */
    @Test
    fun findingInTalks() =
        render("pull-talks-find", draft, tab = PullTab.Activity) {
            tap("Find in conversations")
            type("ません")
            tap("Next match")
        }

    /** 値が無くても、何の行かが分かるようにする */
    @Test
    fun withoutPeople() =
        render(
            "pull-without-people",
            draft.copy(
                checks = CheckSummary(emptyList(), running = 0, passed = 5),
                reviewers = emptyList(),
                unresolvedThreads = PartialCount(0),
                attributes = draft.attributes.copy(labels = emptyList()),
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

    /** 会話だけに絞り込む */
    @Test
    fun talks() = render("pull-talks", draft, tab = PullTab.Activity, interact = { tap("Comments 6") })

    @Test
    fun talksLight() =
        render(
            "pull-talks-light",
            draft,
            darkTheme = false,
            tab = PullTab.Activity,
            interact = { tap("Comments 6") },
        )

    /** 下へ送ると、タブだけを残して畳む */
    @Test
    fun folded() =
        render("pull-folded", draft, tab = PullTab.Activity, timeline = TimelineUiState(TimelineSamples.inPull)) {
            swipe(fromY = 640f, toY = 140f)
        }

    /** 少し上へ戻すと、戻るボタンと題名の行を出す */
    @Test
    fun foldedWithTitle() =
        render("pull-folded-title", draft, tab = PullTab.Activity, timeline = TimelineUiState(TimelineSamples.inPull)) {
            swipe(fromY = 640f, toY = 140f)
            swipe(fromY = 560f, toY = 640f)
        }

    /** リンクが指す返信の位置で開く。解決して畳んだ会話でも開く */
    @Test
    fun linked() = renderTimeline("pull-linked", anchor = ItemAnchor("discussion_r2"))

    @Test
    fun linkedLight() = renderTimeline("pull-linked-light", darkTheme = false, anchor = ItemAnchor("discussion_r2"))

    /** 本文の無い承認は、出来事の行を指す */
    @Test
    fun linkedToApproval() = renderTimeline("pull-linked-event", anchor = ItemAnchor("pullrequestreview-1"))

    /** 出来事の間に会話を挟む */
    @Test
    fun timeline() = renderTimeline("pull-timeline")

    @Test
    fun timelineLight() = renderTimeline("pull-timeline-light", darkTheme = false)

    private fun renderTimeline(
        name: String,
        darkTheme: Boolean = true,
        anchor: ItemAnchor? = null,
    ) = render(
        name,
        draft,
        darkTheme,
        anchor = anchor,
        timeline = TimelineUiState(TimelineSamples.inPull),
        tab = PullTab.Activity,
    )

    /** 自分のコメントを直す入力欄 */
    @Test
    fun editingComment() {
        val mine = TalkSamples.talks.flatMap { it.posts }.first { it.isMine }
        val text = SourceText(title = null, "行番号の列で分かるようにします。\n\n- 追加は `+`\n- 削除は `−`")
        render(
            "pull-talks-editing",
            draft,
            tab = PullTab.Activity,
            opened = OpenedSource(mine.editableBody!!, text),
        )
    }

    /** stack の途中にある PR。上にあるものから並べる */
    @Test
    fun stacked() = render("pull-stacked", green.copy(base = "wrap-lines", stack = stack(position = 2)))

    /** 多ければ、この PR の前後だけを見せる。マージを確かめるときに、一緒にマージする PR の数を見せる */
    @Test
    fun mergingStack() =
        render(
            "pull-stacked-merging",
            green.copy(base = "scroll-lines", stack = stack(position = 4)),
            merging = Merging(Merging.Step.Confirming),
        )

    @Test
    fun blockedByStack() {
        val stack = stack(position = 2, bottom = PullState.Draft)
        val blocker = MergeBlocker.Downstack(listOf(stack.pulls.first().pull))
        render(
            "pull-stacked-blocked",
            green.copy(
                base = "wrap-lines",
                stack = stack,
                merge = MergeStatus(listOf(blocker), canBypass = false, MergeMethod.Squash),
            ),
            darkTheme = false,
            merging = Merging(Merging.Step.Explaining),
        )
    }

    private fun stack(
        position: Int,
        bottom: PullState = PullState.Merged,
    ): PullStack {
        val titles =
            listOf("長い行を折り返す", "長い行の見せ方を選べるようにする", "行番号を左端に残す", "横送りの位置を覚える", "既定を設定で選ぶ")
        val pulls =
            titles.take(position + 1).mapIndexed { index, title ->
                val state = if (index == 0) bottom else PullState.Open
                // 見せる PR (42) の前後に、番号を続ける
                val ref = draft.ref.copy(number = draft.ref.number + index + 1 - position)
                val pull = RelatedPull("$index", ref, title, state)
                StackedPull(index + 1, pull, canMerge = state != PullState.Draft)
            }
        return PullStack("main", position, pulls)
    }

    /** 提案された変更を、もう一度押して確かめてから取り込む */
    @Test
    fun suggestion() =
        render("pull-suggestion", draft, tab = PullTab.Activity, talks = listOf(TalkSamples.suggestion)) {
            tap("Commit suggestion")
        }

    @Test
    fun suggestionLight() =
        render(
            "pull-suggestion-light",
            draft,
            darkTheme = false,
            tab = PullTab.Activity,
            talks = listOf(TalkSamples.suggestion),
        )

    /** もう一度押して確かめてから消す */
    @Test
    fun deletingComment() =
        render(
            "pull-talks-delete",
            draft,
            tab = PullTab.Activity,
            interact = {
                tap("Comment actions")
                tap("Delete comment")
            },
        )

    @Test
    fun reactionMenu() =
        render(
            "pull-talks-reaction-menu",
            draft,
            tab = PullTab.Activity,
            interact = { tap("Add reaction", isFirst = true) },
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
                        Reviewer(ren, Reviewer.State.Commented),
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

    @Test
    fun others() = render("pull-others", draft.copy(author = hana, isMine = false))

    /** ほかの人の PR を変える権限が無ければ、下にボタンを置かない */
    @Test
    fun othersWithoutPermission() =
        render(
            "pull-others-read-only",
            draft.copy(state = PullState.Open, author = hana, isMine = false, canUpdate = false),
            darkTheme = false,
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

    /** fork からの PR の CI が、承認を待っている */
    @Test
    fun held() = render("pull-held", held, merging = explaining)

    @Test
    fun heldWithFailures() =
        render(
            "pull-held-failed",
            held.copy(checks = CheckSummary(listOf("lint", "license"), running = 1, passed = 3, held = 2)),
            darkTheme = false,
        )

    private val held =
        green.copy(
            author = hana,
            isMine = false,
            checks = CheckSummary(emptyList(), running = 0, passed = 0, held = 2),
            merge = blockedBy(MergeBlocker.WaitingChecks(listOf("build", "test"))),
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
            interact = { tap("Choose a merge method") },
        )

    private fun blockedBy(vararg blockers: MergeBlocker) =
        MergeStatus(blockers.toList(), canBypass = false, MergeMethod.Merge)

    @Test
    fun choosingBase() = render("pull-base", draft) { tap("main") }

    @Test
    fun changingBase() =
        render("pull-base-confirm", draft) {
            tap("main")
            tap("release")
        }

    @Test
    fun updatingBranch() =
        render("pull-update", draft) {
            tap("More")
            tap("Update branch")
        }

    /** 消したブランチの名前には、線を引く */
    @Test
    fun deletedBranch() =
        render(
            "pull-branch-deleted",
            draft.copy(
                state = PullState.Merged,
                canSetBase = false,
                headBranch = HeadBranch(id = null, canRestore = true),
                canRevert = true,
            ),
        ) { tap("More") }

    @Test
    fun reverting() =
        render("pull-revert", draft.copy(state = PullState.Merged, canRevert = true)) {
            tap("More")
            tap("Revert")
        }

    @Test
    fun merged() =
        render("pull-merged", draft.copy(state = PullState.Merged, attributes = Attributes(), canSetReviewers = false))

    @Test
    fun pickingReviewers() =
        render(
            "pull-pick-reviewers",
            green.copy(reviewers = listOf(Reviewer(hana, Reviewer.State.Approved), Reviewer(ren, lastReview = null))),
            interact = { tap("Choose reviewers") },
        )

    @Test
    fun pickingLabels() = render("pull-pick-labels", green, darkTheme = false, interact = { tap("Choose labels") })

    /** 一覧から開いて、まだ読み終えていない */
    @Test
    fun opening() = render("pull-opening", green, isLoaded = false)

    private fun render(
        name: String,
        pull: Pull,
        darkTheme: Boolean = true,
        merging: Merging = Merging(),
        opened: OpenedSource? = null,
        timeline: TimelineUiState = TimelineUiState(emptyList()),
        tab: PullTab = PullTab.Overview,
        isLoaded: Boolean = true,
        anchor: ItemAnchor? = null,
        talks: List<Talk> = TalkSamples.talks,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        PullScreen(
            state =
                PullUiState(
                    pull.ref,
                    pull.takeIf { isLoaded },
                    merging,
                    candidates,
                    AttributeChoices(labels = Choices(PullSamples.labels, isSearching = false)),
                    baseChoices =
                        Choices(listOf("main", "release").map { RefChoice(it, isTag = false) }, isSearching = false),
                    progress = Progress(isLoading = !isLoaded),
                    knownTitle = pull.title,
                ),
            talks = TalkUiState(pull.ref, talks, opened = opened),
            timeline = timeline,
            timelineActions =
                TimelineActions(
                    onRetry = {},
                    onArrange = {},
                    onOpenItem = {},
                    onOpenLabel = {},
                    onOpenCode = {},
                ),
            onRefresh = {},
            onPerform = {},
            onPerformTalk = {},
            onBack = {},
            onOpenRepository = {},
            onOpenChecks = {},
            onOpenRecheck = {},
            onOpenReview = {},
            onOpenArtifact = {},
            onOpenInBrowser = {},
            onShare = {},
            onCopy = {},
            actions =
                markdownActions(),
            initialView = PullView(tab, anchor = anchor),
            now = now,
            diff = {},
        )
    }

    private companion object {
        /** 書き換える前の本文 */
        const val SOURCE =
            "スマートフォンの縦画面では、長い行が画面に収まらない。\n" +
                "**折り返し**と横送りを切り替えられるようにし、`LineDisplay` で既定を選ぶ。\n\n" +
                "- 折り返した続きの行は、元の字下げより深くする\n- [x] 確かめた項目\n- [ ] まだの項目"
    }
}
