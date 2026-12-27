package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.talk.TalkSamples
import kotlin.time.Duration.Companion.hours

/** PR の画面に見せる見本 */
internal object PullSamples {
    /** 色の違うラベル。明るい色・暗い色・中間の色・ごく明るい色・ごく暗い色・読めない色 */
    val labels =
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

    private val reactions =
        Reactions(
            "1",
            listOf(
                Reaction(ReactionKind.ThumbsUp, 2, isMine = false),
                Reaction(ReactionKind.Hooray, 2, isMine = true),
            ),
            canReact = true,
        )

    val draft =
        Pull(
            id = "1",
            ref = PullRequestRef("toga4", "octavo", 42),
            title = "長い行の見せ方を選べるようにする",
            body = readMarkdown(BODY),
            reactions = reactions,
            state = PullState.Draft,
            author = Actor("toga4", avatarUrl = null, isPerson = true),
            createdAt = TalkSamples.now - 3.hours,
            head = "line-display",
            base = "main",
            canSetBase = true,
            headBranch = HeadBranch(id = "head-ref", canUpdate = true),
            additions = 866,
            deletions = 88,
            changedFiles = 24,
            checks = CheckSummary(listOf("lint", "test"), running = 2, passed = 9, isBlocking = true),
            reviewers = emptyList(),
            isReviewSatisfied = false,
            unresolvedThreads = PartialCount(2),
            commits = 3,
            attributes =
                Attributes(canSetAssignees = true, labels = labels, canSetLabels = true, canSetMilestone = true),
            closingIssues =
                listOf(RelatedIssue("38", IssueRef("toga4", "octavo", 38), "長い行が読みにくい", IssueStatus.Basic.first())),
            canSetClosingIssues = true,
            controls = ItemControls(isSubscribed = true, canSubscribe = true, canLock = true),
            canUpdate = true,
            canSetReviewers = true,
            isMine = true,
            headCommit = "head",
        )
}

/** GitHub の `bodyHTML` と同じ形の本文 */
private const val BODY =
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
    """
