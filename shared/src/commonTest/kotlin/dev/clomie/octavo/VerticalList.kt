package dev.clomie.octavo

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToNodeAction

/** 縦に送る一覧。左右にスライドするタブの枠も、同じ操作を持つため、向きで見分ける */
fun isVerticalList(): SemanticsMatcher =
    hasScrollToNodeAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
