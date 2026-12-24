package dev.clomie.octavo.core.diff

import androidx.compose.ui.graphics.Color
import dev.clomie.octavo.core.design.OctavoColors

/** 構文の色分けの色。差分と、本文のコードで同じ色を使う */
internal fun SyntaxSpan.Kind.color(colors: OctavoColors): Color =
    when (this) {
        SyntaxSpan.Kind.Keyword -> colors.keyword
        SyntaxSpan.Kind.Type -> colors.type
        SyntaxSpan.Kind.Comment -> colors.comment
    }
