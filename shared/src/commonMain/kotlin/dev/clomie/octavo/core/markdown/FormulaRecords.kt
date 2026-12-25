package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.formula.FormulaRenderer
import dev.clomie.octavo.core.formula.FormulaResult

/** 画面を開いている間の、数式ごとの結果。[renderer] が無ければ、どれも描けなかったことにする */
@Stable
internal class FormulaRecords(
    private val renderer: FormulaRenderer?,
) {
    private val results = mutableStateMapOf<Formula, FormulaResult>()

    /** まだ描き終わっていなければ null */
    operator fun get(formula: Formula): FormulaResult? =
        if (renderer == null) FormulaResult.Failed else results[formula]

    suspend fun draw(formula: Formula) {
        if (renderer != null) results[formula] = renderer.render(formula)
    }

    fun retry() {
        val _ = results.values.removeAll { it == FormulaResult.Failed }
    }
}

/** まだ描いていない [formulas] を描き、結果を [records] に残す */
@Composable
internal fun DrawFormulas(
    formulas: Collection<Formula>,
    records: FormulaRecords,
) {
    for (formula in formulas) {
        key(formula) {
            if (records[formula] == null) LaunchedEffect(records) { records.draw(formula) }
        }
    }
}
