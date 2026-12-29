package dev.clomie.octavo.core.diff

import kotlinx.serialization.Serializable

/** 差分の、どちらの版か */
@Serializable
enum class DiffSide {
    /** 変更前 */
    Before,

    /** 変更後 */
    After,
}

/** 差分の中の場所 */
@Serializable
data class DiffPosition(
    val path: String,
    val side: DiffSide = DiffSide.After,
    /** [side] の版での行番号。null なら、ファイルの見出しを指す */
    val line: Int? = null,
)

/** [side] の版での行番号。その版に無い行では null */
fun DiffLine.numberIn(side: DiffSide): Int? = if (side == DiffSide.After) newNumber else oldNumber

/** [side] の版での文 */
fun DiffLine.textIn(side: DiffSide): String = if (side == DiffSide.After) text else oldText
