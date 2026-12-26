package dev.clomie.octavo.core.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** コードの構文の色。[Color.Unspecified] は、地の文と同じ色で見せる */
@Immutable
data class SyntaxColors(
    val keyword: Color,
    val type: Color,
    val comment: Color,
    val function: Color = Color.Unspecified,
    val string: Color = Color.Unspecified,
    val number: Color = Color.Unspecified,
)

internal val DarkSyntaxColors =
    SyntaxColors(keyword = Color(0xFF9DBBFF), type = Color(0xFFCDB8F7), comment = Color(0xFFA0AFBD))

internal val LightSyntaxColors =
    SyntaxColors(keyword = Color(0xFF2347B5), type = Color(0xFF6637AD), comment = Color(0xFF54636F))
