package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.formula.FormulaRenderer

/** 本文の図と数式を描く部品と、参照した Issue と PR の内容。無ければ、元の文を見せる */
class MarkdownRenderers(
    val diagram: DiagramRenderer? = null,
    val formula: FormulaRenderer? = null,
    val references: ReferenceStore? = null,
)
