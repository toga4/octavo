package dev.clomie.octavo.core.markdown

import dev.clomie.octavo.core.formula.Formula

/** GitHub が数式を囲む要素。中に、`$` で囲んだ TeX がある */
internal fun HtmlNode.Element.isFormula() = tag == "math-renderer"

/** 文から分けて見せる数式 */
internal fun HtmlNode.Element.isEquation() = isFormula() && hasClass("js-display-math")

internal fun readFormula(element: HtmlNode.Element): Formula {
    val isBlock = element.isEquation()
    return Formula(
        element.text
            .trim()
            .removeSurrounding(if (isBlock) "$$" else "$")
            .trim(),
        isBlock,
    )
}
