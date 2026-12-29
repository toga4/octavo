package dev.clomie.octavo.feature.branches

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.BranchView
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

data class Branch(
    val id: String,
    val name: String,
    /** 最後のコミットを書いた人 */
    val author: Actor,
    val committedAt: Instant,
    /** リポジトリの既定のブランチである */
    val isDefault: Boolean = false,
)

/** 名前で探して読んだブランチ */
data class BranchList(
    val repositoryId: String,
    val defaultBranch: String,
    /** 利用者のログイン名 */
    val viewer: String,
    /** ブランチを作るか消せる */
    val canWrite: Boolean,
    /** 既定のブランチを先頭に、最後のコミットが新しいものから順に並べる */
    val branches: List<Branch>,
    /** 探した言葉。空なら、すべてを読んだ */
    val word: String = "",
    /** 多すぎて、読んでいないものがある */
    val isCut: Boolean = false,
) {
    /** 名前が [words] に合うものを、すべて含む */
    fun covers(words: String) = !isCut && words.contains(word, ignoreCase = true)

    fun find(
        words: String,
        view: BranchView,
        now: Instant,
    ): List<Branch> = branches.filter { it.name.contains(words, ignoreCase = true) && it.isIn(view, now) }

    /** 既定のブランチは、GitHub の Web と同じく、すべてを並べるときだけに見せる */
    private fun Branch.isIn(
        view: BranchView,
        now: Instant,
    ): Boolean {
        val isActive = now - committedAt < ActivePeriod
        return when (view) {
            BranchView.All -> true
            BranchView.Yours -> !isDefault && author.name == viewer
            BranchView.Active -> !isDefault && isActive
            BranchView.Stale -> !isDefault && !isActive
        }
    }

    private companion object {
        val ActivePeriod = 90.days
    }
}

/** 一覧の行が画面に見えてから読む項目 */
data class BranchDetail(
    /** 既定のブランチに無いコミットの数 */
    val ahead: Int,
    /** 既定のブランチだけにあるコミットの数 */
    val behind: Int,
    /** このブランチから作った PR。開いているものがあればそれを、無ければ最後に作ったものを選ぶ */
    val pull: BranchPull? = null,
    /** 最後のコミットまでを、[pull] がマージした。squash でマージすると、元のコミットは既定のブランチに入らない */
    val isMerged: Boolean = false,
) {
    /** 消すと、ほかのブランチに無いことのあるコミットの数 */
    val unmerged: Int get() = if (isMerged) 0 else ahead
}

data class BranchPull(
    val ref: PullRequestRef,
    val state: PullState,
) {
    val isOpen: Boolean get() = state == PullState.Open || state == PullState.Draft
}
