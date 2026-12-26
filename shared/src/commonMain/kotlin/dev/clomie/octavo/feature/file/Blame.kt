package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.LineRange
import kotlin.time.Instant

/** 同じコミットが最後に変えた、続いた行 */
data class BlameRange(
    val lines: LineRange,
    /** コミットの node ID */
    val commitId: String,
    val sha: String,
    /** 変更の新しさ。1 が最も新しく、10 が最も古い */
    val age: Int,
)

/** 行ごとの、最後に変えたコミット */
class Blame(
    /** 上の行から順に並べる */
    private val ranges: List<BlameRange>,
) {
    /** [line] 行目を含む範囲 */
    fun at(line: Int): BlameRange? {
        val found = ranges.binarySearchBy(line) { it.lines.first }
        // 見つからなければ、入れる位置を反転した負の数が返る。その 1 つ前の範囲が、この行を含む
        val index = if (found >= 0) found else -found - 2
        return ranges.getOrNull(index)?.takeIf { line in it.lines }
    }

    /** [line] 行目から始まる範囲 */
    fun startingAt(line: Int): BlameRange? = at(line)?.takeIf { it.lines.first == line }
}

/** 範囲の見出しに見せるコミット */
data class BlamedCommit(
    val sha: String,
    val title: String,
    val author: Actor,
    val committedAt: Instant,
    /** 1 つ前のコミット。無いか、その時点にファイルが無いと分かっていれば null */
    val parent: String?,
    /** [parent] の時点に、同じ名前のファイルがある */
    val isInParent: Boolean,
)
