package dev.clomie.octavo.core.design

import androidx.compose.ui.text.TextLayoutResult

/** 元の文の [offset] 文字目が、文字を並べた結果の何文字目か */
internal fun TextLayoutResult.laidOut(offset: Int): Int =
    if (countsPlaceholderAsOne) {
        offset - layoutInput.placeholders.filter { it.end <= offset }.sumOf { it.end - it.start - 1 }
    } else {
        offset
    }

/** 文字を並べる部品が、文中の画像や数式を、元の文の長さによらずに 1 文字と数えるか */
internal expect val countsPlaceholderAsOne: Boolean
