package dev.clomie.octavo.core.diff

import androidx.compose.ui.graphics.Color
import dev.clomie.octavo.core.design.SyntaxColors

/** 構文の色分けの色。差分と、本文のコードで同じ色を使う */
internal fun SyntaxSpan.Kind.color(colors: SyntaxColors): Color =
    when (this) {
        SyntaxSpan.Kind.Keyword -> colors.keyword
        SyntaxSpan.Kind.Type -> colors.type
        SyntaxSpan.Kind.Function -> colors.function
        SyntaxSpan.Kind.String -> colors.string
        SyntaxSpan.Kind.Number -> colors.number
        SyntaxSpan.Kind.Comment -> colors.comment
    }
