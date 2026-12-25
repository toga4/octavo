package dev.clomie.octavo.core.formula

import kotlinx.serialization.Serializable

/** TeX で書いた数式。[isBlock] は、文から分けて、大きく見せることを示す */
@Serializable
data class Formula(
    val source: String,
    val isBlock: Boolean,
)

sealed interface FormulaResult {
    /**
     * [svg] に描いた数式。文字の色は `currentColor` である。
     *
     * 長さは、文字の大きさに対する倍率である。[ascent] はベースラインから上の、[descent] は下の高さを示す。
     */
    @Serializable
    data class Drawn(
        val svg: String,
        val width: Float,
        val ascent: Float,
        val descent: Float,
    ) : FormulaResult

    /** 書き方に誤りがあるか、描く部品が止まった */
    data object Failed : FormulaResult
}
