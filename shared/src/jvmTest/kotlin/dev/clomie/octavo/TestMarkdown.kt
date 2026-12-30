package dev.clomie.octavo

import dev.clomie.octavo.core.formula.FormulaRenderer
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.ReferenceStore
import dev.clomie.octavo.core.markdown.ViewerName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 本文を描くときの操作。中を探す計算は、描くスレッドで済ませる */
fun markdownActions(
    formula: FormulaRenderer? = null,
    references: ReferenceStore? = null,
    viewer: ViewerName? = null,
    computation: CoroutineDispatcher = Dispatchers.Unconfined,
    onCopy: (String) -> Unit = {},
) = MarkdownActions(
    onCopy,
    onReload = {},
    MarkdownRenderers(formula = formula, references = references, viewer = viewer, computation = computation),
)
