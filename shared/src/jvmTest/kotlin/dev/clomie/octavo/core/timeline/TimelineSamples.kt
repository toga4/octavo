package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.talk.TalkSamples
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** 出来事の見本。会話の見本 [TalkSamples] の間に入る日時にする。起きた順に並べる */
internal object TimelineSamples {
    private val forcePush =
        Change(
            ActivityKind.ForcePushed,
            before = "9ab44e1",
            value = "7be20d1",
            push = RelatedPush("9ab44e1c93f5a81d0e6b", "7be20d1c93f5a81d0e6b", isBase = false),
        )

    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val ren = Actor("ren-m", avatarUrl = null, isPerson = true)
    private val me = Actor("toga4", avatarUrl = null, isPerson = true)
    private val octavo = RepositoryRef("toga4", "octavo")
    private val bug = Label("1", "bug", LabelColor.parse("d73a4a"))
    private val display = Label("2", "表示", LabelColor.parse("0e8a16"))
    private val draft = Label("3", "wip", LabelColor.parse("ededed"))

    val inPull: List<Activity> =
        listOf(
            activity(3.hours, me, Change(ActivityKind.Commit, value = "行の見せ方を設定に足す", commit = inPull("3f1c0de"))),
            activity(170.minutes, me, Change(ActivityKind.Labeled, labels = listOf(display))),
            activity(169.minutes, me, Change(ActivityKind.ReviewRequested, people = listOf(hana, ren))),
            activity(90.minutes, hana, Change(ActivityKind.Referenced, items = listOf(pull(43, PullState.Open)))),
            activity(
                55.minutes,
                me,
                Change(ActivityKind.Commit, value = "横送りの間も行番号を残し、選んだ行の色と重ならないようにする", commit = inPull("9ab44e1")),
            ),
            activity(54.minutes, me, Change(ActivityKind.Commit, value = "文字の大きさに下限を決める", commit = inPull("7be20d1"))),
            activity(45.minutes, me, forcePush),
            activity(20.minutes, ren, Change(ActivityKind.Approved)).copy(names = setOf("pullrequestreview-1")),
            activity(5.minutes, me, Change(ActivityKind.Unlabeled, labels = listOf(draft))),
        )

    val inIssue: List<Activity> =
        listOf(
            activity(9.days, me, Change(ActivityKind.Labeled, labels = listOf(bug, display))),
            activity(8.days, me, Change(ActivityKind.Assigned, people = listOf(ren))),
            activity(
                7.days,
                me,
                Change(ActivityKind.SubIssueAdded, items = (13..20).map { issue(it, "見せ方の案 ${it - 12} を試す") }),
            ),
            activity(6.days, me, Change(ActivityKind.Renamed, before = "長い行", value = "長い行の見せ方を選べるようにする")),
            activity(5.days, ren, Change(ActivityKind.ClosingReferenced, items = listOf(pull(42, PullState.Merged)))),
            activity(4.days, ren, Change(ActivityKind.Completed, items = listOf(pull(42, PullState.Merged)))),
            activity(2.days, hana, Change(ActivityKind.Reopened)),
        )

    /** すべての種類の出来事を 1 つずつ */
    val everyKind: List<Activity> =
        ActivityKind.entries.map { activity(3.hours - 1.minutes * it.ordinal, me, Change(it)) }

    /** 対象の多い出来事と、長い出来事 */
    val details: List<Activity> =
        inIssue +
            listOf(
                activity(
                    50.minutes,
                    me,
                    Change(ActivityKind.Labeled, labels = listOf(display, bug)),
                    Change(ActivityKind.Unlabeled, labels = listOf(draft)),
                ),
                activity(
                    40.minutes,
                    me,
                    Change(ActivityKind.Renamed, before = "長い行を折り返す", value = "長い行の見せ方を、折り返しと横送りから選べるようにする"),
                ),
                activity(
                    35.minutes,
                    hana,
                    Change(
                        ActivityKind.CommitReferenced,
                        value = "行の見せ方を、ほかの画面でも使う",
                        commit = RelatedCommit("c41f08a", RepositoryRef("hana-k", "sample-app")),
                    ),
                ),
                activity(
                    30.minutes,
                    actor = null,
                    Change(ActivityKind.BaseChanged, before = "line-display-base", value = "main"),
                ),
                activity(
                    25.minutes,
                    me,
                    Change(ActivityKind.Merged, value = "main", commit = RelatedCommit("d00dfee", octavo)),
                ),
            )

    private fun activity(
        age: Duration,
        actor: Actor?,
        vararg changes: Change,
    ) = Activity("activity-$age", TalkSamples.now - age, actor, changes.toList())

    private fun inPull(sha: String) = RelatedCommit(sha, repository = null)

    private fun pull(
        number: Int,
        state: PullState,
    ) = RelatedItem.Pull(PullRequestRef("toga4", "octavo", number), "長い行の見せ方を選べるようにする", state)

    private fun issue(
        number: Int,
        title: String,
    ) = RelatedItem.Issue(IssueRef("toga4", "octavo", number), title, IssueStatus.of("OPEN", null))
}
