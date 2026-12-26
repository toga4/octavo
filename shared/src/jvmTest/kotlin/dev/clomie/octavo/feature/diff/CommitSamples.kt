package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.talk.TalkSamples
import kotlin.time.Duration.Companion.hours

/** コミットの画面に見せる見本 */
internal object CommitSamples {
    const val SHA = "7be20d1c93f5a81d0e6b47be20d1c93f5a81d0e6"

    val detail =
        CommitDetail(
            message =
                readCommitMessage(
                    """
                    行ごとに色を決めていたため、横送りのときだけ、選択の色が 1 行遅れていた。

                    - 色は <tt>rowColor</tt> に集める
                    - 押した行の番号は、行の外で決める

                    Closes <a href="https://github.com/toga4/octavo/issues/31">#31</a>
                    """.trimIndent(),
                ),
            author = Actor("hana-k", avatarUrl = null, isPerson = true),
            committedAt = TalkSamples.now - 3.hours,
            checks = CheckSummary(failed = listOf("lint"), running = 0, passed = 8),
            pulls = listOf(CommitPull(DiffSamples.ref, "長い行の見せ方を選べるようにする", PullState.Merged)),
            parents = listOf(ParentCommit("93f5a81d0e6b47be20d1", "差分の行の高さをそろえる")),
        )

    fun state(files: List<DiffFile> = DiffSamples.files): DiffUiState =
        DiffSamples.state(files).copy(
            subject = DiffSubject.Commit(DiffSamples.ref.repository, SHA),
            commit = detail,
            title = "行の色とタップの処理を切り出す",
            headCommit = SHA,
            isMine = null,
        )

    /** PR のコミットの一覧から開いた */
    fun DiffUiState.inPull(ref: PullRequestRef = DiffSamples.ref) =
        copy(subject = DiffSubject.Commit(ref.repository, SHA, ref))

    /** 2 つのタグの間の変更 */
    fun comparison(files: List<DiffFile> = DiffSamples.files): DiffUiState =
        state(files).copy(
            subject = DiffSubject.Comparison(DiffSamples.ref.repository, "v0.1.335", "v0.1.337"),
            commit = null,
            comparison = ComparisonDetail(comparedCommits),
            title = "",
        )

    /** force push の前と後 */
    fun push(files: List<DiffFile> = DiffSamples.files): DiffUiState =
        comparison(files).copy(
            subject =
                DiffSubject.Comparison(
                    DiffSamples.ref.repository,
                    before = "9ab44e1c93f5a81d0e6b47be20d1c93f5a81d0e6",
                    after = SHA,
                    isDirect = true,
                    pull = DiffSamples.ref,
                ),
            comparison =
                ComparisonDetail(
                    listOf(
                        ComparedCommit(SHA, "行の色とタップの処理を切り出す"),
                        ComparedCommit("9ab44e1c93f5a81d0e6b", "行の色を切り出す"),
                    ),
                    excludesBase = true,
                ),
        )

    private val comparedCommits =
        listOf(
            "行の色とタップの処理を切り出す",
            "文字の大きさに下限を決める",
            "横送りの間も行番号を残し、選んだ行の色と重ならないようにする",
            "差分の行の高さをそろえる",
            "選んだ行の番号を、行の外で決める",
            "長い行の見せ方を設定に足す",
            "行番号の幅を、桁の数に合わせる",
        ).mapIndexed { index, title -> ComparedCommit("${index}be20d1c93f5a81d0e6b", title) }
}
