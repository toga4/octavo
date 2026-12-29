package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.design.HeaderShape
import dev.clomie.octavo.core.find.FindBar
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.find.HeaderFrame
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.talk.TalkSamples
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** 差分の上に置く見出しの代わりに、同じ高さの空きを置く。探している間は、検索欄を置く */
internal val PlainFrame: HeaderFrame = { shape, find, content ->
    Column {
        when {
            shape == HeaderShape.Hidden -> {}

            find?.finding?.isOpen == true -> {
                FindBar(find)
            }

            else -> {
                Spacer(Modifier.height(41.dp))
            }
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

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

    /** PR のコミット。新しい順 */
    val commits =
        listOf(
            commit(SHA, "行の色とタップの処理を切り出す", 3.hours, 24, 9),
            commit("c93f5a81d0e6b47be20d", "長い行の見せ方を設定で選べるようにする", 5.hours, 822, 76),
            commit("5d1e0aa1c93f5a81d0e6", "Merge branch 'main' into line-display", 6.hours, 0, 0),
            commit(
                "1d0e6b47be20d1c93f5a",
                "1 行に収まらないほど長い題名と、長い名前の作者と、大きな変更を並べたときの見え方を確かめる",
                300.days,
                12866,
                7088,
                author = "an-author-with-a-very-long-name",
            ),
        )

    private fun commit(
        sha: String,
        title: String,
        age: Duration,
        additions: Int,
        deletions: Int,
        author: String = "hana-k",
    ) = Commit(
        sha,
        title,
        Actor(author, avatarUrl = null, isPerson = true),
        TalkSamples.now - age,
        additions,
        deletions,
    )

    /** すべての変更を見ている */
    val wholePull get() = CommitPicker(PickedCommits(commits, range = null), onChoose = {}, onPick = {})

    /** 前回のレビューの後の、2 つのコミットの変更を見ている */
    val sinceReview: CommitPicker
        get() {
            val reviewed = commits[2].sha
            val range = PickedCommits(commits, range = null, reviewed).sinceReview?.range
            return CommitPicker(PickedCommits(commits, range, reviewed), onChoose = {}, onPick = {})
        }

    /** 新しい方から [first] 番目と [last] 番目までを見ている */

    fun picker(
        first: Int,
        last: Int = first,
        onPick: (CommitRange) -> Unit = {},
    ): CommitPicker {
        val range = PickedCommits(commits, range = null).rangeOf(commits[first], commits[last])
        return CommitPicker(PickedCommits(commits, range), onChoose = {}, onPick)
    }

    /** PR の、続いた 2 つのコミットの変更 */
    fun range(): DiffUiState {
        val range = checkNotNull(picker(0, 1).commits.range)
        val state = push()
        return state.copy(
            subject = DiffSubject.Range(DiffSamples.ref, range),
            comparison = state.comparison?.copy(excludesBase = false),
        )
    }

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

/** [word] を探し、最初に見つけた所を見せる */
internal fun DiffUiState.finding(word: String): DiffUiState =
    show(Finding(word, search(word), isDone = true, serial = found.serial).move(1))
