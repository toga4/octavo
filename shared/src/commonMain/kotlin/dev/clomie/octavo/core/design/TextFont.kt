package dev.clomie.octavo.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle

/** 文章の書体と、その書体で書いた文字を行のどこに置くか */
@Immutable
class TextFont(
    val family: FontFamily,
    val alignment: LineHeightStyle.Alignment = LineHeightStyle.Alignment.Center,
)

/** アプリでは端末の標準の書体を使い、ほかのアプリと見た目をそろえる */
@Composable
internal expect fun textFont(): TextFont
