package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.formula.FormulaRenderer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 本文の図と数式を描く部品と、参照した Issue と PR の内容と、利用者の名前。無ければ、元の文を見せる */
class MarkdownRenderers(
    val diagram: DiagramRenderer? = null,
    val formula: FormulaRenderer? = null,
    val references: ReferenceStore? = null,
    val viewer: ViewerName? = null,
    /** 本文の中を探す計算を動かす所 */
    val computation: CoroutineDispatcher = Dispatchers.Default,
)
