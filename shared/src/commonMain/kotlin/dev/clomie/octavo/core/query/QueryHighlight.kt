package dev.clomie.octavo.core.query

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.text.SpanStyle
import dev.clomie.octavo.core.design.OctavoColors

/** 検索欄の条件を、探す言葉と違う色にする。[scope] で使えない条件は、警告の色にする */
data class QueryHighlight(
    private val scope: QueryScope,
    private val colors: OctavoColors,
) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val words = asCharSequence().toString()
        for (term in words.toSearchTerms()) {
            val qualifier = term.qualifier ?: continue
            val isUsable = scope.accepts(qualifier)
            val value = words.indexOf(':', term.range.first) + 1
            addStyle(SpanStyle(if (isUsable) colors.subtle else colors.warning), term.range.first, value)
            addStyle(SpanStyle(if (isUsable) colors.accent else colors.warning), value, term.range.last + 1)
        }
    }
}
